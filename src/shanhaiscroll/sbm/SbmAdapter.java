package shanhaiscroll.sbm;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Locale;
import net.minecraft.client.renderer.RenderType;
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
 * External Tangyuan adapter for SimpleBedrockModel v2 (SuperbWarfare vehicles).
 * Communicates exclusively through tangyuan.api.*.
 */
public final class SbmAdapter implements TangyuanAdapter {
    public static final String ID = "sbm";
    public static final String DISPLAY_NAME = "SimpleBedrockModel v2 (SuperbWarfare)";
    public static final SbmAdapter INSTANCE = new SbmAdapter();

    private final TangyuanQueue opaqueQueue = TangyuanEngine.createQueue("SbmOpaque", DrawOrder.OPAQUE, true, false);
    private final TangyuanQueue effectQueue = TangyuanEngine.createQueue("SbmEffect", DrawOrder.OPAQUE, true, false);
    private final AdapterCircuitBreaker breaker = new AdapterCircuitBreaker(ID);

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

    // Fine-grained SBM window diagnostics
    private volatile long winQuadSub;
    private volatile long winVertexSub;
    private volatile long winRiggedQuadSub;
    private volatile long winRiggedVertexSub;
    private volatile long winEffectSub;
    private volatile long winRejNoConsumer;
    private volatile long winRejRt;
    private volatile long winRejMesh;
    private volatile long winRejPipe;
    private volatile long winPaletteHits;
    private volatile long winPaletteMisses;
    private volatile long winDummyBlendSkips;
    private volatile long winEmptyAnimTickSkips;
    private volatile long winStaticPoseHits;
    private volatile long winStaticPaletteSkips;
    private volatile long winDogTagSkips;
    private volatile long winDummyEntityCacheHits;
    private volatile long winUnmannedSeatSkips;
    private volatile long winZeroScaleFlareSkips;
    private volatile long winStaticBlendSkips;
    private volatile Object winAnimRejectKey0;
    private volatile Object winAnimRejectKey1;
    private volatile String winAnimReject0;
    private volatile String winAnimReject1;
    private volatile Object winPoseRejectKey0;
    private volatile Object winPoseRejectKey1;
    private volatile String winPoseReject0;
    private volatile String winPoseReject1;
    private volatile String winLastRejRt = "none";

    private SbmAdapter() {
    }

    public static boolean isAvailable() {
        try {
            Class.forName(
                    "com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunkRenderer",
                    false,
                    SbmAdapter.class.getClassLoader()
            );
            return true;
        } catch (Throwable t) {
            return false;
        }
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

    void recordQuadSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winQuadSub++;
        if (isEffect) winEffectSub++;
    }

    void recordVertexSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winVertexSub++;
        if (isEffect) winEffectSub++;
    }

    void recordRiggedQuadSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winRiggedQuadSub++;
        if (isEffect) winEffectSub++;
    }

    void recordRiggedVertexSubmitted(boolean isEffect) {
        liveSubmitted++;
        winSubmitted++;
        winRiggedVertexSub++;
        if (isEffect) winEffectSub++;
    }

    void recordRejNoConsumer() {
        liveRejected++;
        winRejected++;
        winRejNoConsumer++;
    }

    void recordRejRt(RenderType rt) {
        liveRejected++;
        winRejected++;
        winRejRt++;
        if (rt != null && "none".equals(winLastRejRt)) {
            winLastRejRt = extractRtLabel(rt);
        }
    }

    private static String extractRtLabel(RenderType rt) {
        String s = rt.toString();
        if (s == null) return "null";
        String name = s;
        if (s.startsWith("RenderType[")) {
            int end = s.indexOf(':', 11);
            if (end <= 11) end = s.indexOf(']', 11);
            if (end > 11) name = s.substring(11, end);
        }
        String label = name + ":" + rt.m_173186_();
        return label.length() > 48 ? label.substring(0, 48) : label;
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

    void recordPaletteHit() {
        winPaletteHits++;
    }

    void recordPaletteMiss() {
        winPaletteMisses++;
    }

    public void recordDummyBlendSkipped() {
        winDummyBlendSkips++;
    }

    public void recordEmptyAnimTickSkip() {
        winEmptyAnimTickSkips++;
    }

    public void recordStaticPoseHit() {
        winStaticPoseHits++;
    }

    void recordStaticPaletteSkip() {
        winStaticPaletteSkips++;
    }

    void recordDogTagSkip() {
        winDogTagSkips++;
    }

    void recordDummyEntityCacheHit() {
        winDummyEntityCacheHits++;
    }

    public void recordUnmannedSeatSkip() {
        winUnmannedSeatSkips++;
    }

    public void recordZeroScaleFlareSkip() {
        winZeroScaleFlareSkips++;
    }

    public void recordStaticBlendSkip() {
        winStaticBlendSkips++;
    }

    public boolean needsAnimRejectDiag(Object key) {
        return key != null && (winAnimRejectKey0 == null || (winAnimRejectKey1 == null && winAnimRejectKey0 != key));
    }

    public void recordAnimReject(Object key, String reason) {
        if (key == null || reason == null) return;
        if (winAnimRejectKey0 == null) {
            winAnimRejectKey0 = key;
            winAnimReject0 = reason;
        } else if (winAnimRejectKey1 == null && winAnimRejectKey0 != key) {
            winAnimRejectKey1 = key;
            winAnimReject1 = reason;
        }
    }

    public boolean needsPoseRejectDiag(Object key) {
        return key != null && (winPoseRejectKey0 == null || (winPoseRejectKey1 == null && winPoseRejectKey0 != key));
    }

    public void recordPoseReject(Object key, String reason) {
        if (key == null || reason == null) return;
        if (winPoseRejectKey0 == null) {
            winPoseRejectKey0 = key;
            winPoseReject0 = reason;
        } else if (winPoseRejectKey1 == null && winPoseRejectKey0 != key) {
            winPoseRejectKey1 = key;
            winPoseReject1 = reason;
        }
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
            Settings.SBM_ENABLED.set(on);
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
        animOptEnabled = Settings.sbmAnimOptEnabled();
        if (!overrideActive) {
            enabled = Settings.sbmEnabled();
        }
    }

    @Override
    public void onWorldFrameBegin(long frameId) {
        SbmRenderPipeline.resetFallbackSkip();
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
        SbmRenderPipeline.resetFallbackSkip();
        this.frameEnabled = false;
        FangtangBridge.maybeReportOnFrameEnd();
    }

    public static int cacheEntries(boolean includeVehicleCache) {
        int total = SbmChunkMesher.entryCount() + SbmRiggedMesher.entryCount();
        if (includeVehicleCache) {
            try {
                total += SbmVehicleCache.entryCount();
            } catch (Throwable ignored) {
            }
        }
        return total;
    }

    public static long cacheBytes(boolean includeVehicleCache) {
        long total = SbmChunkMesher.estimatedBytes() + SbmRiggedMesher.estimatedBytes();
        if (includeVehicleCache) {
            try {
                total += SbmVehicleCache.estimatedBytes();
            } catch (Throwable ignored) {
            }
        }
        return total;
    }

    @Override
    public void onResourceReset() {
        breaker.clear();
        SbmChunkMesher.clear();
        SbmRiggedMesher.clear();
        SbmVehicleCache.clear();
        SbmRenderPipeline.onReset();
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

        winQuadSub = 0L;
        winVertexSub = 0L;
        winRiggedQuadSub = 0L;
        winRiggedVertexSub = 0L;
        winEffectSub = 0L;
        winRejNoConsumer = 0L;
        winRejRt = 0L;
        winRejMesh = 0L;
        winRejPipe = 0L;
        winPaletteHits = 0L;
        winPaletteMisses = 0L;
        winDummyBlendSkips = 0L;
        winEmptyAnimTickSkips = 0L;
        winStaticPoseHits = 0L;
        winStaticPaletteSkips = 0L;
        winDogTagSkips = 0L;
        winDummyEntityCacheHits = 0L;
        winUnmannedSeatSkips = 0L;
        winZeroScaleFlareSkips = 0L;
        winStaticBlendSkips = 0L;
        winAnimRejectKey0 = null;
        winAnimRejectKey1 = null;
        winAnimReject0 = null;
        winAnimReject1 = null;
        winPoseRejectKey0 = null;
        winPoseRejectKey1 = null;
        winPoseReject0 = null;
        winPoseReject1 = null;
        winLastRejRt = "none";
    }

    @Override
    public AdapterStats snapshot() {
        long inst = winInstances;
        long cmds = winCommands;
        double pct = inst > 0L ? 100.0 * (1.0 - (double) cmds / inst) : 0.0;
        String rAnim0 = winAnimReject0;
        String rAnim1 = winAnimReject1;
        String lastAnimReject = (rAnim0 == null) ? "none" : (rAnim1 == null ? rAnim0 : rAnim0 + "|" + rAnim1);
        String rPose0 = winPoseReject0;
        String rPose1 = winPoseReject1;
        String lastPoseReject = (rPose0 == null) ? "none" : (rPose1 == null ? rPose0 : rPose0 + "|" + rPose1);
        String extra = String.format(
                Locale.ROOT,
                "riggedQuadSub=%d,riggedVertexSub=%d,quadSub=%d,vertexSub=%d,effectSub=%d,rejNoConsumer=%d,rejRt=%d,rejMesh=%d,rejPipe=%d,instancingReductionPct=%.2f,paletteHits=%d,paletteMisses=%d,dummyBlendSkips=%d,emptyAnimTickSkips=%d,staticPoseHits=%d,staticPaletteSkips=%d,dogTagSkips=%d,dummyEntityCacheHits=%d,unmannedSeatSkips=%d,zeroScaleFlareSkips=%d,staticBlendSkips=%d,lastAnimReject=%s,lastPoseReject=%s,lastRejRt=%s",
                winRiggedQuadSub, winRiggedVertexSub, winQuadSub, winVertexSub, winEffectSub,
                winRejNoConsumer, winRejRt, winRejMesh, winRejPipe, pct,
                winPaletteHits, winPaletteMisses, winDummyBlendSkips,
                winEmptyAnimTickSkips, winStaticPoseHits, winStaticPaletteSkips,
                winDogTagSkips, winDummyEntityCacheHits, winUnmannedSeatSkips, winZeroScaleFlareSkips,
                winStaticBlendSkips, lastAnimReject, lastPoseReject, winLastRejRt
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
