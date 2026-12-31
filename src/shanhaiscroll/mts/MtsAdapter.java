package shanhaiscroll.mts;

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
 * External Tangyuan adapter for MTS (Immersive Vehicles).
 * Dual-queue design: opaqueQueue (OPAQUE MDI instancing) + translucentQueue (ORDERED_MATERIAL).
 * Communicates exclusively through tangyuan.api.*.
 */
public final class MtsAdapter implements TangyuanAdapter {
    public static final String ID = "mts";
    public static final String DISPLAY_NAME = "MTS (Immersive Vehicles)";
    public static final MtsAdapter INSTANCE = new MtsAdapter();

    private final TangyuanQueue opaqueQueue = TangyuanEngine.createQueue("MTS_Opaque", DrawOrder.OPAQUE, true, true);
    private final TangyuanQueue translucentQueue = TangyuanEngine.createQueue("MTS_Translucent", DrawOrder.ORDERED_MATERIAL, true, true);
    private final AdapterCircuitBreaker breaker = new AdapterCircuitBreaker(ID);

    private volatile boolean enabled = true;
    private volatile boolean overrideActive;
    private volatile boolean latched;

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

    // Fine-grained MTS window diagnostics
    private volatile long winOpaqueSub;
    private volatile long winTransSub;
    private volatile long winCachedVertSub;
    private volatile long winUncachedStaticSub;
    private volatile long winRejLines;
    private volatile long winRejText;
    private volatile long winRejVolatile;
    private volatile long winRejNoRt;
    private volatile long winRejBadBuf;
    private volatile long winRejPipe;
    private volatile long winMeshBuilds;
    private volatile long winSpriteSkips;
    private volatile long winLightDedup;
    private volatile long winSoundDedup;
    private volatile long winMtsSetupNs;
    private volatile long winSolidCalls;
    private volatile long winBlendedCalls;
    private volatile long winTextHits;
    private volatile long winTextMisses;
    private volatile long winTextLoopSkips;
    private volatile long winRegexSkips;
    private volatile long winInstVarHits;
    private volatile long winFrustumCulled;

    private MtsAdapter() {
    }

    TangyuanQueue opaqueQueue() {
        return opaqueQueue;
    }

    TangyuanQueue translucentQueue() {
        return translucentQueue;
    }

    public boolean canSubmit() {
        return enabled && !latched && opaqueQueue.available() && translucentQueue.available();
    }

    void recordSubmitted(boolean translucent, boolean cachedVertices) {
        liveSubmitted++;
        winSubmitted++;
        if (translucent) winTransSub++;
        else winOpaqueSub++;
        if (cachedVertices) winCachedVertSub++;
        else winUncachedStaticSub++;
    }

    void recordRejLines() {
        liveRejected++;
        winRejected++;
        winRejLines++;
    }

    void recordRejText() {
        liveRejected++;
        winRejected++;
        winRejText++;
    }

    void recordRejVolatile() {
        liveRejected++;
        winRejected++;
        winRejVolatile++;
    }

    void recordRejNoRt() {
        liveRejected++;
        winRejected++;
        winRejNoRt++;
    }

    void recordRejBadBuf() {
        liveRejected++;
        winRejected++;
        winRejBadBuf++;
    }

    void recordRejPipe() {
        liveRejected++;
        winRejected++;
        winRejPipe++;
    }

    void recordMeshBuild() {
        winMeshBuilds++;
    }

    public void recordSpriteSkip() {
        winSpriteSkips++;
    }

    public void recordLightDedup() {
        winLightDedup++;
    }

    public void recordSoundDedup() {
        winSoundDedup++;
    }

    public void recordTextCacheHit() {
        winTextHits++;
    }

    public void recordTextCacheMiss() {
        winTextMisses++;
    }

    public void recordTextLoopSkip() {
        winTextLoopSkips++;
    }

    public void recordRegexSkip() {
        winRegexSkips++;
    }

    public void recordInstVarHit() {
        winInstVarHits++;
    }

    void recordRenderCallSetup(boolean blendingEnabled, long elapsedNs) {
        if (blendingEnabled) winBlendedCalls++;
        else winSolidCalls++;
        if (elapsedNs > 0L) winMtsSetupNs += elapsedNs;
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
            opaqueQueue.fail(t);
            translucentQueue.fail(t);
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

    void flushFrame() {
        recordFlush(opaqueQueue.flush());
        recordFlush(translucentQueue.flush());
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
            Settings.MTS_ENABLED.set(on);
        } catch (Throwable ignored) {
        }
        if (!on) {
            try {
                if (RenderSystem.isOnRenderThread()) {
                    flushFrame();
                }
            } catch (Throwable ignored) {
            }
        }
        if (this.latched) {
            this.latched = false;
            return true;
        }
        return false;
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
    }

    @Override
    public void onConfigSync() {
        if (!overrideActive) {
            enabled = Settings.mtsEnabled();
        }
    }

    @Override
    public void onFlushStage(FlushStage stage) {
        // MTS flushes in InterfaceRender.doRenderCall RETURN to preserve exact MTS draw order.
    }

    @Override
    public void onWorldFrameEnd() {
        // Safety net in case a render call exited abnormally or did not reach doRenderCall RETURN.
        MtsRenderPipeline.onWorldFrameEnd();
        FangtangBridge.maybeReportOnFrameEnd();
    }

    @Override
    public void onResourceReset() {
        breaker.clear();
        MtsRenderPipeline.reset();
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
        winTransSub = 0L;
        winCachedVertSub = 0L;
        winUncachedStaticSub = 0L;
        winRejLines = 0L;
        winRejText = 0L;
        winRejVolatile = 0L;
        winRejNoRt = 0L;
        winRejBadBuf = 0L;
        winRejPipe = 0L;
        winMeshBuilds = 0L;
        winSpriteSkips = 0L;
        winLightDedup = 0L;
        winSoundDedup = 0L;
        winMtsSetupNs = 0L;
        winSolidCalls = 0L;
        winBlendedCalls = 0L;
        winTextHits = 0L;
        winTextMisses = 0L;
        winTextLoopSkips = 0L;
        winRegexSkips = 0L;
        winInstVarHits = 0L;
        winFrustumCulled = 0L;
    }

    public void recordFrustumCulled() {
        winFrustumCulled++;
    }

    @Override
    public AdapterStats snapshot() {
        long inst = winInstances;
        long cmds = winCommands;
        double pct = inst > 0L ? 100.0 * (1.0 - (double) cmds / inst) : 0.0;
        String extra = String.format(
                Locale.ROOT,
                "instancingReductionPct=%.2f,opaqueSub=%d,transSub=%d,cachedSub=%d,uncachedSub=%d,rejLines=%d,rejText=%d,rejVolatile=%d,rejNoRt=%d,rejBadBuf=%d,rejPipe=%d,meshBuilds=%d,spriteSkips=%d,lightDedup=%d,soundDedup=%d,mtsSetupMs=%.3f,solidCalls=%d,blendedCalls=%d,textHits=%d,textMisses=%d,textLoopSkips=%d,regexSkips=%d,instVarHits=%d,frustumCulled=%d",
                pct,
                winOpaqueSub, winTransSub, winCachedVertSub, winUncachedStaticSub,
                winRejLines, winRejText, winRejVolatile, winRejNoRt, winRejBadBuf, winRejPipe,
                winMeshBuilds, winSpriteSkips, winLightDedup, winSoundDedup,
                winMtsSetupNs / 1_000_000.0, winSolidCalls, winBlendedCalls,
                winTextHits, winTextMisses, winTextLoopSkips, winRegexSkips, winInstVarHits,
                winFrustumCulled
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
