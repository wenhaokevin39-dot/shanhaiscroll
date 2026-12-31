package shanhaiscroll.sbm;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBoneDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunk;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BoneState;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Arrays;
import java.util.IdentityHashMap;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import tangyuan.api.TangyuanMesh;
import tangyuan.api.TangyuanQueue;
import tangyuan.api.TangyuanRiggedMesh;
import tangyuan.api.TangyuanWorldContext;

/**
 * SimpleBedrockModel v2 GPU-resident rendering pipeline (quads + triangles).
 * Uses exclusively tangyuan.api.*.
 */
public final class SbmRenderPipeline {
    private enum Route {
        REJECT,
        OPAQUE,
        OPAQUE_ONLY_FULL_ALPHA,
        EFFECT
    }

    private static final IdentityHashMap<RenderType, Route> QUAD_ROUTES = new IdentityHashMap<>(32);
    private static final IdentityHashMap<RenderType, Route> TRI_ROUTES = new IdentityHashMap<>(16);
    private static final Matrix4f SCRATCH_POSE = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static float[] bonePalette = new float[256 * 16];
    private static Matrix4f[] boneStack = new Matrix4f[64];

    static {
        for (int i = 0; i < boneStack.length; i++) {
            boneStack[i] = new Matrix4f();
        }
    }

    private static float[] ensurePalette(int slots) {
        int needed = slots * 16;
        if (bonePalette.length < needed) {
            int cap = bonePalette.length;
            while (cap < needed) cap <<= 1;
            bonePalette = new float[cap];
        }
        return bonePalette;
    }

    private static Matrix4f ensureStackSlot(int depth) {
        if (depth >= boneStack.length) {
            int oldLen = boneStack.length;
            boneStack = Arrays.copyOf(boneStack, depth + 32);
            for (int i = oldLen; i < boneStack.length; i++) {
                boneStack[i] = new Matrix4f();
            }
        }
        return boneStack[depth];
    }

    private SbmRenderPipeline() {
    }

    public static final int RIGGED_HANDLED = 1;
    public static final int RIGGED_FALLBACK_ALLOW_CHUNKS = 0;
    public static final int RIGGED_FALLBACK_SKIP_CHUNKS = -1;

    private static boolean[] skipChunkStack = new boolean[16];
    private static int skipChunkTop;
    private static int skipChunkActiveCount;

    public static void pushFallbackSkip(boolean skip) {
        if (skipChunkTop >= skipChunkStack.length) {
            skipChunkStack = Arrays.copyOf(skipChunkStack, skipChunkStack.length << 1);
        }
        skipChunkStack[skipChunkTop++] = skip;
        if (skip) skipChunkActiveCount++;
    }

    public static void popFallbackSkip() {
        if (skipChunkTop <= 0) return;
        boolean popped = skipChunkStack[--skipChunkTop];
        if (popped && skipChunkActiveCount > 0) skipChunkActiveCount--;
    }

    public static boolean isSkippingChunkFallback() {
        return skipChunkActiveCount > 0;
    }

    public static void resetFallbackSkip() {
        skipChunkTop = 0;
        skipChunkActiveCount = 0;
    }

    public static void onReset() {
        QUAD_ROUTES.clear();
        TRI_ROUTES.clear();
        resetFallbackSkip();
    }

    private static Route routeFor(RenderType rt, boolean triangles) {
        RenderType inner = TangyuanWorldContext.unwrapRenderType(rt);
        if (inner == null) return Route.REJECT;
        IdentityHashMap<RenderType, Route> map = triangles ? TRI_ROUTES : QUAD_ROUTES;
        Route cached = map.get(inner);
        if (cached != null) return cached;
        Route computed = computeRoute(inner, triangles ? VertexFormat.Mode.TRIANGLES : VertexFormat.Mode.QUADS);
        if (map.size() >= 2048) map.clear();
        map.put(inner, computed);
        return computed;
    }

    private static Route computeRoute(RenderType inner, VertexFormat.Mode expectedMode) {
        if (inner.m_110508_() != DefaultVertexFormat.f_85812_) return Route.REJECT;
        if (inner.m_173186_() != expectedMode) return Route.REJECT;
        String s = inner.toString();
        if (s == null || !s.startsWith("RenderType[")) return Route.REJECT;
        int end = s.indexOf(':', 11);
        if (end <= 11) {
            end = s.indexOf(']', 11);
        }
        if (end <= 11) return Route.REJECT;
        String name = s.substring(11, end);
        return switch (name) {
            case "entity_solid",
                 "entity_cutout",
                 "entity_cutout_no_cull",
                 "entity_cutout_no_cull_z_offset",
                 "entity_smooth_cutout",
                 "armor_cutout_no_cull",
                 "bedrock_poly_mesh_cutout" -> Route.OPAQUE;
            case "entity_translucent",
                 "entity_translucent_cull" -> Route.OPAQUE_ONLY_FULL_ALPHA;
            case "eyes",
                 "entity_decal",
                 "entity_translucent_emissive",
                 "poly_mesh_translucent_emissive" -> Route.EFFECT;
            default -> Route.REJECT;
        };
    }

    public static int tryRenderRiggedModel(
            BakedBedrockModel model,
            BakedBoneDefinition[] bones,
            BakedGeometryChunk[] chunkByBone,
            BakedGeometryChunk rootChunk,
            BakedModelInstance instance,
            PoseStack poseStack,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a,
            boolean renderQuads
    ) {
        SbmAdapter adapter = SbmAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return RIGGED_FALLBACK_ALLOW_CHUNKS;
        if (!TangyuanWorldContext.isWorldActive()) return RIGGED_FALLBACK_ALLOW_CHUNKS;
        if (model == null || bones == null || instance == null || poseStack == null || consumer == null) {
            return RIGGED_FALLBACK_ALLOW_CHUNKS;
        }
        Object breakerKey = model.getClass();
        if (adapter.isBypassed(breakerKey)) return RIGGED_FALLBACK_ALLOW_CHUNKS;
        try {
            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return RIGGED_FALLBACK_SKIP_CHUNKS;
            }
            boolean triangles = !renderQuads;
            Route route = routeFor(rt, triangles);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt(rt);
                return RIGGED_FALLBACK_SKIP_CHUNKS;
            }
            TangyuanRiggedMesh mesh = renderQuads
                    ? SbmRiggedMesher.getOrBuildRiggedQuads(model, bones, chunkByBone, rootChunk)
                    : SbmRiggedMesher.getOrBuildRiggedVertices(model, bones, chunkByBone, rootChunk);
            if (mesh == SbmRiggedMesher.EMPTY_SENTINEL) {
                return RIGGED_HANDLED;
            }
            if (mesh == SbmRiggedMesher.INVALID_SENTINEL) {
                adapter.recordRejMesh();
                return RIGGED_FALLBACK_ALLOW_CHUNKS;
            }

            int slotCount = bones.length + 1;
            float[] palette = resolvePalette(model, bones, instance, renderQuads);

            boolean isEffect = (route == Route.EFFECT);
            TangyuanQueue queue = isEffect ? adapter.effectQueue() : adapter.opaqueQueue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(poseStack.m_85850_(), SCRATCH_POSE);

            if (!queue.submitRiggedFast(rt, mesh, proj, SCRATCH_POSE, palette, slotCount, r, g, b, a, light, overlay, frameId)) {
                adapter.recordRejPipe();
                return RIGGED_FALLBACK_ALLOW_CHUNKS;
            }
            if (triangles) {
                adapter.recordRiggedVertexSubmitted(isEffect);
            } else {
                adapter.recordRiggedQuadSubmitted(isEffect);
            }
            return RIGGED_HANDLED;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return RIGGED_FALLBACK_ALLOW_CHUNKS;
        }
    }

    private static float[] resolvePalette(
            BakedBedrockModel model,
            BakedBoneDefinition[] bones,
            BakedModelInstance instance,
            boolean renderQuads
    ) {
        int boneCount = bones.length;
        int slotCount = boneCount + 1;
        if (SbmAdapter.INSTANCE.isAnimOptEnabled() && instance instanceof CachedSbmInstance cache) {
            int palLen = slotCount * 16;
            int snapLen = boneCount * 11;
            float[] pal = cache.shanhaiscroll$getCachedPalette();
            long frameId = TangyuanWorldContext.frameId();
            if (frameId != 0L
                    && cache.shanhaiscroll$getStaticPaletteFrameId() == frameId
                    && cache.shanhaiscroll$isPaletteValid()
                    && cache.shanhaiscroll$getPaletteModel() == model
                    && pal != null && pal.length >= palLen) {
                SbmAdapter.INSTANCE.recordStaticPaletteSkip();
                return pal;
            }
            boolean valid = cache.shanhaiscroll$isPaletteValid()
                    && cache.shanhaiscroll$getPaletteModel() == model
                    && pal != null && pal.length >= palLen;
            if (pal == null || pal.length < palLen) {
                pal = new float[palLen];
                cache.shanhaiscroll$setCachedPalette(pal);
                cache.shanhaiscroll$setVehiclePoseValid(false);
                cache.shanhaiscroll$setStaticPaletteFrameId(0L);
                valid = false;
            }
            float[] snap = cache.shanhaiscroll$getPoseSnapshot();
            if (snap == null || snap.length < snapLen) {
                snap = new float[snapLen];
                cache.shanhaiscroll$setPoseSnapshot(snap);
                valid = false;
            }
            for (int i = 0; i < boneCount; i++) {
                BakedBoneDefinition def = bones[i];
                if (def == null || (!def.hasQuadsInTree() && !def.hasVerticesInTree())) continue;
                BoneState st = instance.getBone(i);
                int base = i * 11;
                if (st == null || !st.visible) {
                    if (snap[base + 10] != 0.0F) {
                        valid = false;
                        snap[base + 10] = 0.0F;
                    }
                } else {
                    float flags = st.illuminated ? 3.0F : 1.0F;
                    float x = st.x, y = st.y, z = st.z;
                    float qx = st.rotation.x, qy = st.rotation.y, qz = st.rotation.z, qw = st.rotation.w;
                    float sx = st.xScale, sy = st.yScale, sz = st.zScale;
                    if (valid) {
                        if (snap[base] != x || snap[base + 1] != y || snap[base + 2] != z
                                || snap[base + 3] != qx || snap[base + 4] != qy
                                || snap[base + 5] != qz || snap[base + 6] != qw
                                || snap[base + 7] != sx || snap[base + 8] != sy || snap[base + 9] != sz
                                || snap[base + 10] != flags) {
                            valid = false;
                        }
                    }
                    if (!valid) {
                        snap[base] = x;
                        snap[base + 1] = y;
                        snap[base + 2] = z;
                        snap[base + 3] = qx;
                        snap[base + 4] = qy;
                        snap[base + 5] = qz;
                        snap[base + 6] = qw;
                        snap[base + 7] = sx;
                        snap[base + 8] = sy;
                        snap[base + 9] = sz;
                        snap[base + 10] = flags;
                    }
                }
            }
            if (valid) {
                SbmAdapter.INSTANCE.recordPaletteHit();
                return pal;
            }
            SbmAdapter.INSTANCE.recordPaletteMiss();
            IDENTITY.get(pal, 0);
            for (int s = 1; s < slotCount; s++) {
                TangyuanRiggedMesh.writeHiddenBone(pal, s);
            }
            for (int i = 0; i < boneCount; i++) {
                BakedBoneDefinition def = bones[i];
                if (def != null && def.parentIndex() < 0) {
                    walkSbmBone(bones, instance, i, IDENTITY, false, renderQuads, true, pal, 0);
                }
            }
            cache.shanhaiscroll$setPaletteModel(model);
            cache.shanhaiscroll$setPaletteValid(true);
            return pal;
        }

        float[] palette = ensurePalette(slotCount);
        IDENTITY.get(palette, 0);
        for (int s = 1; s < slotCount; s++) {
            TangyuanRiggedMesh.writeHiddenBone(palette, s);
        }
        for (int i = 0; i < boneCount; i++) {
            BakedBoneDefinition def = bones[i];
            if (def != null && def.parentIndex() < 0) {
                walkSbmBone(bones, instance, i, IDENTITY, false, renderQuads, false, palette, 0);
            }
        }
        return palette;
    }

    private static void walkSbmBone(
            BakedBoneDefinition[] bones,
            BakedModelInstance instance,
            int boneIdx,
            Matrix4f parentMat,
            boolean parentIlluminated,
            boolean renderQuads,
            boolean unified,
            float[] palette,
            int depth
    ) {
        if (boneIdx < 0 || boneIdx >= bones.length) return;
        BakedBoneDefinition def = bones[boneIdx];
        if (def == null) return;
        if (unified) {
            if (!def.hasQuadsInTree() && !def.hasVerticesInTree()) return;
        } else {
            if (renderQuads ? !def.hasQuadsInTree() : !def.hasVerticesInTree()) return;
        }
        BoneState st = instance.getBone(boneIdx);
        if (st == null || !st.visible) return;

        boolean effIllum = parentIlluminated || st.illuminated;
        Matrix4f m = ensureStackSlot(depth).set(parentMat);
        Matrix4f folded = def.foldedParentTransform();
        if (folded != null) {
            m.mul(folded);
        }
        if (st.x != 0.0F || st.y != 0.0F || st.z != 0.0F) {
            m.translate(st.x / 16.0F, st.y / 16.0F, st.z / 16.0F);
        }
        if (((BoneDefinition) def).rotateAroundPivot()) {
            float px = def.pivotX(), py = def.pivotY(), pz = def.pivotZ();
            m.translate(px, py, pz);
            m.rotate(st.rotation);
            m.scale(st.xScale, st.yScale, st.zScale);
            m.translate(-px, -py, -pz);
        } else {
            m.rotate(st.rotation);
            m.scale(st.xScale, st.yScale, st.zScale);
        }

        int slot = boneIdx + 1;
        m.get(palette, slot * 16);
        if (effIllum) {
            TangyuanRiggedMesh.markBoneIlluminated(palette, slot);
        } else {
            TangyuanRiggedMesh.clearBoneIlluminated(palette, slot);
        }

        int[] children = def.children();
        if (children != null) {
            for (int i = 0; i < children.length; i++) {
                walkSbmBone(bones, instance, children[i], m, effIllum, renderQuads, unified, palette, depth + 1);
            }
        }
    }

    public static boolean tryRenderQuads(
            BakedGeometryChunk chunk,
            PoseStack poseStack,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        return tryRender(chunk, poseStack, consumer, light, overlay, r, g, b, a, false);
    }

    public static boolean tryRenderVertices(
            BakedGeometryChunk chunk,
            PoseStack poseStack,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        return tryRender(chunk, poseStack, consumer, light, overlay, r, g, b, a, true);
    }

    private static boolean tryRender(
            BakedGeometryChunk chunk,
            PoseStack poseStack,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a,
            boolean triangles
    ) {
        SbmAdapter adapter = SbmAdapter.INSTANCE;
        if (isSkippingChunkFallback()) return false;
        if (!adapter.isFrameEnabled()) return false;
        if (!TangyuanWorldContext.isWorldActive()) return false;
        if (chunk == null || poseStack == null || consumer == null) return false;
        Object breakerKey = chunk.getClass();
        if (adapter.isBypassed(breakerKey)) return false;
        try {
            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }
            Route route = routeFor(rt, triangles);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt(rt);
                return false;
            }
            TangyuanMesh mesh = triangles
                    ? SbmChunkMesher.getOrBuildVertices(chunk)
                    : SbmChunkMesher.getOrBuildQuads(chunk);
            if (mesh == SbmChunkMesher.EMPTY_SENTINEL) {
                return true;
            }
            if (mesh == SbmChunkMesher.INVALID_SENTINEL) {
                adapter.recordRejMesh();
                return false;
            }
            boolean isEffect = (route == Route.EFFECT);
            TangyuanQueue queue = isEffect ? adapter.effectQueue() : adapter.opaqueQueue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(poseStack.m_85850_(), SCRATCH_POSE);

            if (!queue.submitMeshFast(rt, mesh, proj, SCRATCH_POSE, r, g, b, a, light, overlay, frameId)) {
                adapter.recordRejPipe();
                return false;
            }
            if (triangles) {
                adapter.recordVertexSubmitted(isEffect);
            } else {
                adapter.recordQuadSubmitted(isEffect);
            }
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }
}
