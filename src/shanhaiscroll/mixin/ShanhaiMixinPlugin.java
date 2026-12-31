package shanhaiscroll.mixin;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

/**
 * Gates optional mod adapter mixins at class-load time with zero target classloading:
 *   1. Mod / bytecode-resource presence check
 *   2. Pre-launch config tree (shanhaiscroll-mixins.properties)
 *   3. Zero-classload ASM signature preflight (Fail-Open)
 */
public final class ShanhaiMixinPlugin implements IMixinConfigPlugin {
    private static final Logger LOG = LogManager.getLogger("ShanhaiScroll");
    private static final ClassNode MISSING_NODE = new ClassNode();

    private static volatile int applied;
    private static volatile int skippedMod;
    private static volatile int skippedConfig;
    private static volatile int skippedPreflight;
    private static volatile boolean preflightEnabled = true;
    private static volatile Map<String, ClassNode> nodeCache = new HashMap<>(128);

    private MixinGuardConfig guardConfig = MixinGuardConfig.defaults();

    private boolean mtsActive;
    private boolean mtsEntityActive;
    private boolean taczActive;
    private boolean geckolibActive;
    private boolean sbmActive;
    private boolean sbwVehicleActive;
    private boolean maeActive;
    private boolean tlmActive;
    private boolean tlmGlWrapperActive;
    private boolean ysmActive;
    private boolean guiClockActive;
    private boolean collectiveActive;
    private boolean playerReviveActive;
    private boolean recruitsActive;
    private boolean createJetpackActive;
    private boolean flightlibActive;
    private boolean journeyMapActive;
    private boolean maoPhoneActive;
    private boolean sbwFillActive;
    private boolean dragonLibActive;
    private boolean ftbChunksActive;

    private static boolean hasMod(String id) {
        try {
            var list = FMLLoader.getLoadingModList();
            if (list == null) return false;
            ModFileInfo info = list.getModFileById(id);
            return info != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean hasMixinResource(String path) {
        try (var is = MixinService.getService().getResourceAsStream(path)) {
            return is != null;
        } catch (Throwable t) {
            return false;
        }
    }

    private static MixinGuardConfig loadGuardConfig() {
        try {
            Path configDir = FMLPaths.CONFIGDIR.get();
            if (configDir != null) {
                return MixinGuardConfig.load(configDir.resolve("shanhaiscroll-mixins.properties"));
            }
        } catch (Throwable ignored) {
        }
        return MixinGuardConfig.defaults();
    }

    private ClassNode loadNodeNoInit(String className) throws IOException {
        if (className == null || className.isEmpty()) {
            return null;
        }
        String key = className.replace('.', '/');
        Map<String, ClassNode> cache = nodeCache;
        if (cache != null) {
            ClassNode cached = cache.get(key);
            if (cached != null) {
                return cached == MISSING_NODE ? null : cached;
            }
        }
        ClassNode loaded = null;
        String resourcePath = key + ".class";
        try (var is = MixinService.getService().getResourceAsStream(resourcePath)) {
            if (is != null) {
                ClassNode cn = new ClassNode();
                new ClassReader(is).accept(cn, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                loaded = cn;
            }
        } catch (Throwable ignored) {
            loaded = null;
        }
        if (loaded == null) {
            try {
                loaded = MixinService.getService().getBytecodeProvider().getClassNode(key.replace('/', '.'), true);
            } catch (ClassNotFoundException | IOException e) {
                loaded = null;
            } catch (Throwable t) {
                loaded = null;
            }
        }
        if (cache != null) {
            cache.put(key, loaded != null ? loaded : MISSING_NODE);
        }
        return loaded;
    }

    public static void logSummary() {
        int a = applied;
        int sm = skippedMod;
        int sc = skippedConfig;
        int sp = skippedPreflight;
        boolean pf = preflightEnabled;
        Map<String, ClassNode> cache = nodeCache;
        if (cache != null) {
            cache.clear();
            nodeCache = null;
        }
        LOG.info(
                "[ShanhaiScroll] Mixin preflight summary: applied={}, skippedMod={}, skippedConfig={}, skippedPreflight={}, preflight={}",
                a, sm, sc, sp, pf ? "on" : "off"
        );
    }

    @Override
    public void onLoad(String mixinPackage) {
        applied = 0;
        skippedMod = 0;
        skippedConfig = 0;
        skippedPreflight = 0;
        nodeCache = new HashMap<>(128);

        this.guardConfig = loadGuardConfig();
        preflightEnabled = this.guardConfig.isPreflightEnabled();

        this.mtsActive = hasMod("mts") && !hasMod("mtsrender");
        this.mtsEntityActive = hasMixinResource("minecrafttransportsimulator/entities/components/AEntityC_Renderable.class");
        this.taczActive = hasMod("tacz");
        this.geckolibActive = hasMod("geckolib");
        this.sbmActive = hasMod("simplebedrockmodel")
                || hasMixinResource("com/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakedGeometryChunkRenderer.class");
        this.sbwVehicleActive = hasMixinResource("com/atsuishio/superbwarfare/client/renderer/entity/GeoVehicleRenderer.class")
                && hasMixinResource("com/atsuishio/superbwarfare/client/animation/entity/VehicleAnimationContext.class");
        this.maeActive = hasMixinResource("com/maydaymemory/mae/blend/SimpleEulerAdditiveBlender.class");
        this.tlmActive = hasMod("touhou_little_maid");
        this.tlmGlWrapperActive = hasMixinResource("com/github/tartaricacid/touhoulittlemaid/client/animation/script/GlWrapper.class");
        this.ysmActive = hasMod("yes_steve_model");
        this.guiClockActive = hasMod("guiclock");
        this.collectiveActive = hasMod("collective");
        this.playerReviveActive = hasMod("playerrevive");
        this.recruitsActive = hasMod("recruits");
        this.createJetpackActive = hasMod("create_jetpack");
        this.flightlibActive = hasMixinResource("com/possible_triangle/flightlib/api/IFlightApi.class");
        this.journeyMapActive = hasMod("journeymap");
        this.maoPhoneActive = hasMod("maophone_trial");
        this.sbwFillActive = hasMixinResource("com/atsuishio/superbwarfare/client/RenderHelper.class");
        this.dragonLibActive = hasMixinResource("de/mrjulsen/mcdragonlib/client/gui/widgets/base/DLWindowManager.class");
        this.ftbChunksActive = hasMixinResource("dev/ftb/mods/ftbchunks/client/FTBChunksClient.class");
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    private static String simpleMixinName(String mixinClassName) {
        int dot = mixinClassName.lastIndexOf('.');
        return dot >= 0 ? mixinClassName.substring(dot + 1) : mixinClassName;
    }

    public static String groupFor(String simpleName) {
        return switch (simpleName) {
            case "MtsEntityRenderableMixin",
                 "InterfaceRenderMixin",
                 "AEntityDDefinableMixin",
                 "DurationDelayClockMixin",
                 "AJSONMultiModelProviderMixin",
                 "MtsRenderableVerticesMixin",
                 "MtsRenderableDataMixin",
                 "MtsComputedVariableMixin",
                 "MtsRenderInstrumentMixin",
                 "MtsFontDataMixin",
                 "MtsRenderableModelObjectMixin" -> "mts";

            case "TaczCubeJsonMixin",
                 "BedrockModelMixin",
                 "BedrockPartMixin",
                 "BedrockCubeBoxAccessor",
                 "BedrockCubePerFaceAccessor",
                 "BedrockGunModelMixin",
                 "BedrockAttachmentModelMixin" -> "tacz";

            case "GeoRendererMixin",
                 "GeoBoneMixin",
                 "GeoItemRendererAccessor" -> "geckolib";

            case "SbmEulerBlenderMixin",
                 "SbmVehicleAnimContextMixin",
                 "SbmGeoVehicleRendererMixin",
                 "SbmBakedGeometryChunkMixin",
                 "SbmBakedGeometryChunkRendererMixin",
                 "SbmBakedBedrockModelMixin",
                 "SbmBakedModelInstanceMixin" -> "sbm";

            case "TlmGlWrapperTrackerMixin",
                 "TlmGeoMeshMixin",
                 "TlmGeoModelMixin",
                 "TlmAnimatedGeoModelAccessor",
                 "TlmSodiumCompatMixin",
                 "TlmIGeoRendererMixin",
                 "TlmBedrockPartMixin",
                 "TlmBedrockCubeBoxAccessor",
                 "TlmBedrockCubePerFaceAccessor",
                 "TlmAbstractBedrockModelMixin",
                 "TlmBedrockModelAnimTimingMixin",
                 "TlmGeoAnimTimingMixin",
                 "TlmAnimatableEntityMixin",
                 "TlmAnimationControllerMixin",
                 "TlmChatBubbleTimingMixin",
                 "TlmChatBubbleRendererMixin",
                 "TlmEntityGraphicsMixin",
                 "TlmEntityMaidTimingMixin",
                 "TlmSpecialMaidEventMixin",
                 "TlmGeckoLayerHeldMixin",
                 "TlmGeckoLayerHeadMixin",
                 "TlmGeckoLayerBackItemMixin",
                 "TlmGeckoLayerBackpackMixin" -> "tlm";

            case "YsmIGeoRendererMixin",
                 "YsmNativeModelRendererMixin",
                 "YsmGpuRenderPathMixin",
                 "YsmAnimatableEntityMixin",
                 "YsmLivingAnimatableMixin",
                 "YsmRenderTimingMixin",
                 "YsmEntityRenderCacheTimingMixin",
                 "YsmRateLimiterAccessor",
                 "YsmAnimatableAccessor",
                 "YsmPlayerCapProviderMixin",
                 "YsmMaidCapProviderMixin",
                 "YsmMaidEntityRendererMixin" -> "ysm";

            case "HudGuiClockEventMixin",
                 "HudGuiClockRenderMixin",
                 "HudCollectiveTimeMixin",
                 "HudPlayerReviveMixin",
                 "HudRecruitsClaimMixin",
                 "HudCreateJetpackMixin",
                 "HudJourneyMapGlErrorMixin",
                 "HudJourneyMapMiniMapMixin",
                 "HudJourneyMapDrawUtilMixin",
                 "HudJourneyMapRenderWrapperMixin",
                 "HudMaoPhoneMsgMixin",
                 "HudMaoPhoneGuardMixin",
                 "HudSuperbWarfareFillMixin",
                 "HudDragonLibWindowMixin",
                 "HudFtbChunksMixin" -> "hud";

            default -> "unknown";
        };
    }

    private boolean modGate(String simpleName) {
        return switch (simpleName) {
            case "MtsEntityRenderableMixin" -> mtsActive && mtsEntityActive;
            case "InterfaceRenderMixin",
                 "AEntityDDefinableMixin",
                 "DurationDelayClockMixin",
                 "AJSONMultiModelProviderMixin",
                 "MtsRenderableVerticesMixin",
                 "MtsRenderableDataMixin",
                 "MtsComputedVariableMixin",
                 "MtsRenderInstrumentMixin",
                 "MtsFontDataMixin",
                 "MtsRenderableModelObjectMixin" -> mtsActive;

            case "TaczCubeJsonMixin",
                 "BedrockModelMixin",
                 "BedrockPartMixin",
                 "BedrockCubeBoxAccessor",
                 "BedrockCubePerFaceAccessor",
                 "BedrockGunModelMixin",
                 "BedrockAttachmentModelMixin" -> taczActive;

            case "GeoRendererMixin",
                 "GeoBoneMixin",
                 "GeoItemRendererAccessor" -> geckolibActive;

            case "SbmEulerBlenderMixin" -> sbmActive && maeActive;
            case "SbmVehicleAnimContextMixin",
                 "SbmGeoVehicleRendererMixin" -> sbmActive && sbwVehicleActive;
            case "SbmBakedGeometryChunkMixin",
                 "SbmBakedGeometryChunkRendererMixin",
                 "SbmBakedBedrockModelMixin",
                 "SbmBakedModelInstanceMixin" -> sbmActive;

            case "TlmGlWrapperTrackerMixin" -> tlmActive && tlmGlWrapperActive;
            case "TlmGeoMeshMixin",
                 "TlmGeoModelMixin",
                 "TlmAnimatedGeoModelAccessor",
                 "TlmSodiumCompatMixin",
                 "TlmIGeoRendererMixin",
                 "TlmBedrockPartMixin",
                 "TlmBedrockCubeBoxAccessor",
                 "TlmBedrockCubePerFaceAccessor",
                 "TlmAbstractBedrockModelMixin",
                 "TlmBedrockModelAnimTimingMixin",
                 "TlmGeoAnimTimingMixin",
                 "TlmAnimatableEntityMixin",
                 "TlmAnimationControllerMixin",
                 "TlmChatBubbleTimingMixin",
                 "TlmChatBubbleRendererMixin",
                 "TlmEntityGraphicsMixin",
                 "TlmEntityMaidTimingMixin",
                 "TlmSpecialMaidEventMixin",
                 "TlmGeckoLayerHeldMixin",
                 "TlmGeckoLayerHeadMixin",
                 "TlmGeckoLayerBackItemMixin",
                 "TlmGeckoLayerBackpackMixin" -> tlmActive;

            case "YsmIGeoRendererMixin",
                 "YsmNativeModelRendererMixin",
                 "YsmGpuRenderPathMixin",
                 "YsmAnimatableEntityMixin",
                 "YsmLivingAnimatableMixin",
                 "YsmRenderTimingMixin",
                 "YsmEntityRenderCacheTimingMixin",
                 "YsmRateLimiterAccessor",
                 "YsmAnimatableAccessor",
                 "YsmPlayerCapProviderMixin" -> ysmActive;
            case "YsmMaidCapProviderMixin",
                 "YsmMaidEntityRendererMixin" -> ysmActive && tlmActive;

            case "HudGuiClockEventMixin",
                 "HudGuiClockRenderMixin" -> guiClockActive;
            case "HudCollectiveTimeMixin" -> collectiveActive;
            case "HudPlayerReviveMixin" -> playerReviveActive;
            case "HudRecruitsClaimMixin" -> recruitsActive;
            case "HudCreateJetpackMixin" -> createJetpackActive && flightlibActive;
            case "HudJourneyMapGlErrorMixin",
                 "HudJourneyMapMiniMapMixin",
                 "HudJourneyMapDrawUtilMixin",
                 "HudJourneyMapRenderWrapperMixin" -> journeyMapActive;
            case "HudMaoPhoneMsgMixin",
                 "HudMaoPhoneGuardMixin" -> maoPhoneActive;
            case "HudSuperbWarfareFillMixin" -> sbwFillActive;
            case "HudDragonLibWindowMixin" -> dragonLibActive;
            case "HudFtbChunksMixin" -> ftbChunksActive;

            default -> true;
        };
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String simpleName = simpleMixinName(mixinClassName);
        if (!modGate(simpleName)) {
            skippedMod++;
            return false;
        }
        String group = groupFor(simpleName);
        if (!guardConfig.isEnabled(group, simpleName)) {
            skippedConfig++;
            LOG.info("[ShanhaiScroll/Mixin] Disabled by config: {} (group={})", simpleName, group);
            return false;
        }
        if (guardConfig.isPreflightEnabled()) {
            String reason = MixinPreflight.check(targetClassName, mixinClassName, this::loadNodeNoInit);
            if (reason != null) {
                skippedPreflight++;
                LOG.warn("[ShanhaiScroll/Preflight] SKIP {} -> {}", simpleName, reason);
                return false;
            }
        }
        applied++;
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
