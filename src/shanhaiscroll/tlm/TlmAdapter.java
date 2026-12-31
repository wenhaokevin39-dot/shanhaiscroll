package shanhaiscroll.tlm;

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
 * External Tangyuan adapter for TouhouLittleMaid (built-in geckolib3 GeoMesh
 * and embedded tartaricacid.simplebedrockmodel BedrockPart).
 * Communicates exclusively through tangyuan.api.*.
 */
public final class TlmAdapter implements TangyuanAdapter {
    public static final String ID = "tlm";
    public static final String DISPLAY_NAME = "TouhouLittleMaid (GeoMesh/BedrockPart)";
    public static final TlmAdapter INSTANCE = new TlmAdapter();

    private final TangyuanQueue opaqueQueue = TangyuanEngine.createQueue("TlmOpaque", DrawOrder.OPAQUE, true, false);
    private final TangyuanQueue effectQueue = TangyuanEngine.createQueue("TlmEffect", DrawOrder.OPAQUE, true, false);
    private final AdapterCircuitBreaker breaker = new AdapterCircuitBreaker(ID);
    private static volatile int resourceEpoch;

    public static int resourceEpoch() {
        return resourceEpoch;
    }

    private volatile boolean enabled = true;
    private volatile boolean animOptEnabled = true;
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

    // Fine-grained TLM window diagnostics
    private volatile long winGeoSub;
    private volatile long winBedrockSub;
    private volatile long winRiggedGeoSub;
    private volatile long winRiggedBedrockSub;
    private volatile long winEffectSub;
    private volatile long winRejNoConsumer;
    private volatile long winRejRt;
    private volatile long winRejMesh;
    private volatile long winRejPipe;

    // Zero-alloc animation micro-breakdown timers
    private volatile long winJsAnimCalls;
    private volatile long winJsAnimNs;
    private volatile long winJsAnimEvaluated;
    private volatile long winJsAnimSkipped;
    private volatile long winGeoAnimCalls;
    private volatile long winGeoAnimNs;
    private volatile long winGeoAnimEvaluated;
    private volatile long winGeoAnimSkipped;
    private volatile long winMissingAnimHits;
    private volatile long winChatBubbleCalls;
    private volatile long winChatBubbleNs;
    private volatile long winChatBubbleQuads;
    private volatile long winChatBubbleDraws;
    private volatile long winYsmCalls;
    private volatile long winYsmNs;
    private volatile long winYsmFastPathHits;
    private volatile long winChatBubbleEmptySkips;
    private volatile long winSha1CacheHits;
    private volatile long winLayerSkips;

    private TlmAdapter() {
    }

    TangyuanQueue opaqueQueue() {
        return opaqueQueue;
    }

    TangyuanQueue effectQueue() {
        return effectQueue;
    }

    public boolean isFrameEnabled() {
        return frameEnabled && enabled && !latched;
    }

    public boolean isAnimOptEnabled() {
        return animOptEnabled;
    }

    void recordGeoSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winGeoSub++;
        if (isEffect) winEffectSub++;
    }

    void recordBedrockSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winBedrockSub++;
        if (isEffect) winEffectSub++;
    }

    void recordRiggedGeoSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winRiggedGeoSub++;
        if (isEffect) winEffectSub++;
    }

    void recordRiggedBedrockSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winRiggedBedrockSub++;
        if (isEffect) winEffectSub++;
    }

    public void recordJsAnim(long nanos) {
        if (nanos <= 0L) return;
        winJsAnimCalls++;
        winJsAnimNs += nanos;
    }

    public void recordJsAnimEvaluated() {
        winJsAnimEvaluated++;
    }

    public void recordJsAnimSkipped() {
        winJsAnimSkipped++;
    }

    public void recordGeoAnim(long nanos) {
        if (nanos <= 0L) return;
        winGeoAnimCalls++;
        winGeoAnimNs += nanos;
    }

    public void recordGeoAnimEvaluated() {
        winGeoAnimEvaluated++;
    }

    public void recordGeoAnimSkipped() {
        winGeoAnimSkipped++;
    }

    public void recordMissingAnimCacheHit() {
        winMissingAnimHits++;
    }

    public void recordChatBubble(long nanos) {
        if (nanos <= 0L) return;
        winChatBubbleCalls++;
        winChatBubbleNs += nanos;
    }

    public void recordChatBubbleQuad() {
        winChatBubbleQuads++;
    }

    public void recordChatBubbleDraw() {
        winChatBubbleDraws++;
    }

    public void recordYsmRender(long nanos) {
        if (nanos <= 0L) return;
        winYsmCalls++;
        winYsmNs += nanos;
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

    public void recordYsmFastPathHit() {
        winYsmFastPathHits++;
    }

    public void recordChatBubbleEmptySkip() {
        winChatBubbleEmptySkips++;
    }

    public void recordSha1CacheHit() {
        winSha1CacheHits++;
    }

    public void recordLayerSkip() {
        winLayerSkips++;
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
            Settings.TLM_ENABLED.set(on);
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
                TlmChatBubbleBatcher.flushAll();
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
        animOptEnabled = Settings.tlmAnimOptEnabled();
        if (!overrideActive) {
            enabled = Settings.tlmEnabled();
        }
    }

    @Override
    public void onWorldFrameBegin(long frameId) {
        this.frameEnabled = enabled && !latched && TangyuanEngine.isEngineEnabled();
    }

    @Override
    public void onFlushStage(FlushStage stage) {
        if (stage == FlushStage.OPAQUE) {
            TlmChatBubbleBatcher.flushAll();
            flushOpaque();
        } else if (stage == FlushStage.POST_OPAQUE_EFFECT) {
            flushEffect();
        }
    }

    @Override
    public void onWorldFrameEnd() {
        TlmChatBubbleBatcher.flushAll();
        flushOpaque();
        flushEffect();
        this.frameEnabled = false;
        FangtangBridge.maybeReportOnFrameEnd();
    }

    public static int cacheEntries() {
        return TlmRiggedBedrockMesher.entryCount()
                + TlmRiggedGeoMesher.entryCount()
                + TlmBedrockPartMesher.entryCount()
                + TlmGeoMeshMesher.entryCount()
                + TlmJsAnimCache.entryCount()
                + TlmSha1Cache.entryCount();
    }

    public static long cacheBytes() {
        return TlmRiggedBedrockMesher.estimatedBytes()
                + TlmRiggedGeoMesher.estimatedBytes()
                + TlmBedrockPartMesher.estimatedBytes()
                + TlmGeoMeshMesher.estimatedBytes()
                + TlmJsAnimCache.estimatedBytes()
                + TlmSha1Cache.estimatedBytes();
    }

    @Override
    public void onResourceReset() {
        resourceEpoch++;
        breaker.clear();
        TlmChatBubbleBatcher.reset();
        TlmGeoMeshMesher.clear();
        TlmBedrockPartMesher.clear();
        TlmRiggedGeoMesher.clear();
        TlmRiggedBedrockMesher.clear();
        TlmJsAnimCache.clear();
        TlmSha1Cache.clear();
        TlmRenderPipeline.onReset();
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

        winGeoSub = 0L;
        winBedrockSub = 0L;
        winRiggedGeoSub = 0L;
        winRiggedBedrockSub = 0L;
        winEffectSub = 0L;
        winRejNoConsumer = 0L;
        winRejRt = 0L;
        winRejMesh = 0L;
        winRejPipe = 0L;
        winJsAnimCalls = 0L;
        winJsAnimNs = 0L;
        winJsAnimEvaluated = 0L;
        winJsAnimSkipped = 0L;
        winGeoAnimCalls = 0L;
        winGeoAnimNs = 0L;
        winGeoAnimEvaluated = 0L;
        winGeoAnimSkipped = 0L;
        winMissingAnimHits = 0L;
        winChatBubbleCalls = 0L;
        winChatBubbleNs = 0L;
        winChatBubbleQuads = 0L;
        winChatBubbleDraws = 0L;
        winYsmCalls = 0L;
        winYsmNs = 0L;
        winYsmFastPathHits = 0L;
        winChatBubbleEmptySkips = 0L;
        winSha1CacheHits = 0L;
        winLayerSkips = 0L;
    }

    @Override
    public AdapterStats snapshot() {
        long inst = winInstances;
        long cmds = winCommands;
        double pct = inst > 0L ? 100.0 * (1.0 - (double) cmds / inst) : 0.0;
        String extra = String.format(
                Locale.ROOT,
                "riggedGeoSub=%d,riggedBedrockSub=%d,geoSub=%d,bedrockSub=%d,effectSub=%d,rejNoConsumer=%d,rejRt=%d,rejMesh=%d,rejPipe=%d,jsAnimMs=%.3f,jsAnimCalls=%d,jsAnimEval=%d,jsAnimSkip=%d,geoAnimMs=%.3f,geoAnimCalls=%d,instancingReductionPct=%.2f,geoAnimEval=%d,geoAnimSkip=%d,missingAnimHits=%d,chatBubbleMs=%.3f,chatBubbleCalls=%d,chatBubbleQuads=%d,chatBubbleDraws=%d,ysmMs=%.3f,ysmCalls=%d,ysmFastPathHits=%d,chatBubbleEmptySkips=%d,sha1CacheHits=%d,layerSkips=%d",
                winRiggedGeoSub, winRiggedBedrockSub, winGeoSub, winBedrockSub, winEffectSub,
                winRejNoConsumer, winRejRt, winRejMesh, winRejPipe,
                winJsAnimNs / 1_000_000.0, winJsAnimCalls, winJsAnimEvaluated, winJsAnimSkipped,
                winGeoAnimNs / 1_000_000.0, winGeoAnimCalls,
                pct,
                winGeoAnimEvaluated, winGeoAnimSkipped, winMissingAnimHits,
                winChatBubbleNs / 1_000_000.0, winChatBubbleCalls,
                winChatBubbleQuads, winChatBubbleDraws,
                winYsmNs / 1_000_000.0, winYsmCalls,
                winYsmFastPathHits, winChatBubbleEmptySkips, winSha1CacheHits, winLayerSkips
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
