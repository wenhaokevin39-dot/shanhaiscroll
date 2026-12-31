package shanhaiscroll;

import net.minecraftforge.common.ForgeConfigSpec;

public final class Settings {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue MTS_ENABLED;
    public static final ForgeConfigSpec.DoubleValue MTS_SHADER_BRIGHT_ALPHA;
    public static final ForgeConfigSpec.BooleanValue TACZ_ENABLED;
    public static final ForgeConfigSpec.BooleanValue GECKOLIB_ENABLED;
    public static final ForgeConfigSpec.BooleanValue SBM_ENABLED;
    public static final ForgeConfigSpec.BooleanValue SBM_ANIM_OPT_ENABLED;
    public static final ForgeConfigSpec.BooleanValue TLM_ENABLED;
    public static final ForgeConfigSpec.BooleanValue TLM_ANIM_OPT_ENABLED;
    public static final ForgeConfigSpec.BooleanValue YSM_ENABLED;
    public static final ForgeConfigSpec.BooleanValue YSM_ANIM_OPT_ENABLED;
    public static final ForgeConfigSpec.BooleanValue HUD_ENABLED;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();
        b.push("mts");
        MTS_ENABLED = b
                .comment("Enable MTS (Immersive Vehicles) GPU-resident rendering adapter via Tangyuan public API.")
                .define("enabled", true);
        MTS_SHADER_BRIGHT_ALPHA = b
                .comment("Alpha scale for MTS additive bright-blending headlight cones and flares under Oculus/Iris shaderpacks (0.05..1.0).")
                .defineInRange("shaderBrightBlendingAlphaScale", 0.22, 0.05, 1.0);
        b.pop();
        b.push("tacz");
        TACZ_ENABLED = b
                .comment("Enable TACZ BedrockModel/BedrockPart GPU-resident rendering adapter via Tangyuan public API.")
                .define("enabled", true);
        b.pop();
        b.push("geckolib");
        GECKOLIB_ENABLED = b
                .comment("Enable GeckoLib GeoRenderer/GeoBone GPU-resident rendering adapter via Tangyuan public API.")
                .define("enabled", true);
        b.pop();
        b.push("sbm");
        SBM_ENABLED = b
                .comment("Enable SimpleBedrockModel v2 (SuperbWarfare) GPU-resident rendering adapter via Tangyuan public API.")
                .define("enabled", true);
        SBM_ANIM_OPT_ENABLED = b
                .comment("Enable SBM pose palette caching and DummyPose additive blend fast-path.")
                .define("animOptEnabled", true);
        b.pop();
        b.push("tlm");
        TLM_ENABLED = b
                .comment("Enable TouhouLittleMaid (GeoMesh/BedrockPart) GPU-resident rendering adapter via Tangyuan public API.")
                .define("enabled", true);
        TLM_ANIM_OPT_ENABLED = b
                .comment("Enable TLM GeckoLib3 RateLimiter unit fix, adaptive distance cadence, and missing-animation negative cache.")
                .define("animOptEnabled", true);
        b.pop();
        b.push("ysm");
        YSM_ENABLED = b
                .comment("Enable OpenYSM (yes_steve_model) GPU fast-path optimization and telemetry adapter.")
                .define("enabled", true);
        YSM_ANIM_OPT_ENABLED = b
                .comment("Enable OpenYSM distance-adaptive animation refresh rate for non-local-player entities.")
                .define("animOptEnabled", true);
        b.pop();
        b.push("hud");
        HUD_ENABLED = b
                .comment("Enable HUD mod hotspot optimizations (GuiClock, Collective, PlayerRevive, Recruits, CreateJetpack).")
                .define("enabled", true);
        b.pop();
        SPEC = b.build();
    }

    private Settings() {
    }

    public static boolean mtsEnabled() {
        try {
            return MTS_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static float mtsShaderBrightAlpha() {
        try {
            return (float) MTS_SHADER_BRIGHT_ALPHA.get().doubleValue();
        } catch (Throwable t) {
            return 0.22F;
        }
    }

    public static boolean taczEnabled() {
        try {
            return TACZ_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean geckolibEnabled() {
        try {
            return GECKOLIB_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean sbmEnabled() {
        try {
            return SBM_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean sbmAnimOptEnabled() {
        try {
            return SBM_ANIM_OPT_ENABLED.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean tlmEnabled() {
        try {
            return TLM_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean tlmAnimOptEnabled() {
        try {
            return TLM_ANIM_OPT_ENABLED.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean ysmEnabled() {
        try {
            return YSM_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean ysmAnimOptEnabled() {
        try {
            return YSM_ANIM_OPT_ENABLED.get();
        } catch (Throwable t) {
            return true;
        }
    }

    public static boolean hudEnabled() {
        try {
            return HUD_ENABLED.get();
        } catch (Throwable t) {
            return false;
        }
    }
}
