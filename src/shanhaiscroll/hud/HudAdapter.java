package shanhaiscroll.hud;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Items;
import shanhaiscroll.FangtangBridge;
import shanhaiscroll.Settings;
import tangyuan.api.AdapterStats;
import tangyuan.api.TangyuanAdapter;
import tangyuan.api.TangyuanEngine;

/**
 * External Tangyuan adapter for HUD mod hotspot optimizations:
 * GuiClock, Collective, PlayerRevive, Recruits, and CreateJetpack.
 * Communicates exclusively through tangyuan.api.* and holds zero eager
 * class references to optional target mods.
 */
public final class HudAdapter implements TangyuanAdapter {
    public static final String ID = "hud";
    public static final String DISPLAY_NAME = "HUD Mod Fixes (GuiClock/Revive/Recruits/Jetpack)";
    public static final HudAdapter INSTANCE = new HudAdapter();

    private static final DateTimeFormatter[] TIME_FORMATTERS = new DateTimeFormatter[] {
            DateTimeFormatter.ofPattern("HH:mm"),      // 24h, no sec (idx 0)
            DateTimeFormatter.ofPattern("hh:mm a"),    // 12h, no sec (idx 1)
            DateTimeFormatter.ofPattern("HH:mm:ss"),   // 24h, sec    (idx 2)
            DateTimeFormatter.ofPattern("hh:mm:ss a")  // 12h, sec    (idx 3)
    };

    private volatile boolean enabled = true;
    private volatile boolean overrideActive;
    private volatile boolean latched;

    // GuiClock inventory scan cache (render-thread only)
    private LocalPlayer cachedClockPlayer;
    private int cachedClockTick = Integer.MIN_VALUE;
    private boolean cachedHasClock;

    // Collective getPCLocalTime 200ms bucket cache
    private final long[] lastTimeBucket = new long[] { -1L, -1L, -1L, -1L };
    private final String[] lastTimeVal = new String[4];

    // Window telemetry counters
    private volatile long winGuiClockEventSkips;
    private volatile long winGuiClockEarlySkips;
    private volatile long winCollectiveTimeHits;
    private volatile long winPlayerReviveSkips;
    private volatile long winRecruitsSkips;
    private volatile long winJetpackCacheHits;
    private volatile long winJetpackCacheMisses;
    private volatile long winJmGlErrorSkips;
    private volatile long winJmFboHits;
    private volatile long winJmFboMisses;
    private volatile long winJmFboFallbacks;
    private volatile long winMaoPhoneMsgSkips;
    private volatile long winMaoPhoneCameraSkips;
    private volatile long winSbwFillBatched;
    private volatile long winDragonLibSkips;
    private volatile long winFtbChunksSkips;

    private HudAdapter() {
    }

    /**
     * HUD runs even outside TangyuanWorldContext.isWorldActive(), so gate only on
     * adapter enable state, safety latch, and Tangyuan engine enable flag.
     */
    public boolean isActive() {
        return enabled && !latched && TangyuanEngine.isEngineEnabled();
    }

    public boolean playerHasClock(LocalPlayer player) {
        if (player == null) {
            return false;
        }
        int tick = player.f_19797_;
        if (player == cachedClockPlayer && tick == cachedClockTick) {
            return cachedHasClock;
        }
        boolean found = player.m_21206_().m_41720_() == Items.f_42524_;
        if (!found) {
            Inventory inv = player.m_150109_();
            for (int i = 0; i < 36; i++) {
                if (inv.m_8020_(i).m_41720_() == Items.f_42524_) {
                    found = true;
                    break;
                }
            }
        }
        cachedClockPlayer = player;
        cachedClockTick = tick;
        cachedHasClock = found;
        return found;
    }

    public String getCachedPCLocalTime(boolean is24Hour, boolean showSeconds) {
        int idx = (showSeconds ? 2 : 0) | (is24Hour ? 0 : 1);
        long bucket = System.currentTimeMillis() / 200L;
        String cached = lastTimeVal[idx];
        if (cached != null && lastTimeBucket[idx] == bucket) {
            winCollectiveTimeHits++;
            return cached;
        }
        String formatted = LocalDateTime.now().format(TIME_FORMATTERS[idx]);
        if (!is24Hour) {
            formatted = formatted.replace("&nbsp;", "");
        }
        lastTimeBucket[idx] = bucket;
        lastTimeVal[idx] = formatted;
        winCollectiveTimeHits++;
        return formatted;
    }

    public void recordGuiClockEventSkip() {
        winGuiClockEventSkips++;
    }

    public void recordGuiClockEarlySkip() {
        winGuiClockEarlySkips++;
    }

    public void recordPlayerReviveSkip() {
        winPlayerReviveSkips++;
    }

    public void recordRecruitsSkip() {
        winRecruitsSkips++;
    }

    void recordJetpackCacheHit() {
        winJetpackCacheHits++;
    }

    void recordJetpackCacheMiss() {
        winJetpackCacheMisses++;
    }

    public void recordJmGlErrorSkip() {
        winJmGlErrorSkips++;
    }

    void recordJmFboHit() {
        winJmFboHits++;
    }

    void recordJmFboMiss() {
        winJmFboMisses++;
    }

    void recordJmFboFallback() {
        winJmFboFallbacks++;
    }

    public void recordMaoPhoneMsgSkip() {
        winMaoPhoneMsgSkips++;
    }

    public void recordMaoPhoneCameraSkip() {
        winMaoPhoneCameraSkips++;
    }

    public void recordSbwFillBatched() {
        winSbwFillBatched++;
    }

    public void recordDragonLibSkip() {
        winDragonLibSkips++;
    }

    public void recordFtbChunksSkip() {
        winFtbChunksSkips++;
    }

    private void clearObjectCaches() {
        cachedClockPlayer = null;
        cachedClockTick = Integer.MIN_VALUE;
        cachedHasClock = false;
        try {
            JetpackCache.clear();
        } catch (Throwable ignored) {
        }
        try {
            JourneyMapFboCache.destroyIfOnRenderThread();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return DISPLAY_NAME;
    }

    @Override
    public boolean needsWorldBufferTracking() {
        return false;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public boolean isLatched() {
        return latched;
    }

    @Override
    public boolean setRuntimeEnabled(boolean on) {
        this.overrideActive = true;
        this.enabled = on;
        try {
            Settings.HUD_ENABLED.set(on);
        } catch (Throwable ignored) {
        }
        boolean cleared = false;
        if (this.latched) {
            this.latched = false;
            cleared = true;
        }
        if (!on) {
            clearObjectCaches();
        }
        return cleared;
    }

    @Override
    public void resetCountersAndLatch() {
        this.latched = false;
        clearObjectCaches();
        onBeginWindow();
    }

    @Override
    public void onConfigSync() {
        if (!overrideActive) {
            this.enabled = Settings.hudEnabled();
        }
    }

    @Override
    public void onWorldFrameEnd() {
        FangtangBridge.maybeReportOnFrameEnd();
    }

    public static long jmFboVramBytes() {
        try {
            return JourneyMapFboCache.vramBytes();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    public static int jmFboEntries() {
        try {
            return JourneyMapFboCache.entryCount();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static double jmFboHitRate() {
        try {
            return JourneyMapFboCache.hitRate();
        } catch (Throwable ignored) {
            return -1.0;
        }
    }

    @Override
    public void onResourceReset() {
        clearObjectCaches();
    }

    @Override
    public void onBeginWindow() {
        winGuiClockEventSkips = 0L;
        winGuiClockEarlySkips = 0L;
        winCollectiveTimeHits = 0L;
        winPlayerReviveSkips = 0L;
        winRecruitsSkips = 0L;
        winJetpackCacheHits = 0L;
        winJetpackCacheMisses = 0L;
        winJmGlErrorSkips = 0L;
        winJmFboHits = 0L;
        winJmFboMisses = 0L;
        winJmFboFallbacks = 0L;
        winMaoPhoneMsgSkips = 0L;
        winMaoPhoneCameraSkips = 0L;
        winSbwFillBatched = 0L;
        winDragonLibSkips = 0L;
        winFtbChunksSkips = 0L;
    }

    @Override
    public AdapterStats snapshot() {
        String extra = String.format(
                Locale.ROOT,
                "guiClockEventSkips=%d,guiClockEarlySkips=%d,collectiveTimeHits=%d,playerReviveSkips=%d,recruitsSkips=%d,jetpackCacheHits=%d,jetpackCacheMisses=%d,jmGlErrorSkips=%d,jmFboHits=%d,jmFboMisses=%d,jmFboFallbacks=%d,maoPhoneMsgSkips=%d,maoPhoneCameraSkips=%d,sbwFillBatched=%d,dragonLibSkips=%d,ftbChunksSkips=%d",
                winGuiClockEventSkips,
                winGuiClockEarlySkips,
                winCollectiveTimeHits,
                winPlayerReviveSkips,
                winRecruitsSkips,
                winJetpackCacheHits,
                winJetpackCacheMisses,
                winJmGlErrorSkips,
                winJmFboHits,
                winJmFboMisses,
                winJmFboFallbacks,
                winMaoPhoneMsgSkips,
                winMaoPhoneCameraSkips,
                winSbwFillBatched,
                winDragonLibSkips,
                winFtbChunksSkips
        );
        return new AdapterStats(
                ID,
                DISPLAY_NAME,
                enabled,
                latched,
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L,
                extra
        );
    }
}
