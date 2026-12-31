package shanhaiscroll.geckolib;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Locale;
import shanhaiscroll.AdapterCircuitBreaker;
import shanhaiscroll.FangtangBridge;
import shanhaiscroll.Settings;
import tangyuan.api.AdapterStats;
import tangyuan.api.DrawOrder;
import tangyuan.api.FlushResult;
import tangyuan.api.FlushStage;
import tangyuan.api.TangyuanAdapter;
import tangyuan.api.TangyuanEngine;
import tangyuan.api.TangyuanQueue;

/**
 * External Tangyuan adapter for GeckoLib GeoRenderer / GeoBone.
 * Maintains separate OPAQUE and EFFECT queues so AutoGlowingGeoLayer / eyes / decal
 * flush strictly after opaque geometry with bit-identical depth.
 * Communicates exclusively through tangyuan.api.*.
 */
public final class GeckoLibAdapter implements TangyuanAdapter {
    public static final String ID = "geckolib";
    public static final String DISPLAY_NAME = "GeckoLib (GeoRenderer/GeoBone)";
    public static final GeckoLibAdapter INSTANCE = new GeckoLibAdapter();

    private final TangyuanQueue opaqueQueue = TangyuanEngine.createQueue("GeckoLibOpaque", DrawOrder.OPAQUE, true, false);
    private final TangyuanQueue effectQueue = TangyuanEngine.createQueue("GeckoLibEffect", DrawOrder.OPAQUE, true, false);
    private final AdapterCircuitBreaker breaker = new AdapterCircuitBreaker(ID);

    private volatile boolean enabled = true;
    private volatile boolean overrideActive;
    private volatile boolean latched;
    private boolean frameEnabled;

    // Live counters (cleared by resetCountersAndLatch)
    private volatile long liveSubmitted;
    private volatile long liveRejected;
    private volatile long liveGpuDraws;
    private volatile long liveCpuDraws;
    private volatile long liveInstances;
    private volatile long liveCommands;
    private volatile long liveSubmitNs;
    private volatile long liveFastBindHits;
    private volatile long liveFullApplyCalls;
    private volatile long liveErrors;

    // Window counters (cleared by onBeginWindow / resetCountersAndLatch)
    private volatile long winSubmitted;
    private volatile long winRejected;
    private volatile long winGpuDraws;
    private volatile long winCpuDraws;
    private volatile long winInstances;
    private volatile long winCommands;
    private volatile long winSubmitNs;
    private volatile long winFastBindHits;
    private volatile long winFullApplyCalls;
    private volatile long winErrors;

    // Fine-grained GeckoLib window diagnostics
    private volatile long winOpaqueSub;
    private volatile long winEffectSub;
    private volatile long winRejNoConsumer;
    private volatile long winRejRt;
    private volatile long winRejMesh;
    private volatile long winRejPipe;

    private GeckoLibAdapter() {
    }

    TangyuanQueue opaqueQueue() {
        return opaqueQueue;
    }

    TangyuanQueue effectQueue() {
        return effectQueue;
    }

    boolean isFrameEnabled() {
        return frameEnabled && enabled && !latched;
    }

    void recordOpaqueSubmitted() {
        liveSubmitted++;
        winSubmitted++;
        winOpaqueSub++;
    }

    void recordEffectSubmitted() {
        liveSubmitted++;
        winSubmitted++;
        winEffectSub++;
    }

    void recordRejNoConsumer() {
        liveRejected++;
        winRejected++;
        winRejNoConsumer++;
    }

    void recordRejRt() {
        liveRejected++;
        winRejected++;
        winRejRt++;
    }

    void recordRejMesh() {
        liveRejected++;
        winRejected++;
        winRejMesh++;
    }

    void recordRejPipe() {
        liveRejected++;
        winRejected++;
        winRejPipe++;
    }

    public boolean isBypassed(Object key) {
        return breaker.isBypassed(key);
    }

    void recordError(Throwable t) {
        recordError(null, t);
    }

    public void recordError(Object key, Throwable t) {
        if (breaker.recordFailure(key, t)) {
            latched = true;
            frameEnabled = false;
            opaqueQueue.fail(t);
            effectQueue.fail(t);
            TangyuanEngine.recordError();
        }
        liveErrors++;
        winErrors++;
    }

    private void recordFlush(FlushResult r) {
        if (r == null) return;
        liveGpuDraws += r.gpuDraws();
        liveCpuDraws += r.cpuDraws();
        liveInstances += r.instances();
        liveCommands += r.commands();
        liveSubmitNs += r.submitNs();
        liveFastBindHits += r.fastBindHits();
        liveFullApplyCalls += r.fullApplyCalls();
        liveErrors += r.errors();

        winGpuDraws += r.gpuDraws();
        winCpuDraws += r.cpuDraws();
        winInstances += r.instances();
        winCommands += r.commands();
        winSubmitNs += r.submitNs();
        winFastBindHits += r.fastBindHits();
        winFullApplyCalls += r.fullApplyCalls();
        winErrors += r.errors();
    }

    void flushOpaque() {
        recordFlush(opaqueQueue.flush());
    }

    void flushEffect() {
        recordFlush(effectQueue.flush());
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
        return enabled && !latched;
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
            Settings.GECKOLIB_ENABLED.set(on);
        } catch (Throwable ignored) {
        }
        boolean cleared = false;
        if (this.latched) {
            this.latched = false;
            cleared = true;
        }
        if (RenderSystem.isOnRenderThread()) {
            this.frameEnabled = on && !latched && TangyuanEngine.isEngineEnabled();
            if (!on) {
                flushOpaque();
                flushEffect();
            }
        }
        return cleared;
    }

    @Override
    public void resetCountersAndLatch() {
        latched = false;
        breaker.clear();
        liveSubmitted = 0L;
        liveRejected = 0L;
        liveGpuDraws = 0L;
        liveCpuDraws = 0L;
        liveInstances = 0L;
        liveCommands = 0L;
        liveSubmitNs = 0L;
        liveFastBindHits = 0L;
        liveFullApplyCalls = 0L;
        liveErrors = 0L;

        onBeginWindow();
        if (RenderSystem.isOnRenderThread()) {
            this.frameEnabled = enabled && !latched && TangyuanEngine.isEngineEnabled();
        }
    }

    @Override
    public void onConfigSync() {
        if (!overrideActive) {
            enabled = Settings.geckolibEnabled();
        }
    }

    @Override
    public void onWorldFrameBegin(long frameId) {
        this.frameEnabled = enabled && !latched && TangyuanEngine.isEngineEnabled();
    }

    @Override
    public void onFlushStage(FlushStage stage) {
        if (stage == FlushStage.OPAQUE) {
            flushOpaque();
        } else if (stage == FlushStage.POST_OPAQUE_EFFECT) {
            flushEffect();
        }
    }

    @Override
    public void onWorldFrameEnd() {
        flushOpaque();
        flushEffect();
        this.frameEnabled = false;
        FangtangBridge.maybeReportOnFrameEnd();
    }

    public static int cacheEntries() {
        return GeoBoneMesher.entryCount();
    }

    public static long cacheBytes() {
        return GeoBoneMesher.estimatedBytes();
    }

    @Override
    public void onResourceReset() {
        breaker.clear();
        GeoBoneMesher.clear();
        GeckoLibRenderPipeline.onReset();
    }

    @Override
    public void onBeginWindow() {
        winSubmitted = 0L;
        winRejected = 0L;
        winGpuDraws = 0L;
        winCpuDraws = 0L;
        winInstances = 0L;
        winCommands = 0L;
        winSubmitNs = 0L;
        winFastBindHits = 0L;
        winFullApplyCalls = 0L;
        winErrors = 0L;

        winOpaqueSub = 0L;
        winEffectSub = 0L;
        winRejNoConsumer = 0L;
        winRejRt = 0L;
        winRejMesh = 0L;
        winRejPipe = 0L;
    }

    @Override
    public AdapterStats snapshot() {
        long inst = winInstances;
        long cmds = winCommands;
        double pct = inst > 0L ? 100.0 * (1.0 - (double) cmds / inst) : 0.0;
        String extra = String.format(
                Locale.ROOT,
                "opaqueSub=%d,effectSub=%d,rejNoConsumer=%d,rejRt=%d,rejMesh=%d,rejPipe=%d,instancingReductionPct=%.2f",
                winOpaqueSub, winEffectSub, winRejNoConsumer, winRejRt, winRejMesh, winRejPipe, pct
        );
        int bypassed = breaker.bypassedCount();
        if (bypassed > 0) {
            extra += ",bypassed=" + bypassed;
        }
        return new AdapterStats(
                ID,
                DISPLAY_NAME,
                enabled,
                latched,
                winSubmitted,
                winRejected,
                winGpuDraws,
                winCpuDraws,
                inst,
                cmds,
                winSubmitNs,
                winFastBindHits,
                winFullApplyCalls,
                winErrors,
                extra
        );
    }
}
