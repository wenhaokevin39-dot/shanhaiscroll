package shanhaiscroll.tacz;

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
 * External Tangyuan adapter for TACZ BedrockModel / BedrockPart.
 * Communicates exclusively through tangyuan.api.*.
 */
public final class TaczAdapter implements TangyuanAdapter {
    public static final String ID = "tacz";
    public static final String DISPLAY_NAME = "TACZ (BedrockModel/Part)";
    public static final TaczAdapter INSTANCE = new TaczAdapter();

    private final TangyuanQueue queue = TangyuanEngine.createQueue("TACZ", DrawOrder.OPAQUE, true, false);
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

    // Fine-grained TACZ window diagnostics
    private volatile long winModelHits;
    private volatile long winPartHits;
    private volatile long winTempPartHits;
    private volatile long winFuncHits;
    private volatile long winEndBatchSkips;
    private volatile long winStencilSkips;
    private volatile long winCpuFallbacks;
    private volatile long winCpuNs;
    private volatile long winRejRt;
    private volatile long winRejNoConsumer;
    private volatile long winRejMesh;
    private volatile long winRejPipe;

    private TaczAdapter() {
    }

    TangyuanQueue queue() {
        return queue;
    }

    boolean isFrameEnabled() {
        return frameEnabled && enabled && !latched;
    }

    void recordSubmitted(long count) {
        if (count <= 0L) return;
        liveSubmitted += count;
        winSubmitted += count;
    }

    void recordModelHit() {
        winModelHits++;
    }

    void recordPartHit() {
        winPartHits++;
    }

    void recordTempPartHit() {
        winTempPartHits++;
    }

    void recordFuncHit() {
        winFuncHits++;
    }

    void recordEndBatchSkip() {
        winEndBatchSkips++;
    }

    public void recordStencilSkip() {
        winStencilSkips++;
    }

    void recordCpuFallback() {
        winCpuFallbacks++;
    }

    void recordCpuNs(long nanos) {
        if (nanos > 0L) {
            winCpuNs += nanos;
        }
    }

    void recordRejRt() {
        liveRejected++;
        winRejected++;
        winRejRt++;
    }

    void recordRejNoConsumer() {
        liveRejected++;
        winRejected++;
        winRejNoConsumer++;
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
            queue.fail(t);
            TangyuanEngine.recordError();
        }
        liveErrors++;
        winErrors++;
    }

    void flushPending() {
        FlushResult r = queue.flush();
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
            Settings.TACZ_ENABLED.set(on);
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
                flushPending();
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
            enabled = Settings.taczEnabled();
        }
    }

    @Override
    public void onWorldFrameBegin(long frameId) {
        this.frameEnabled = enabled && !latched && TangyuanEngine.isEngineEnabled();
    }

    @Override
    public void onFlushStage(FlushStage stage) {
        if (stage == FlushStage.OPAQUE) {
            flushPending();
        }
    }

    @Override
    public void onWorldFrameEnd() {
        flushPending();
        this.frameEnabled = false;
        FangtangBridge.maybeReportOnFrameEnd();
    }

    public static int cacheEntries() {
        return BedrockPartMesher.entryCount();
    }

    public static long cacheBytes() {
        return BedrockPartMesher.estimatedBytes();
    }

    @Override
    public void onResourceReset() {
        breaker.clear();
        BedrockPartMesher.clear();
        TaczRenderPipeline.onReset();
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

        winModelHits = 0L;
        winPartHits = 0L;
        winTempPartHits = 0L;
        winFuncHits = 0L;
        winEndBatchSkips = 0L;
        winStencilSkips = 0L;
        winCpuFallbacks = 0L;
        winCpuNs = 0L;
        winRejRt = 0L;
        winRejNoConsumer = 0L;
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
                "modelHits=%d,partHits=%d,tempPartHits=%d,funcHits=%d,endBatchSkips=%d,stencilSkips=%d,cpuFallbacks=%d,taczCpuMs=%.3f,rejRt=%d,rejNoConsumer=%d,rejMesh=%d,rejPipe=%d,instancingReductionPct=%.2f",
                winModelHits, winPartHits, winTempPartHits, winFuncHits,
                winEndBatchSkips, winStencilSkips, winCpuFallbacks,
                winCpuNs / 1_000_000.0,
                winRejRt, winRejNoConsumer, winRejMesh, winRejPipe, pct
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
