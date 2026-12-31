package shanhaiscroll;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import shanhaiscroll.geckolib.GeckoLibAdapter;
import shanhaiscroll.hud.HudAdapter;
import shanhaiscroll.mixin.ShanhaiMixinPlugin;
import shanhaiscroll.mts.MtsAdapter;
import shanhaiscroll.sbm.SbmAdapter;
import shanhaiscroll.tacz.TaczAdapter;
import shanhaiscroll.tlm.TlmAdapter;
import shanhaiscroll.ysm.YsmAdapter;
import tangyuan.api.TangyuanEngine;

@Mod("shanhaiscroll")
public final class ShanhaiScroll {
    private static final Logger LOG = LogManager.getLogger("ShanhaiScroll");

    public ShanhaiScroll() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return;
        }
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, Settings.SPEC);
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener((ModConfigEvent.Loading e) -> {
            if (e.getConfig().getSpec() == Settings.SPEC) {
                syncAll();
            }
        });
        bus.addListener((ModConfigEvent.Reloading e) -> {
            if (e.getConfig().getSpec() == Settings.SPEC) {
                syncAll();
            }
        });

        ModList mods = ModList.get();
        if (mods.isLoaded("mts") && !mods.isLoaded("mtsrender")) {
            TangyuanEngine.registerShaderPrefix("mts:");
            TangyuanEngine.registerShaderPrefix("mts_entity_");
            TangyuanEngine.registerExcludedEntityNamespace("mts");
            TangyuanEngine.registerAdapter(MtsAdapter.INSTANCE);
            FangtangBridge.markMtsActive();
        }
        if (mods.isLoaded("tacz")) {
            TangyuanEngine.registerExcludedEntityNamespace("tacz");
            TangyuanEngine.registerAdapter(TaczAdapter.INSTANCE);
            FangtangBridge.markTaczActive();
        }
        if (mods.isLoaded("geckolib")) {
            TangyuanEngine.registerExcludedEntityNamespace("geckolib");
            TangyuanEngine.registerAdapter(GeckoLibAdapter.INSTANCE);
            FangtangBridge.markGeckoActive();
        }
        if (mods.isLoaded("simplebedrockmodel") || mods.isLoaded("superbwarfare") || SbmAdapter.isAvailable()) {
            TangyuanEngine.registerAdapter(SbmAdapter.INSTANCE);
            FangtangBridge.markSbmActive(mods.isLoaded("superbwarfare"));
        }
        if (mods.isLoaded("touhou_little_maid")) {
            TangyuanEngine.registerAdapter(TlmAdapter.INSTANCE);
            FangtangBridge.markTlmActive();
        }
        if (mods.isLoaded("yes_steve_model")) {
            TangyuanEngine.registerAdapter(YsmAdapter.INSTANCE);
        }
        if (mods.isLoaded("guiclock")
                || mods.isLoaded("collective")
                || mods.isLoaded("playerrevive")
                || mods.isLoaded("recruits")
                || mods.isLoaded("create_jetpack")
                || mods.isLoaded("journeymap")
                || mods.isLoaded("maophone_trial")
                || mods.isLoaded("superbwarfare")
                || mods.isLoaded("dragonlib")
                || mods.isLoaded("ftbchunks")) {
            TangyuanEngine.registerAdapter(HudAdapter.INSTANCE);
            if (mods.isLoaded("journeymap")) {
                FangtangBridge.markJmActive();
            }
        }
        ShanhaiMixinPlugin.logSummary();
        LOG.info("ShanhaiScroll 0.18.2 initialized");
    }

    private static void syncAll() {
        MtsAdapter.INSTANCE.onConfigSync();
        TaczAdapter.INSTANCE.onConfigSync();
        GeckoLibAdapter.INSTANCE.onConfigSync();
        SbmAdapter.INSTANCE.onConfigSync();
        TlmAdapter.INSTANCE.onConfigSync();
        YsmAdapter.INSTANCE.onConfigSync();
        HudAdapter.INSTANCE.onConfigSync();
    }
}
