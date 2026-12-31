package shanhaiscroll.mts;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import java.nio.FloatBuffer;
import java.util.Map;
import mcinterface1201.InterfaceRender;
import minecrafttransportsimulator.baseclasses.TransformationMatrix;
import minecrafttransportsimulator.rendering.RenderableData;
import minecrafttransportsimulator.rendering.RenderableVertices;
import minecrafttransportsimulator.systems.ConfigSystem;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix4f;
import tangyuan.api.TangyuanMesh;
import tangyuan.api.TangyuanQueue;
import tangyuan.api.TangyuanWorldContext;

/**
 * Zero-alloc MTS capture pipeline using shared TangyuanMesh cached directly on
 * RenderableVertices, RenderType cached directly on RenderableData, and LRU GPU
 * mesh caching for static 3D world text (MtsTextCache).
 * Uses exclusively tangyuan.api.*.
 */
public final class MtsRenderPipeline {
    private static final Matrix4f TRANSFORM_SCRATCH = new Matrix4f();
    private static final Matrix4f MV_SCRATCH = new Matrix4f();
    private static final int VOLATILE_MUTATION_LIMIT = 8;

    private static long meshGen = 1L;
    private static long passSeq = 1L;
    private static boolean inRenderCall;
    private static long renderCallStartNs;
    private static int cachedRenderingMode = -1;
    private static Map<?, ?> activeRenderTypes;

    private MtsRenderPipeline() {
    }

    public static void reset() {
        meshGen++;
        MtsColdCache.reset();
        MtsFastPaths.clear();
        MtsTextCache.clear();
        MtsShaderCompat.clear();
    }

    public static long accessTime() {
        return inRenderCall ? renderCallStartNs : System.nanoTime();
    }

    public static long meshGeneration() {
        return meshGen;
    }

    public static Map<?, ?> currentRenderTypes() {
        return activeRenderTypes;
    }

    public static boolean isRenderingModeZero() {
        return (inRenderCall ? cachedRenderingMode : readRenderingMode()) == 0;
    }

    public static void beginRenderCall(boolean blendingEnabled, Map<?, ?> renderTypes) {
        passSeq++;
        inRenderCall = true;
        activeRenderTypes = renderTypes;
        cachedRenderingMode = readRenderingMode();
        renderCallStartNs = System.nanoTime();
    }

    public static void endRenderCall(boolean blendingEnabled) {
        inRenderCall = false;
        MtsTextCache.abortCapture();
        long flushStart = System.nanoTime();
        MtsAdapter.INSTANCE.recordRenderCallSetup(blendingEnabled, flushStart - renderCallStartNs);
        MtsAdapter.INSTANCE.flushFrame();
    }

    public static boolean isInRenderCall() {
        return inRenderCall;
    }

    static Matrix4f selectProjection(boolean worldActive, boolean shadowPass, Matrix4f worldProj, Matrix4f mtsProj) {
        if (worldActive && shadowPass && worldProj != null) {
            return worldProj;
        }
        if (mtsProj != null) {
            return mtsProj;
        }
        return worldActive ? worldProj : null;
    }

    private static Matrix4f activeProjection() {
        boolean worldActive = TangyuanWorldContext.isWorldActive();
        return selectProjection(
                worldActive,
                worldActive && TangyuanWorldContext.isShadowPass(),
                worldActive ? TangyuanWorldContext.projectionMatrix() : null,
                InterfaceRender.projectionMatrix
        );
    }

    static boolean isBlendLockedOff(Object blendModeOverride, Object blendOverrideOff, boolean hasBufferOverrides) {
        return !hasBufferOverrides && blendModeOverride != null && blendModeOverride == blendOverrideOff;
    }

    private static boolean shouldSuppressBrightFlare(boolean brightBlending) {
        if (!brightBlending || !TangyuanWorldContext.isShaderPackActive()) {
            return false;
        }
        return TangyuanWorldContext.isShadowPass() || MtsShaderCompat.isBrightBlendingDisabledByShaderPack();
    }

    public static boolean submitPrebuiltTextChunk(
            RenderType rt,
            TangyuanMesh mesh,
            Matrix4f pose,
            float r, float g, float b, float a,
            int worldLightValue,
            boolean translucent,
            boolean brightBlending,
            boolean renderLit
    ) {
        MtsAdapter adapter = MtsAdapter.INSTANCE;
        Matrix4f proj = activeProjection();
        if (!adapter.canSubmit() || proj == null || rt == null || mesh == null) {
            return false;
        }
        if (shouldSuppressBrightFlare(brightBlending)) {
            return true;
        }
        RenderType submitRt = rt;
        int submitLight = worldLightValue;
        float submitAlpha = a;
        if ((renderLit || brightBlending) && TangyuanWorldContext.isShaderPackActive()) {
            submitRt = MtsShaderCompat.wrapForShaderPack(rt, translucent, brightBlending);
            submitLight = MtsShaderCompat.FULL_BRIGHT_LIGHT;
            if (brightBlending) {
                submitAlpha *= MtsShaderCompat.brightBlendingAlphaScale();
            }
        }
        TangyuanQueue queue = translucent ? adapter.translucentQueue() : adapter.opaqueQueue();
        boolean accepted = queue.submitMeshFast(
                submitRt, mesh, proj, pose,
                r, g, b, submitAlpha,
                submitLight, OverlayTexture.f_118083_, passSeq
        );
        if (accepted) {
            adapter.recordSubmitted(translucent, false);
            return true;
        }
        adapter.recordRejPipe();
        return false;
    }

    public static boolean handleVertices(RenderableData data, boolean changedSinceLastRender, boolean renderingGUI,
                                         Map<?, ?> renderTypes) {
        MtsAdapter adapter = MtsAdapter.INSTANCE;
        Object breakerKey = (data != null)
                ? (data.texture != null ? data.texture : (data.vertexObject != null ? data.vertexObject.getClass() : null))
                : null;
        if (adapter.isBypassed(breakerKey)) {
            return false;
        }
        try {
            Matrix4f proj = activeProjection();
            if (!adapter.canSubmit() || proj == null
                    || data == null || data.vertexObject == null || renderingGUI) {
                return false;
            }
            int mode = inRenderCall ? cachedRenderingMode : readRenderingMode();
            if (mode != 0) {
                return false;
            }

            RenderableVertices v = data.vertexObject;
            if (v.isLines) {
                adapter.recordRejLines();
                return false;
            }
            PoseStack ps = InterfaceRender.matrixStack;
            if (ps == null) {
                adapter.recordRejPipe();
                return false;
            }
            FloatBuffer fb = v.vertices;
            int limit = (fb == null) ? 0 : fb.limit();
            if (limit == 0 || (limit % 24) != 0) {
                adapter.recordRejBadBuf();
                return false;
            }

            MtsVerticesCache vc = (MtsVerticesCache) (Object) v;
            long gen = meshGen;
            if (vc.shanhaiscroll$isDynamicText()) {
                if (MtsTextCache.isCapturing()) {
                    if (shouldSuppressBrightFlare(data.enableBrightBlending)) {
                        return true;
                    }
                    String typeID = String.valueOf(data.texture) + data.isTranslucent + data.lightingMode + data.enableBrightBlending;
                    Object obj = renderTypes.get(typeID);
                    if (!(obj instanceof RenderType rt) || rt.m_110508_() != DefaultVertexFormat.f_85812_) {
                        MtsTextCache.abortCapture();
                        adapter.recordRejNoRt();
                        return false;
                    }
                    float[] arr = copyBuffer(fb, limit);
                    TangyuanMesh mesh = TangyuanMesh.fromTriangles(arr);
                    Matrix4f t = computePose(data.transform, ps);
                    boolean translucent = data.isTranslucent || data.enableBrightBlending;
                    RenderType submitRt = rt;
                    int submitLight = data.worldLightValue;
                    float submitAlpha = data.alpha;
                    if ((data.enableBrightBlending || (data.lightingMode != null && data.lightingMode.disableTextureShadows))
                            && TangyuanWorldContext.isShaderPackActive()) {
                        submitRt = MtsShaderCompat.wrapForShaderPack(rt, translucent, data.enableBrightBlending);
                        if (data.enableBrightBlending || (data.lightingMode != null && data.lightingMode.disableWorldLighting)) {
                            submitLight = MtsShaderCompat.FULL_BRIGHT_LIGHT;
                        }
                        if (data.enableBrightBlending) {
                            submitAlpha *= MtsShaderCompat.brightBlendingAlphaScale();
                        }
                    }
                    TangyuanQueue queue = translucent ? adapter.translucentQueue() : adapter.opaqueQueue();
                    boolean accepted = queue.submitMeshFast(
                            submitRt, mesh, proj, t,
                            data.color.red, data.color.green, data.color.blue, submitAlpha,
                            submitLight, OverlayTexture.f_118083_, passSeq
                    );
                    if (accepted) {
                        MtsTextCache.addCapturedChunk(
                                data.texture, data.color.red, data.color.green, data.color.blue, data.alpha,
                                data.isTranslucent, data.enableBrightBlending,
                                rt, data.lightingMode == RenderableData.LightingMode.IGNORE_ALL_LIGHTING,
                                gen, mesh
                        );
                        adapter.recordMeshBuild();
                        adapter.recordSubmitted(translucent, false);
                        return true;
                    }
                    MtsTextCache.abortCapture();
                    adapter.recordRejPipe();
                    return false;
                }
                adapter.recordRejText();
                return false;
            }

            if (!v.cacheVertices && vc.shanhaiscroll$getMutationCount() >= VOLATILE_MUTATION_LIMIT) {
                adapter.recordRejVolatile();
                return false;
            }

            if (shouldSuppressBrightFlare(data.enableBrightBlending)) {
                return true;
            }

            MtsRenderableDataCache dc = (MtsRenderableDataCache) (Object) data;
            RenderType rt = dc.shanhaiscroll$getCachedRenderType(
                    gen, data.texture, data.isTranslucent, data.lightingMode, data.enableBrightBlending);
            if (rt == null) {
                String typeID = String.valueOf(data.texture) + data.isTranslucent + data.lightingMode + data.enableBrightBlending;
                Object obj = renderTypes.get(typeID);
                if (!(obj instanceof RenderType rtype) || rtype.m_110508_() != DefaultVertexFormat.f_85812_) {
                    adapter.recordRejNoRt();
                    return false;
                }
                rt = rtype;
                dc.shanhaiscroll$setCachedRenderType(
                        gen, data.texture, data.isTranslucent, data.lightingMode, data.enableBrightBlending, rt);
            }

            TangyuanMesh mesh = vc.shanhaiscroll$getMesh(gen);
            if (mesh == null) {
                float[] arr = copyBuffer(fb, limit);
                mesh = TangyuanMesh.fromTriangles(arr);
                vc.shanhaiscroll$setMesh(mesh, gen);
                adapter.recordMeshBuild();
            }

            Matrix4f t = computePose(data.transform, ps);
            boolean translucent = data.isTranslucent || data.enableBrightBlending;
            RenderType submitRt = rt;
            int submitLight = data.worldLightValue;
            float submitAlpha = data.alpha;
            if ((data.enableBrightBlending || (data.lightingMode != null && data.lightingMode.disableTextureShadows))
                    && TangyuanWorldContext.isShaderPackActive()) {
                submitRt = MtsShaderCompat.wrapForShaderPack(rt, translucent, data.enableBrightBlending);
                if (data.enableBrightBlending || (data.lightingMode != null && data.lightingMode.disableWorldLighting)) {
                    submitLight = MtsShaderCompat.FULL_BRIGHT_LIGHT;
                }
                if (data.enableBrightBlending) {
                    submitAlpha *= MtsShaderCompat.brightBlendingAlphaScale();
                }
            }
            TangyuanQueue queue = translucent ? adapter.translucentQueue() : adapter.opaqueQueue();
            boolean accepted = queue.submitMeshFast(
                    submitRt, mesh, proj, t,
                    data.color.red, data.color.green, data.color.blue, submitAlpha,
                    submitLight, OverlayTexture.f_118083_, passSeq
            );
            if (accepted) {
                adapter.recordSubmitted(translucent, v.cacheVertices);
                return true;
            }
            adapter.recordRejPipe();
            return false;
        } catch (Throwable t) {
            adapter.recordError(breakerKey, t);
            return false;
        }
    }

    private static float[] copyBuffer(FloatBuffer fb, int limit) {
        float[] arr = new float[limit];
        if (fb.hasArray()) {
            System.arraycopy(fb.array(), fb.arrayOffset(), arr, 0, limit);
        } else {
            int prevPos = fb.position();
            fb.position(0);
            fb.get(arr, 0, limit);
            fb.position(prevPos);
        }
        return arr;
    }

    private static Matrix4f computePose(TransformationMatrix tr, PoseStack ps) {
        Matrix4f t = TRANSFORM_SCRATCH;
        t.m00((float) tr.m00);
        t.m01((float) tr.m10);
        t.m02((float) tr.m20);
        t.m03((float) tr.m30);
        t.m10((float) tr.m01);
        t.m11((float) tr.m11);
        t.m12((float) tr.m21);
        t.m13((float) tr.m31);
        t.m20((float) tr.m02);
        t.m21((float) tr.m12);
        t.m22((float) tr.m22);
        t.m23((float) tr.m32);
        t.m30((float) tr.m03);
        t.m31((float) tr.m13);
        t.m32((float) tr.m23);
        t.m33((float) tr.m33);
        TangyuanWorldContext.computeModelViewPose(ps.m_85850_(), MV_SCRATCH);
        MV_SCRATCH.mul(t, t);
        return t;
    }

    public static void flushFrame() {
        MtsAdapter.INSTANCE.flushFrame();
    }

    public static void onWorldFrameEnd() {
        inRenderCall = false;
        MtsTextCache.abortCapture();
        MtsAdapter.INSTANCE.flushFrame();
    }

    private static int readRenderingMode() {
        try {
            Integer mode = ConfigSystem.client.renderingSettings.renderingMode.value;
            return mode == null ? -1 : mode;
        } catch (Throwable t) {
            return -1;
        }
    }
}
