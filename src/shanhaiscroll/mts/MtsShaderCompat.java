package shanhaiscroll.mts;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * Oculus / Iris compatibility bridge for MTS custom shaders
 * ({@code mts:mts_entity_lights} and {@code mts:mts_entity_cutout_noshadows}).
 *
 * <p>Oculus's {@code MixinShaderInstance.iris$lockDepthColorState} disables both color and depth
 * writes for any non-{@code ExtendedShader} / non-{@code FallbackShader} custom mod shader while
 * a shaderpack is active, making lit MTS instruments, dashboards, and lights disappear completely.
 *
 * <p>When a shaderpack is active, this helper clones the MTS {@code CompositeRenderType} with
 * every state shard preserved verbatim (texture including online textures, transparency/additive
 * blending, cull, overlay, lightmap, output target, write mask) while substituting the shader
 * shard for the matching vanilla entity shader that Oculus overrides with an {@code ExtendedShader}.
 * Without a shaderpack, MTS's original custom shaders are left completely untouched.
 */
public final class MtsShaderCompat extends RenderType {
    public static final int FULL_BRIGHT_LIGHT = 0x00F000F0;

    /**
     * Default alpha attenuation for additive {@code (SRC_ALPHA, ONE)} bright-blending flares/beams
     * rendered via {@code RENDERTYPE_EYES_SHADER} ({@code gbuffers_spidereyes}) under shaderpacks.
     * Using {@code gbuffers_spidereyes} gives consistent emissive glow across both BSL and
     * Complementary (bypassing Complementary's {@code gbuffers_entities} night lighting crush),
     * while the configurable alpha scale keeps stacked headlight cones from whiting out the road.
     * Does NOT affect lit dashboards or headlight/taillight lenses ({@code enableBrightBlending == false}).
     */
    public static float brightBlendingAlphaScale() {
        return shanhaiscroll.Settings.mtsShaderBrightAlpha();
    }

    /**
     * Replaces MTS's {@code BRIGHTNESS_TRANSPARENCY} ({@code glBlendFunc(DST_COLOR, SRC_ALPHA)})
     * under Oculus shaderpacks. Because shaderpack {@code gbuffers_entities_translucent} has
     * {@code alphaTest = OFF}, transparent flare/beam corners ({@code alpha == 0}) are not
     * discarded and evaluate {@code Dst * 0 + Dst * 0 = BLACK} under {@code (DST_COLOR, SRC_ALPHA)}.
     * Standard additive {@code (SRC_ALPHA, ONE)} guarantees {@code alpha == 0} adds 0 (invisible)
     * while lit pixels glow cleanly without ever darkening the scene.
     */
    private static final RenderStateShard.TransparencyStateShard SAFE_BRIGHT_TRANSPARENCY =
            new RenderStateShard.TransparencyStateShard(
                    "mts_iris_bright_transparency",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.depthMask(false);
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.depthMask(true);
                        RenderSystem.defaultBlendFunc();
                    }
            );

    private static final IdentityHashMap<RenderType, RenderType> COMPAT_CACHE = new IdentityHashMap<>(64);

    private static final Class<?> COMPOSITE_RT_CLS;
    private static final Field F_STATE;
    private static final Field F_TEXTURE;
    private static final Field F_TRANSPARENCY;
    private static final Field F_DEPTH_TEST;
    private static final Field F_CULL;
    private static final Field F_LIGHTMAP;
    private static final Field F_OVERLAY;
    private static final Field F_LAYERING;
    private static final Field F_OUTPUT;
    private static final Field F_TEXTURING;
    private static final Field F_WRITE_MASK;
    private static final Field F_LINE;
    private static final Method M_CREATE;
    private static final boolean REFLECTION_READY;

    private static final Field F_SHADER_SUPPLIER;
    private static final Class<?> EXTENDED_SHADER_CLS;
    private static final Field F_EXT_BLEND_OVERRIDE;
    private static final Field F_EXT_HAS_OVERRIDES;

    private static Object blendOverrideOff;
    private static boolean blendOverrideOffResolved;
    private static Supplier<ShaderInstance> cachedEyesSupplier;
    private static boolean eyesSupplierResolved;
    private static ShaderInstance cachedEyesShader;
    private static boolean cachedEyesBlendDisabled;

    static {
        Class<?> compCls = null;
        Field fState = null, fTex = null, fTrans = null, fDepth = null, fCull = null;
        Field fLight = null, fOverlay = null, fLayer = null, fOut = null, fTexturing = null;
        Field fMask = null, fLine = null;
        Method mCreate = null;
        boolean ok = false;
        try {
            compCls = Class.forName("net.minecraft.client.renderer.RenderType$CompositeRenderType");
            fState = compCls.getDeclaredField("f_110511_");
            fState.setAccessible(true);

            mCreate = RenderType.class.getDeclaredMethod(
                    "m_173215_",
                    String.class, VertexFormat.class, VertexFormat.Mode.class,
                    int.class, boolean.class, boolean.class, RenderType.CompositeState.class
            );
            mCreate.setAccessible(true);

            Class<?> stateCls = RenderType.CompositeState.class;
            fTex = stateCls.getDeclaredField("f_110576_");
            fTex.setAccessible(true);
            fTrans = stateCls.getDeclaredField("f_110577_");
            fTrans.setAccessible(true);
            fDepth = stateCls.getDeclaredField("f_110581_");
            fDepth.setAccessible(true);
            fCull = stateCls.getDeclaredField("f_110582_");
            fCull.setAccessible(true);
            fLight = stateCls.getDeclaredField("f_110583_");
            fLight.setAccessible(true);
            fOverlay = stateCls.getDeclaredField("f_110584_");
            fOverlay.setAccessible(true);
            fLayer = stateCls.getDeclaredField("f_110586_");
            fLayer.setAccessible(true);
            fOut = stateCls.getDeclaredField("f_110587_");
            fOut.setAccessible(true);
            fTexturing = stateCls.getDeclaredField("f_110588_");
            fTexturing.setAccessible(true);
            fMask = stateCls.getDeclaredField("f_110589_");
            fMask.setAccessible(true);
            fLine = stateCls.getDeclaredField("f_110590_");
            fLine.setAccessible(true);
            ok = true;
        } catch (Throwable ignored) {
            ok = false;
        }
        COMPOSITE_RT_CLS = compCls;
        F_STATE = fState;
        F_TEXTURE = fTex;
        F_TRANSPARENCY = fTrans;
        F_DEPTH_TEST = fDepth;
        F_CULL = fCull;
        F_LIGHTMAP = fLight;
        F_OVERLAY = fOverlay;
        F_LAYERING = fLayer;
        F_OUTPUT = fOut;
        F_TEXTURING = fTexturing;
        F_WRITE_MASK = fMask;
        F_LINE = fLine;
        M_CREATE = mCreate;
        REFLECTION_READY = ok;

        Field fShaderSupplier = null;
        try {
            Class<?> shaderShardCls = RenderStateShard.ShaderStateShard.class;
            try {
                fShaderSupplier = shaderShardCls.getDeclaredField("f_173136_");
            } catch (NoSuchFieldException e) {
                fShaderSupplier = shaderShardCls.getDeclaredField("shader");
            }
            fShaderSupplier.setAccessible(true);
        } catch (Throwable ignored) {
            fShaderSupplier = null;
        }
        F_SHADER_SUPPLIER = fShaderSupplier;

        Class<?> extCls = null;
        Field fExtBlend = null;
        Field fExtHasBuf = null;
        try {
            ClassLoader cl = MtsShaderCompat.class.getClassLoader();
            extCls = Class.forName("net.irisshaders.iris.pipeline.programs.ExtendedShader", false, cl);
            fExtBlend = extCls.getDeclaredField("blendModeOverride");
            fExtBlend.setAccessible(true);
            fExtHasBuf = extCls.getDeclaredField("hasOverrides");
            fExtHasBuf.setAccessible(true);
        } catch (Throwable ignored) {
            extCls = null;
            fExtBlend = null;
            fExtHasBuf = null;
        }
        EXTENDED_SHADER_CLS = extCls;
        F_EXT_BLEND_OVERRIDE = fExtBlend;
        F_EXT_HAS_OVERRIDES = fExtHasBuf;
    }

    private MtsShaderCompat() {
        super("", DefaultVertexFormat.f_85812_, VertexFormat.Mode.TRIANGLES, 256, false, false, () -> {}, () -> {});
        throw new AssertionError("Do not instantiate MtsShaderCompat");
    }

    public static void clear() {
        COMPAT_CACHE.clear();
        cachedEyesShader = null;
        cachedEyesBlendDisabled = false;
    }

    static boolean isBlendLockedOff(Object blendModeOverride, Object blendOverrideOff, boolean hasBufferOverrides) {
        return MtsRenderPipeline.isBlendLockedOff(blendModeOverride, blendOverrideOff, hasBufferOverrides);
    }

    /**
     * Returns true iff the active shaderpack's {@code gbuffers_spidereyes} ExtendedShader
     * locks blending OFF ({@code BlendModeOverride.OFF}) with no per-buffer blend overrides
     * (e.g. Photon v1.4 {@code blend.gbuffers_spidereyes = off}), where additive light flare
     * cones cannot blend and would render as opaque solid blobs.
     */
    @SuppressWarnings("unchecked")
    public static boolean isBrightBlendingDisabledByShaderPack() {
        if (!eyesSupplierResolved) {
            eyesSupplierResolved = true;
            if (F_SHADER_SUPPLIER != null) {
                try {
                    Object opt = F_SHADER_SUPPLIER.get(RenderStateShard.f_173073_);
                    if (opt instanceof Optional<?> optional && optional.isPresent()) {
                        cachedEyesSupplier = (Supplier<ShaderInstance>) optional.get();
                    }
                } catch (Throwable ignored) {
                    cachedEyesSupplier = null;
                }
            }
        }
        Supplier<ShaderInstance> supplier = cachedEyesSupplier;
        if (supplier == null) {
            return false;
        }
        ShaderInstance eyesShader = supplier.get();
        if (eyesShader == cachedEyesShader) {
            return cachedEyesBlendDisabled;
        }
        boolean disabled = false;
        if (eyesShader != null
                && EXTENDED_SHADER_CLS != null
                && EXTENDED_SHADER_CLS.isInstance(eyesShader)
                && F_EXT_BLEND_OVERRIDE != null
                && F_EXT_HAS_OVERRIDES != null) {
            try {
                if (!blendOverrideOffResolved) {
                    blendOverrideOffResolved = true;
                    Class<?> bmoCls = Class.forName(
                            "net.irisshaders.iris.gl.blending.BlendModeOverride",
                            false,
                            MtsShaderCompat.class.getClassLoader()
                    );
                    Field fOff = bmoCls.getDeclaredField("OFF");
                    fOff.setAccessible(true);
                    blendOverrideOff = fOff.get(null);
                }
                Object bmo = F_EXT_BLEND_OVERRIDE.get(eyesShader);
                boolean hasBuf = F_EXT_HAS_OVERRIDES.getBoolean(eyesShader);
                disabled = isBlendLockedOff(bmo, blendOverrideOff, hasBuf);
            } catch (Throwable ignored) {
                disabled = false;
            }
        }
        cachedEyesShader = eyesShader;
        cachedEyesBlendDisabled = disabled;
        return disabled;
    }

    public static boolean isReflectionReady() {
        return REFLECTION_READY;
    }

    /**
     * Returns a cached Oculus-compatible replacement for an MTS custom-shader or bright-blending
     * {@code RenderType}. Falls back to {@code origRt} if not a standard {@code CompositeRenderType}.
     */
    public static RenderType wrapForShaderPack(RenderType origRt, boolean translucent, boolean brightBlending) {
        if (origRt == null || !REFLECTION_READY) {
            return origRt;
        }
        RenderType cached = COMPAT_CACHE.get(origRt);
        if (cached != null) {
            return cached;
        }
        RenderType built = buildReplacement(origRt, translucent, brightBlending);
        if (COMPAT_CACHE.size() >= 2048) {
            COMPAT_CACHE.clear();
        }
        COMPAT_CACHE.put(origRt, built);
        return built;
    }

    private static RenderType buildReplacement(RenderType origRt, boolean translucent, boolean brightBlending) {
        if (!COMPOSITE_RT_CLS.isInstance(origRt)) {
            return origRt;
        }
        try {
            Object state = F_STATE.get(origRt);
            if (state == null) {
                return origRt;
            }
            RenderType.CompositeState.CompositeStateBuilder b = RenderType.CompositeState.m_110628_();
            b.m_173292_(brightBlending
                    ? RenderStateShard.f_173073_
                    : (translucent ? RenderStateShard.f_173112_ : RenderStateShard.f_173113_));

            var tex = (RenderStateShard.EmptyTextureStateShard) F_TEXTURE.get(state);
            if (tex != null) b.m_173290_(tex);

            if (brightBlending) {
                b.m_110685_(SAFE_BRIGHT_TRANSPARENCY);
            } else {
                var trans = (RenderStateShard.TransparencyStateShard) F_TRANSPARENCY.get(state);
                if (trans != null) b.m_110685_(trans);
            }

            var depth = (RenderStateShard.DepthTestStateShard) F_DEPTH_TEST.get(state);
            if (depth != null) b.m_110663_(depth);

            var cull = (RenderStateShard.CullStateShard) F_CULL.get(state);
            if (cull != null) b.m_110661_(cull);

            var lightmap = (RenderStateShard.LightmapStateShard) F_LIGHTMAP.get(state);
            if (lightmap != null) b.m_110671_(lightmap);

            var overlay = (RenderStateShard.OverlayStateShard) F_OVERLAY.get(state);
            if (overlay != null) b.m_110677_(overlay);

            var layering = (RenderStateShard.LayeringStateShard) F_LAYERING.get(state);
            if (layering != null) b.m_110669_(layering);

            var output = (RenderStateShard.OutputStateShard) F_OUTPUT.get(state);
            if (output != null) b.m_110675_(output);

            var texturing = (RenderStateShard.TexturingStateShard) F_TEXTURING.get(state);
            if (texturing != null) b.m_110683_(texturing);

            var writeMask = (RenderStateShard.WriteMaskStateShard) F_WRITE_MASK.get(state);
            if (writeMask != null) b.m_110687_(writeMask);

            var line = (RenderStateShard.LineStateShard) F_LINE.get(state);
            if (line != null) b.m_110673_(line);

            RenderType.CompositeState newState = b.m_110691_(false);
            return (RenderType) M_CREATE.invoke(
                    null,
                    brightBlending ? "mts_iris_bright" : (translucent ? "mts_iris_translucent" : "mts_iris_cutout"),
                    DefaultVertexFormat.f_85812_,
                    VertexFormat.Mode.TRIANGLES,
                    256,
                    true,
                    translucent,
                    newState
            );
        } catch (Throwable ignored) {
            return origRt;
        }
    }
}
