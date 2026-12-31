package shanhaiscroll.tacz;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tacz.guns.client.model.FunctionalBedrockPart;
import com.tacz.guns.client.model.IFunctionalRenderer;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.model.functional.LeftHandRender;
import com.tacz.guns.client.model.functional.MuzzleFlashRender;
import com.tacz.guns.client.model.functional.RightHandRender;
import com.tacz.guns.client.model.functional.ShellRender;
import com.tacz.guns.client.model.functional.TextShowRender;
import it.unimi.dsi.fastutil.objects.ObjectList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import tangyuan.api.TangyuanMesh;
import tangyuan.api.TangyuanQueue;
import tangyuan.api.TangyuanWorldContext;

/**
 * TACZ BedrockModel, FunctionalBedrockPart, BedrockAttachmentModel & BedrockPart
 * GPU-resident rendering pipeline with single-pass reentrant traversal and lazy
 * VertexConsumer fallback. Uses exclusively tangyuan.api.*.
 */
public final class TaczRenderPipeline {
    private static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

    private static final IdentityHashMap<RenderType, Boolean> RT_SUPPORTED = new IdentityHashMap<>(32);
    private static final Matrix4f BASE_POSE = new Matrix4f();
    private static final Matrix4f SUBMIT_POSE = new Matrix4f();
    private static Matrix4f[] LOCAL_POSE = new Matrix4f[32];
    private static LazyVertexConsumer[] LAZY_POOL = new LazyVertexConsumer[8];
    private static int activePoseDepth = 0;
    private static int activeCallDepth = 0;

    static {
        for (int i = 0; i < LOCAL_POSE.length; i++) {
            LOCAL_POSE[i] = new Matrix4f();
        }
        for (int i = 0; i < LAZY_POOL.length; i++) {
            LAZY_POOL[i] = new LazyVertexConsumer();
        }
    }

    private TaczRenderPipeline() {
    }

    public static void onReset() {
        RT_SUPPORTED.clear();
        activePoseDepth = 0;
        activeCallDepth = 0;
        for (int i = 0; i < LAZY_POOL.length; i++) {
            LAZY_POOL[i].clear();
        }
    }

    private static Matrix4f ensurePoseSlot(int depth) {
        if (depth >= LOCAL_POSE.length) {
            int oldLen = LOCAL_POSE.length;
            LOCAL_POSE = Arrays.copyOf(LOCAL_POSE, depth + 16);
            for (int i = oldLen; i < LOCAL_POSE.length; i++) {
                LOCAL_POSE[i] = new Matrix4f();
            }
        }
        return LOCAL_POSE[depth];
    }

    private static LazyVertexConsumer ensureLazySlot(int depth) {
        if (depth >= LAZY_POOL.length) {
            int oldLen = LAZY_POOL.length;
            LAZY_POOL = Arrays.copyOf(LAZY_POOL, depth + 4);
            for (int i = oldLen; i < LAZY_POOL.length; i++) {
                LAZY_POOL[i] = new LazyVertexConsumer();
            }
        }
        return LAZY_POOL[depth];
    }

    private static boolean isWorldDisplayContext(ItemDisplayContext ctx) {
        if (ctx == null) return false;
        return switch (ctx) {
            case NONE, GROUND, FIXED, THIRD_PERSON_LEFT_HAND, THIRD_PERSON_RIGHT_HAND, HEAD -> true;
            case GUI, FIRST_PERSON_LEFT_HAND, FIRST_PERSON_RIGHT_HAND -> false;
        };
    }

    public static boolean shouldFastPathThirdPersonGun(ItemDisplayContext ctx) {
        return TaczAdapter.INSTANCE.isFrameEnabled()
                && isWorldDisplayContext(ctx)
                && TangyuanWorldContext.isWorldActive();
    }

    private static boolean isSupportedRenderType(RenderType rt) {
        RenderType inner = TangyuanWorldContext.unwrapRenderType(rt);
        if (inner == null) return false;
        Boolean cached = RT_SUPPORTED.get(inner);
        if (cached != null) return cached;
        boolean ok = computeSupported(inner);
        if (RT_SUPPORTED.size() >= 2048) RT_SUPPORTED.clear();
        RT_SUPPORTED.put(inner, ok ? Boolean.TRUE : Boolean.FALSE);
        return ok;
    }

    private static boolean computeSupported(RenderType rt) {
        if (rt.m_110508_() != DefaultVertexFormat.f_85812_) return false;
        if (rt.m_173186_() != VertexFormat.Mode.QUADS) return false;
        String s = rt.toString();
        if (s == null || !s.startsWith("RenderType[")) return false;
        int end = s.indexOf(':', 11);
        if (end <= 11) {
            end = s.indexOf(']', 11);
        }
        if (end <= 11) return false;
        String name = s.substring(11, end);
        return switch (name) {
            case "entity_solid",
                 "entity_cutout",
                 "entity_cutout_no_cull",
                 "entity_cutout_no_cull_z_offset",
                 "entity_smooth_cutout",
                 "entity_translucent",
                 "entity_translucent_cull" -> true;
            default -> false;
        };
    }

    private static void applyBedrockTransform(Matrix4f dst, Matrix4f parent, BedrockPart part) {
        dst.set(parent);
        if (part.offsetX != 0.0F || part.offsetY != 0.0F || part.offsetZ != 0.0F) {
            dst.translate(part.offsetX, part.offsetY, part.offsetZ);
        }
        if (part.x != 0.0F || part.y != 0.0F || part.z != 0.0F) {
            dst.translate(part.x / 16.0F, part.y / 16.0F, part.z / 16.0F);
        }
        if (part.xRot != 0.0F || part.yRot != 0.0F || part.zRot != 0.0F) {
            dst.rotateZYX(part.zRot, part.yRot, part.xRot);
        }
        Quaternionf q = part.additionalQuaternion;
        if (q != null && (q.x != 0.0F || q.y != 0.0F || q.z != 0.0F || q.w != 1.0F)) {
            dst.rotate(q);
        }
        if (part.xScale != 1.0F || part.yScale != 1.0F || part.zScale != 1.0F) {
            dst.scale(part.xScale, part.yScale, part.zScale);
        }
    }

    private static long submitNode(
            TaczAdapter adapter,
            TangyuanQueue queue,
            RenderType rt,
            Matrix4f proj,
            Matrix4f mv,
            boolean mvIdentity,
            long frameId,
            PoseStack poseStack,
            ItemDisplayContext ctx,
            LazyVertexConsumer lazy,
            BedrockPart part,
            Matrix4f parentLocalPose,
            int depth,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        if (part == null) return 0L;
        int effectiveLight = part.illuminated ? FULL_BRIGHT_LIGHT : light;

        if (part instanceof FunctionalBedrockPart fp && fp.functionalRenderer != null) {
            // Must invoke apply(fp) even when fp.visible == false, since hiddenRender callbacks mutate visibility.
            IFunctionalRenderer func = fp.functionalRenderer.apply(fp);
            if (func != null) {
                adapter.recordFuncHit();
                if (func instanceof LeftHandRender
                        || func instanceof RightHandRender
                        || func instanceof TextShowRender) {
                    return 0L;
                }
                if ((func instanceof MuzzleFlashRender && !MuzzleFlashRender.isSelf)
                        || (func instanceof ShellRender && !ShellRender.isSelf)) {
                    return 0L;
                }
                Matrix4f localPose = ensurePoseSlot(depth);
                applyBedrockTransform(localPose, parentLocalPose, fp);
                int prevPoseDepth = activePoseDepth;
                activePoseDepth = depth + 1;
                poseStack.m_85836_();
                try {
                    PoseStack.Pose last = poseStack.m_85850_();
                    last.m_252922_().set(localPose);
                    localPose.normal(last.m_252943_());
                    func.render(poseStack, lazy, ctx, effectiveLight, overlay);
                } finally {
                    poseStack.m_85849_();
                    activePoseDepth = prevPoseDepth;
                }
                return 0L;
            }
        }

        if (!part.visible) return 0L;
        boolean hasCubes = part.cubes != null && !part.cubes.isEmpty();
        ObjectList<BedrockPart> children = part.children;
        boolean hasChildren = children != null && !children.isEmpty();
        if (!hasCubes && !hasChildren) return 0L;

        Matrix4f localPose = ensurePoseSlot(depth);
        applyBedrockTransform(localPose, parentLocalPose, part);

        long count = 0L;
        if (hasCubes) {
            TangyuanMesh mesh = BedrockPartMesher.getOrBuild(part);
            if (mesh == BedrockPartMesher.INVALID_SENTINEL) {
                poseStack.m_85836_();
                try {
                    PoseStack.Pose last = poseStack.m_85850_();
                    last.m_252922_().set(localPose);
                    localPose.normal(last.m_252943_());
                    part.compile(last, lazy.resolve(), effectiveLight, overlay, r, g, b, a);
                } finally {
                    poseStack.m_85849_();
                }
            } else if (mesh != BedrockPartMesher.EMPTY_SENTINEL) {
                Matrix4f submitPose = mvIdentity ? localPose : mv.mul(localPose, SUBMIT_POSE);
                if (queue.submitMeshFast(rt, mesh, proj, submitPose, r, g, b, a, effectiveLight, overlay, frameId)) {
                    count++;
                }
            }
        }
        if (hasChildren) {
            for (int i = 0, n = children.size(); i < n; i++) {
                count += submitNode(
                        adapter, queue, rt, proj, mv, mvIdentity, frameId,
                        poseStack, ctx, lazy,
                        children.get(i), localPose, depth + 1,
                        effectiveLight, overlay, r, g, b, a
                );
            }
        }
        return count;
    }

    public static boolean tryRenderBedrockModel(
            List<BedrockPart> roots,
            List<IFunctionalRenderer> delegateRenderers,
            PoseStack poseStack,
            ItemDisplayContext ctx,
            RenderType rt,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        TaczAdapter adapter = TaczAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!isWorldDisplayContext(ctx) || a < 0.999F || !TangyuanWorldContext.isWorldActive()) return false;
        if (roots == null || poseStack == null) return false;
        Object breakerKey = roots.isEmpty() ? null : (roots.get(0) != null ? roots.get(0).getClass() : null);
        if (adapter.isBypassed(breakerKey)) return false;

        if (!isSupportedRenderType(rt)) {
            adapter.recordRejRt();
            return false;
        }
        TangyuanQueue queue = adapter.queue();
        Matrix4f proj = TangyuanWorldContext.projectionMatrix();
        if (!queue.available() || !queue.canSubmitProjection(proj)) {
            adapter.recordRejPipe();
            return false;
        }

        int savedPoseDepth = activePoseDepth;
        int savedCallDepth = activeCallDepth;
        long t0 = (savedCallDepth == 0) ? System.nanoTime() : 0L;
        activeCallDepth = savedCallDepth + 1;
        LazyVertexConsumer lazy = ensureLazySlot(savedCallDepth);
        lazy.init(rt);
        try {
            long frameId = TangyuanWorldContext.frameId();
            Matrix4f mv = RenderSystem.getModelViewMatrix();
            boolean mvIdentity = (mv.properties() & Matrix4fc.PROPERTY_IDENTITY) != 0;

            Matrix4f baseLocal = ensurePoseSlot(savedPoseDepth).set(poseStack.m_85850_().m_252922_());
            long submitted = 0L;
            for (int i = 0, n = roots.size(); i < n; i++) {
                submitted += submitNode(
                        adapter, queue, rt, proj, mv, mvIdentity, frameId,
                        poseStack, ctx, lazy,
                        roots.get(i), baseLocal, savedPoseDepth + 1,
                        light, overlay, r, g, b, a
                );
            }
            activePoseDepth = savedPoseDepth;

            if (delegateRenderers != null && !delegateRenderers.isEmpty()) {
                try {
                    for (int i = 0, n = delegateRenderers.size(); i < n; i++) {
                        IFunctionalRenderer dr = delegateRenderers.get(i);
                        if (dr != null) {
                            dr.render(poseStack, lazy, ctx, light, overlay);
                        }
                    }
                } finally {
                    delegateRenderers.clear();
                }
            }

            adapter.recordSubmitted(submitted);
            adapter.recordModelHit();
            adapter.recordEndBatchSkip();
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        } finally {
            lazy.clear();
            activePoseDepth = savedPoseDepth;
            activeCallDepth = savedCallDepth;
            if (savedCallDepth == 0 && t0 != 0L) {
                adapter.recordCpuNs(System.nanoTime() - t0);
            }
        }
    }

    public static boolean tryRenderTempPart(
            PoseStack poseStack,
            ItemDisplayContext ctx,
            RenderType rt,
            int light,
            int overlay,
            List<BedrockPart> path
    ) {
        TaczAdapter adapter = TaczAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (!isWorldDisplayContext(ctx) || !TangyuanWorldContext.isWorldActive()) return false;
        if (poseStack == null || path == null || path.isEmpty()) return false;
        BedrockPart lastPart = path.get(path.size() - 1);
        Object breakerKey = lastPart != null ? lastPart.getClass() : null;
        if (adapter.isBypassed(breakerKey)) return false;

        if (!isSupportedRenderType(rt)) {
            adapter.recordRejRt();
            return false;
        }
        TangyuanQueue queue = adapter.queue();
        Matrix4f proj = TangyuanWorldContext.projectionMatrix();
        if (!queue.available() || !queue.canSubmitProjection(proj)) {
            adapter.recordRejPipe();
            return false;
        }

        int savedPoseDepth = activePoseDepth;
        int savedCallDepth = activeCallDepth;
        long t0 = (savedCallDepth == 0) ? System.nanoTime() : 0L;
        activeCallDepth = savedCallDepth + 1;
        LazyVertexConsumer lazy = ensureLazySlot(savedCallDepth);
        lazy.init(rt);
        try {
            long frameId = TangyuanWorldContext.frameId();
            Matrix4f mv = RenderSystem.getModelViewMatrix();
            boolean mvIdentity = (mv.properties() & Matrix4fc.PROPERTY_IDENTITY) != 0;

            Matrix4f pA = ensurePoseSlot(savedPoseDepth).set(poseStack.m_85850_().m_252922_());
            Matrix4f pB = ensurePoseSlot(savedPoseDepth + 1);
            int lastIdx = path.size() - 1;
            for (int i = 0; i < lastIdx; i++) {
                BedrockPart p = path.get(i);
                if (p != null) {
                    applyBedrockTransform(pB, pA, p);
                    Matrix4f tmp = pA;
                    pA = pB;
                    pB = tmp;
                }
            }

            BedrockPart target = path.get(lastIdx);
            long submitted = 0L;
            if (target != null) {
                boolean prevVisible = target.visible;
                target.visible = true;
                activePoseDepth = savedPoseDepth + 2;
                try {
                    submitted = submitNode(
                            adapter, queue, rt, proj, mv, mvIdentity, frameId,
                            poseStack, ctx, lazy,
                            target, pA, savedPoseDepth + 2,
                            light, overlay, 1.0F, 1.0F, 1.0F, 1.0F
                    );
                } finally {
                    target.visible = prevVisible;
                }
            }

            adapter.recordSubmitted(submitted);
            adapter.recordTempPartHit();
            adapter.recordEndBatchSkip();
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        } finally {
            lazy.clear();
            activePoseDepth = savedPoseDepth;
            activeCallDepth = savedCallDepth;
            if (savedCallDepth == 0 && t0 != 0L) {
                adapter.recordCpuNs(System.nanoTime() - t0);
            }
        }
    }

    private static boolean canMeshSubtree(BedrockPart part) {
        if (part == null || !part.visible) return true;
        if (part.getClass() != BedrockPart.class) return false;
        ObjectList<com.tacz.guns.client.model.bedrock.BedrockCube> cubes = part.cubes;
        if (cubes != null && !cubes.isEmpty()) {
            if (BedrockPartMesher.getOrBuild(part) == BedrockPartMesher.INVALID_SENTINEL) {
                return false;
            }
        }
        ObjectList<BedrockPart> children = part.children;
        if (children != null && !children.isEmpty()) {
            for (int i = 0, n = children.size(); i < n; i++) {
                if (!canMeshSubtree(children.get(i))) {
                    return false;
                }
            }
        }
        return true;
    }

    private static long submitPureSubtree(
            TangyuanQueue queue,
            RenderType rt,
            Matrix4f proj,
            long frameId,
            BedrockPart part,
            Matrix4f parentPose,
            int depth,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        if (part == null || !part.visible) return 0L;
        boolean hasCubes = part.cubes != null && !part.cubes.isEmpty();
        ObjectList<BedrockPart> children = part.children;
        boolean hasChildren = children != null && !children.isEmpty();
        if (!hasCubes && !hasChildren) return 0L;

        int effectiveLight = part.illuminated ? FULL_BRIGHT_LIGHT : light;
        Matrix4f pose = ensurePoseSlot(depth);
        applyBedrockTransform(pose, parentPose, part);

        long count = 0L;
        if (hasCubes) {
            TangyuanMesh mesh = BedrockPartMesher.getOrBuild(part);
            if (mesh != BedrockPartMesher.EMPTY_SENTINEL && mesh != BedrockPartMesher.INVALID_SENTINEL) {
                if (queue.submitMeshFast(rt, mesh, proj, pose, r, g, b, a, effectiveLight, overlay, frameId)) {
                    count++;
                }
            }
        }
        if (hasChildren) {
            for (int i = 0, n = children.size(); i < n; i++) {
                count += submitPureSubtree(queue, rt, proj, frameId, children.get(i), pose, depth + 1, effectiveLight, overlay, r, g, b, a);
            }
        }
        return count;
    }

    public static boolean tryRenderBedrockPart(
            BedrockPart root,
            PoseStack poseStack,
            ItemDisplayContext ctx,
            VertexConsumer consumer,
            int light,
            int overlay,
            float r, float g, float b, float a
    ) {
        TaczAdapter adapter = TaczAdapter.INSTANCE;
        if (!adapter.isFrameEnabled()) return false;
        if (root == null || root.getClass() != BedrockPart.class) return false;
        if (!isWorldDisplayContext(ctx) || a < 0.999F || !TangyuanWorldContext.isWorldActive()) return false;
        if (poseStack == null || consumer == null) return false;
        Object breakerKey = root.getClass();
        if (adapter.isBypassed(breakerKey)) return false;
        int savedPoseDepth = activePoseDepth;
        try {
            RenderType rt = TangyuanWorldContext.resolveRenderType(consumer);
            if (rt == null) {
                adapter.recordRejNoConsumer();
                return false;
            }
            if (!isSupportedRenderType(rt)) {
                adapter.recordRejRt();
                return false;
            }
            if (!canMeshSubtree(root)) {
                adapter.recordRejMesh();
                return false;
            }
            TangyuanQueue queue = adapter.queue();
            Matrix4f proj = TangyuanWorldContext.projectionMatrix();
            if (!queue.available() || !queue.canSubmitProjection(proj)) {
                adapter.recordRejPipe();
                return false;
            }

            long frameId = TangyuanWorldContext.frameId();
            TangyuanWorldContext.computeModelViewPose(poseStack.m_85850_(), BASE_POSE);
            long submitted = submitPureSubtree(queue, rt, proj, frameId, root, BASE_POSE, savedPoseDepth, light, overlay, r, g, b, a);
            adapter.recordSubmitted(submitted);
            adapter.recordPartHit();
            return true;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        } finally {
            activePoseDepth = savedPoseDepth;
        }
    }

    /**
     * Pooled lazy VertexConsumer that avoids calling MultiBufferSource.getBuffer(rt)
     * unless an unaccelerated fallback or functional renderer actually writes vertices.
     */
    static final class LazyVertexConsumer implements VertexConsumer {
        private RenderType rt;
        private VertexConsumer delegate;

        void init(RenderType rt) {
            this.rt = rt;
            this.delegate = null;
        }

        void clear() {
            this.rt = null;
            this.delegate = null;
        }

        VertexConsumer resolve() {
            VertexConsumer d = this.delegate;
            if (d == null) {
                d = Minecraft.m_91087_().m_91269_().m_110104_().m_6299_(this.rt);
                this.delegate = d;
                TaczAdapter.INSTANCE.recordCpuFallback();
            }
            return d;
        }

        @Override
        public VertexConsumer m_5483_(double x, double y, double z) {
            resolve().m_5483_(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer m_6122_(int r, int g, int b, int a) {
            resolve().m_6122_(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer m_7421_(float u, float v) {
            resolve().m_7421_(u, v);
            return this;
        }

        @Override
        public VertexConsumer m_7122_(int u, int v) {
            resolve().m_7122_(u, v);
            return this;
        }

        @Override
        public VertexConsumer m_7120_(int u, int v) {
            resolve().m_7120_(u, v);
            return this;
        }

        @Override
        public VertexConsumer m_5601_(float nx, float ny, float nz) {
            resolve().m_5601_(nx, ny, nz);
            return this;
        }

        @Override
        public void m_5752_() {
            resolve().m_5752_();
        }

        @Override
        public void m_7404_(int r, int g, int b, int a) {
            resolve().m_7404_(r, g, b, a);
        }

        @Override
        public void m_141991_() {
            resolve().m_141991_();
        }

        @Override
        public void m_5954_(
                float x, float y, float z,
                float r, float g, float b, float a,
                float u, float v,
                int overlay, int light,
                float nx, float ny, float nz
        ) {
            resolve().m_5954_(x, y, z, r, g, b, a, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public VertexConsumer m_85950_(float r, float g, float b, float a) {
            resolve().m_85950_(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer m_193479_(int argb) {
            resolve().m_193479_(argb);
            return this;
        }

        @Override
        public VertexConsumer m_85969_(int light) {
            resolve().m_85969_(light);
            return this;
        }

        @Override
        public VertexConsumer m_86008_(int overlay) {
            resolve().m_86008_(overlay);
            return this;
        }

        @Override
        public VertexConsumer m_252986_(Matrix4f pose, float x, float y, float z) {
            resolve().m_252986_(pose, x, y, z);
            return this;
        }

        @Override
        public VertexConsumer m_252939_(Matrix3f normal, float nx, float ny, float nz) {
            resolve().m_252939_(normal, nx, ny, nz);
            return this;
        }
    }
}
