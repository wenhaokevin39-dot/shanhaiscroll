package shanhaiscroll.tlm;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.AbstractBedrockEntityModel;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockPart;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoMesh;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoModel;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.objects.ObjectList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import shanhaiscroll.mixin.TlmAnimatedGeoModelAccessor;
import tangyuan.api.TangyuanMesh;
import tangyuan.api.TangyuanQueue;
import tangyuan.api.TangyuanRiggedMesh;
import tangyuan.api.TangyuanWorldContext;

/**
 * TouhouLittleMaid GPU-resident rendering pipeline covering both built-in
 * geckolib3 GeoMesh and embedded simplebedrockmodel BedrockPart.
 * Uses exclusively tangyuan.api.*.
 */
public final class TlmRenderPipeline {
    private enum Route {
        REJECT,
        OPAQUE,
        OPAQUE_ONLY_FULL_ALPHA,
        EFFECT
    }

    private static final IdentityHashMap<RenderType, Route> RT_ROUTES = new IdentityHashMap<>(32);
    private static final Matrix4f SCRATCH_POSE = new Matrix4f();
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final int[] CURSOR = new int[1];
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

    private TlmRenderPipeline() {
    }

    public static void onReset() {
        RT_ROUTES.clear();
    }

    private static Route routeFor(RenderType rt) {
        RenderType inner = TangyuanWorldContext.unwrapRenderType(rt);
        if (inner == null) return Route.REJECT;
        Route cached = RT_ROUTES.get(inner);
        if (cached != null) return cached;
        Route computed = computeRoute(inner);
        if (RT_ROUTES.size() >= 2048) RT_ROUTES.clear();
        RT_ROUTES.put(inner, computed);
        return computed;
    }

    private static Route computeRoute(RenderType inner) {
        if (inner.m_110508_() != DefaultVertexFormat.f_85812_) return Route.REJECT;
        if (inner.m_173186_() != VertexFormat.Mode.QUADS) return Route.REJECT;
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
                 "armor_cutout_no_cull" -> Route.OPAQUE;
            case "entity_translucent",
                 "entity_translucent_cull" -> Route.OPAQUE_ONLY_FULL_ALPHA;
            case "eyes",
                 "entity_decal",
                 "entity_translucent_emissive" -> Route.EFFECT;
            default -> Route.REJECT;
        };
    }

    public static boolean tryRenderRiggedGeoModel(
            AnimatedGeoModel model,
            RenderType renderType,
            PoseStack poseStack,
            MultiBufferSource rtb,
            VertexConsumer bufferIn,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        TlmAdapter adapter = TlmAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!TangyuanWorldContext.isWorldActive()) return false;
        if (model == null || poseStack == null || bufferIn == null) return false;
        Object breakerKey = model.getClass();
        if (adapter.isBypassed(breakerKey)) return false;
        try {
            RenderType rt = TangyuanWorldContext.resolveRenderType(bufferIn);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }
            Route route = routeFor(rt);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt();
                return false;
            }
            GeoModel geoModel = ((TlmAnimatedGeoModelAccessor) model).shanhaiscroll$geoModel();
            TangyuanRiggedMesh mesh = TlmRiggedGeoMesher.getOrBuild(geoModel);
            if (mesh == TlmRiggedGeoMesher.EMPTY_SENTINEL) {
                return true;
            }
            if (mesh == TlmRiggedGeoMesher.INVALID_SENTINEL) {
                adapter.recordRejMesh();
                return false;
            }
            int boneCount = TlmRiggedGeoMesher.getBoneCount(geoModel);
            if (boneCount <= 0) return true;

            float[] palette = ensurePalette(boneCount);
            List<AnimatedGeoBone> top = model.topLevelBones();
            if (top == null) return false;
            CURSOR[0] = 0;
            for (int i = 0, n = top.size(); i < n; i++) {
                walkTlmGeoBone(top.get(i), IDENTITY, palette, CURSOR, 0, boneCount);
            }
            if (CURSOR[0] != boneCount) {
                // Structure mismatch with cached GeoModel -> clean fallback to per-bone path
                return false;
            }

            boolean isEffect = (route == Route.EFFECT);
            TangyuanQueue queue = isEffect ? adapter.effectQueue() : adapter.opaqueQueue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(poseStack.m_85850_(), SCRATCH_POSE);

            if (!queue.submitRiggedFast(rt, mesh, proj, SCRATCH_POSE, palette, boneCount, r, g, b, a, light, overlay, frameId)) {
                adapter.recordRejPipe();
                return false;
            }
            adapter.recordRiggedGeoSubmitted(isEffect);
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }

    private static void hideGeoSubtree(AnimatedGeoBone bone, float[] palette, int[] cursor, int limit) {
        if (bone == null || cursor[0] >= limit) return;
        int id = cursor[0]++;
        TangyuanRiggedMesh.writeHiddenBone(palette, id);
        List<AnimatedGeoBone> children = bone.children();
        if (children != null) {
            for (int i = 0, n = children.size(); i < n; i++) {
                hideGeoSubtree(children.get(i), palette, cursor, limit);
            }
        }
    }

    private static void walkTlmGeoBone(
            AnimatedGeoBone bone,
            Matrix4f parentMat,
            float[] palette,
            int[] cursor,
            int depth,
            int limit
    ) {
        if (bone == null) return;
        int myId = cursor[0]++;
        if (myId >= limit) return;

        float sx = bone.getScaleX(), sy = bone.getScaleY(), sz = bone.getScaleZ();
        int nonZero = (sx != 0.0F ? 1 : 0) + (sy != 0.0F ? 1 : 0) + (sz != 0.0F ? 1 : 0);
        if (nonZero < 2) {
            TangyuanRiggedMesh.writeHiddenBone(palette, myId);
            List<AnimatedGeoBone> children = bone.children();
            if (children != null) {
                for (int i = 0, n = children.size(); i < n; i++) {
                    hideGeoSubtree(children.get(i), palette, cursor, limit);
                }
            }
            return;
        }

        Matrix4f m = ensureStackSlot(depth).set(parentMat);
        float px = bone.getPivotX() / 16.0F;
        float py = bone.getPivotY() / 16.0F;
        float pz = bone.getPivotZ() / 16.0F;
        m.translate(-bone.getPositionX() / 16.0F, bone.getPositionY() / 16.0F, bone.getPositionZ() / 16.0F);
        m.translate(px, py, pz);
        float rx = bone.getRotationX(), ry = bone.getRotationY(), rz = bone.getRotationZ();
        if (rz != 0.0F || ry != 0.0F || rx != 0.0F) {
            m.rotateZYX(rz, ry, rx);
        }
        m.scale(sx, sy, sz);
        m.translate(-px, -py, -pz);

        if (bone.isHidden() || bone.cubesAreHidden()) {
            TangyuanRiggedMesh.writeHiddenBone(palette, myId);
        } else {
            m.get(palette, myId * 16);
            GeoBone raw = bone.geoBone();
            if (raw != null && raw.glow()) {
                TangyuanRiggedMesh.markBoneIlluminated(palette, myId);
            } else {
                TangyuanRiggedMesh.clearBoneIlluminated(palette, myId);
            }
        }

        List<AnimatedGeoBone> children = bone.children();
        if (children != null && !children.isEmpty()) {
            if (bone.childBonesAreHiddenToo()) {
                for (int i = 0, n = children.size(); i < n; i++) {
                    hideGeoSubtree(children.get(i), palette, cursor, limit);
                }
            } else {
                for (int i = 0, n = children.size(); i < n; i++) {
                    walkTlmGeoBone(children.get(i), m, palette, cursor, depth + 1, limit);
                }
            }
        }
    }

    public static boolean tryRenderRiggedBedrockModel(
            AbstractBedrockEntityModel<?> model,
            List<BedrockPart> shouldRender,
            PoseStack poseStack,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        TlmAdapter adapter = TlmAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!TangyuanWorldContext.isWorldActive()) return false;
        if (model == null || shouldRender == null || poseStack == null || consumer == null) return false;
        Object breakerKey = model.getClass();
        if (adapter.isBypassed(breakerKey)) return false;
        try {
            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }
            Route route = routeFor(rt);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt();
                return false;
            }
            TangyuanRiggedMesh mesh = TlmRiggedBedrockMesher.getOrBuild(model, shouldRender);
            if (mesh == TlmRiggedBedrockMesher.EMPTY_SENTINEL) {
                return true;
            }
            if (mesh == TlmRiggedBedrockMesher.INVALID_SENTINEL) {
                adapter.recordRejMesh();
                return false;
            }
            int partCount = TlmRiggedBedrockMesher.getPartCount(model);
            if (partCount <= 0) return true;

            float[] palette = ensurePalette(partCount);
            CURSOR[0] = 0;
            for (int i = 0, n = shouldRender.size(); i < n; i++) {
                walkTlmBedrockPart(shouldRender.get(i), IDENTITY, false, palette, CURSOR, 0, partCount);
            }
            if (CURSOR[0] != partCount) {
                return false;
            }

            boolean isEffect = (route == Route.EFFECT);
            TangyuanQueue queue = isEffect ? adapter.effectQueue() : adapter.opaqueQueue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(poseStack.m_85850_(), SCRATCH_POSE);

            if (!queue.submitRiggedFast(rt, mesh, proj, SCRATCH_POSE, palette, partCount, r, g, b, a, light, overlay, frameId)) {
                adapter.recordRejPipe();
                return false;
            }
            adapter.recordRiggedBedrockSubmitted(isEffect);
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }

    private static void hideBedrockSubtree(BedrockPart part, float[] palette, int[] cursor, int limit) {
        if (part == null || cursor[0] >= limit) return;
        int id = cursor[0]++;
        TangyuanRiggedMesh.writeHiddenBone(palette, id);
        ObjectList<BedrockPart> children = part.children;
        if (children != null) {
            for (int i = 0, n = children.size(); i < n; i++) {
                hideBedrockSubtree(children.get(i), palette, cursor, limit);
            }
        }
    }

    private static void walkTlmBedrockPart(
            BedrockPart part,
            Matrix4f parentMat,
            boolean parentIlluminated,
            float[] palette,
            int[] cursor,
            int depth,
            int limit
    ) {
        if (part == null) return;
        int myId = cursor[0]++;
        if (myId >= limit) return;

        int tinyAxes = (Math.abs(part.xScale) < 1.0e-5F ? 1 : 0)
                + (Math.abs(part.yScale) < 1.0e-5F ? 1 : 0)
                + (Math.abs(part.zScale) < 1.0e-5F ? 1 : 0);
        if (!part.visible || tinyAxes >= 2) {
            TangyuanRiggedMesh.writeHiddenBone(palette, myId);
            ObjectList<BedrockPart> children = part.children;
            if (children != null) {
                for (int i = 0, n = children.size(); i < n; i++) {
                    hideBedrockSubtree(children.get(i), palette, cursor, limit);
                }
            }
            return;
        }

        boolean effIllum = parentIlluminated || part.illuminated;
        Matrix4f m = ensureStackSlot(depth).set(parentMat);
        m.translate(part.x / 16.0F + part.offsetX, part.y / 16.0F + part.offsetY, part.z / 16.0F + part.offsetZ);
        if (part.xRot != 0.0F || part.yRot != 0.0F || part.zRot != 0.0F) {
            m.rotateZYX(part.zRot, part.yRot, part.xRot);
        }
        if (part.additionalQuaternion != null) {
            m.rotate(part.additionalQuaternion);
        }
        m.scale(part.xScale, part.yScale, part.zScale);

        m.get(palette, myId * 16);
        if (effIllum) {
            TangyuanRiggedMesh.markBoneIlluminated(palette, myId);
        } else {
            TangyuanRiggedMesh.clearBoneIlluminated(palette, myId);
        }

        ObjectList<BedrockPart> children = part.children;
        if (children != null) {
            for (int i = 0, n = children.size(); i < n; i++) {
                walkTlmBedrockPart(children.get(i), m, effIllum, palette, cursor, depth + 1, limit);
            }
        }
    }

    public static boolean tryRenderGeoBone(
            AnimatedGeoBone bone,
            PoseStack poseStack,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        TlmAdapter adapter = TlmAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!TangyuanWorldContext.isWorldActive()) return false;
        if (bone == null || poseStack == null || consumer == null) return false;
        if (bone.isHidden() || bone.cubesAreHidden()) return true;
        Object breakerKey = bone.getClass();
        if (adapter.isBypassed(breakerKey)) return false;
        try {
            GeoBone raw = bone.geoBone();
            GeoMesh geoMesh = (raw == null) ? null : raw.cubes();
            if (geoMesh == null) return true;

            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }
            Route route = routeFor(rt);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt();
                return false;
            }
            TangyuanMesh mesh = TlmGeoMeshMesher.getOrBuild(geoMesh);
            if (mesh == TlmGeoMeshMesher.EMPTY_SENTINEL) {
                return true;
            }
            if (mesh == TlmGeoMeshMesher.INVALID_SENTINEL) {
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
            adapter.recordGeoSubmitted(isEffect);
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }

    public static boolean tryRenderBedrockPart(
            BedrockPart part,
            PoseStack.Pose pose,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        TlmAdapter adapter = TlmAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!TangyuanWorldContext.isWorldActive()) return false;
        if (part == null || pose == null || consumer == null) return false;
        Object breakerKey = part.getClass();
        if (adapter.isBypassed(breakerKey)) return false;
        try {
            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }
            Route route = routeFor(rt);
            if (route == Route.REJECT || (route == Route.OPAQUE_ONLY_FULL_ALPHA && a < 0.999F)) {
                adapter.recordRejRt();
                return false;
            }
            TangyuanMesh mesh = TlmBedrockPartMesher.getOrBuild(part);
            if (mesh == TlmBedrockPartMesher.EMPTY_SENTINEL) {
                return true;
            }
            if (mesh == TlmBedrockPartMesher.INVALID_SENTINEL) {
                adapter.recordRejMesh();
                return false;
            }
            boolean isEffect = (route == Route.EFFECT);
            TangyuanQueue queue = isEffect ? adapter.effectQueue() : adapter.opaqueQueue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(pose, SCRATCH_POSE);

            if (!queue.submitMeshFast(rt, mesh, proj, SCRATCH_POSE, r, g, b, a, light, overlay, frameId)) {
                adapter.recordRejPipe();
                return false;
            }
            adapter.recordBedrockSubmitted(isEffect);
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }
}
