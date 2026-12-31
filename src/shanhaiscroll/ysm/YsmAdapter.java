package shanhaiscroll.ysm;

import com.elfmcys.yesstevemodel.NativeLibLoader;
import com.elfmcys.yesstevemodel.client.entity.GeoEntity;
import com.elfmcys.yesstevemodel.client.entity.LivingAnimatable;
import com.elfmcys.yesstevemodel.client.renderer.ModelPreviewRenderer;
import com.elfmcys.yesstevemodel.config.GeneralConfig;
import com.elfmcys.yesstevemodel.geckolib3.core.AnimatableEntity;
import com.elfmcys.yesstevemodel.geckolib3.core.manager.AnimationData;
import com.elfmcys.yesstevemodel.geckolib3.core.util.RateLimiter;
import com.elfmcys.yesstevemodel.geckolib3.geo.animated.AnimatedGeoModel;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import rip.ysm.compat.oculus.OculusCompat;
import rip.ysm.gpu.BoneSkinShader;
import rip.ysm.gpu.GpuCapability;
import shanhaiscroll.AdapterCircuitBreaker;
import shanhaiscroll.FangtangBridge;
import shanhaiscroll.Settings;
import shanhaiscroll.mixin.YsmAnimatableAccessor;
import shanhaiscroll.mixin.YsmRateLimiterAccessor;
import tangyuan.api.AdapterStats;
import tangyuan.api.FlushStage;
import tangyuan.api.TangyuanAdapter;
import tangyuan.api.TangyuanEngine;
import tangyuan.api.TangyuanWorldContext;

/**
 * External Tangyuan adapter for OpenYSM (yes_steve_model 2.6.6.6).
 * Optimizes GpuRenderPath batching, SSBO upload orphaning, VertexConsumer bypass,
 * speculative async update gating, capability caching, idempotent model init,
 * adaptive animation refresh rates, and records split telemetry.
 * Communicates exclusively through tangyuan.api.*.
 */
public final class YsmAdapter implements TangyuanAdapter {
    public static final String ID = "ysm";
    public static final String DISPLAY_NAME = "OpenYSM (GpuRenderPath/Anim)";
    public static final YsmAdapter INSTANCE = new YsmAdapter();

    private final AdapterCircuitBreaker breaker = new AdapterCircuitBreaker(ID);

    private volatile boolean enabled = true;
    private volatile boolean animOptEnabled = true;
    private volatile boolean overrideActive;
    private volatile boolean latched;
    private volatile boolean frameEnabled;
    private volatile boolean gpuFastActive;
    private volatile boolean cachedUseCompatRenderer;
    private volatile boolean cachedUseGpuRenderer;
    private volatile boolean cachedShaderPackInUse;
    private volatile boolean cachedGpuAvailable;
    private volatile boolean cachedShaderCompiled;

    // Render-thread telemetry window counters
    private volatile long winRenderCalls;
    private volatile long winRenderNs;
    private volatile long winAnimCalls;
    private volatile long winAnimNs;
    private volatile long winGpuCalls;
    private volatile long winGpuNs;
    private volatile long winLayerCalls;
    private volatile long winLayerNs;
    private volatile long winCacheTickCalls;
    private volatile long winCacheTickNs;
    private volatile long winCacheClearCalls;
    private volatile long winCacheClearNs;
    private volatile long winCacheWeakScanned;
    private volatile long winCacheAsyncSub;
    private volatile long winCacheSkipOffscreen;
    private volatile long winCacheSkipRate;
    private volatile long winGpuFlushNs;
    private volatile long winBatchFlushes;
    private volatile long winBatchDraws;
    private volatile long winCapCacheHits;
    private volatile long winBufSkips;
    private volatile long winModelInitSkips;
    private volatile long winFastDispatchHits;
    private volatile long winSsboOrphans;
    private volatile long winTranslucent2Pass;
    private volatile long winErrors;

    // Worker-thread-safe counters (incremented from YSM Worker threads)
    private final AtomicLong winAnimEval = new AtomicLong();
    private final AtomicLong winAnimSkip = new AtomicLong();

    private YsmAdapter() {
    }

    public boolean isFrameEnabled() {
        return frameEnabled && enabled && !latched;
    }

    public boolean isGpuFastActive() {
        return gpuFastActive && frameEnabled && enabled && !latched;
    }

    public boolean isAnimOptActive() {
        return enabled && !latched && animOptEnabled && TangyuanEngine.isEngineEnabled();
    }

    public boolean isCachedShaderCompiled() {
        return cachedShaderCompiled;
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
            gpuFastActive = false;
            TangyuanEngine.recordError();
        }
        winErrors++;
    }

    public boolean canBypassVertexConsumer(AnimatedGeoModel model, AnimatableEntity<?> animatable) {
        if (!isGpuFastActive()) {
            return false;
        }
        if (ModelPreviewRenderer.isPreview()) {
            return false;
        }
        if (animatable instanceof LivingAnimatable<?> la && la.isRenderLayersFirst()) {
            return false;
        }
        if (model == null) {
            return false;
        }
        GeoModel gm = model.getGeoModel();
        if (gm == null || breaker.isBypassed(gm.getClass())) {
            return false;
        }
        return gm.gpuMeshHandle != 0L && gm.bakedBones != null && !gm.bakedBones.isEmpty();
    }

    public boolean canFastDispatchGpu(GeoModel model, ResourceLocation tex) {
        if (!isGpuFastActive()) {
            return false;
        }
        if (ModelPreviewRenderer.isPreview()) {
            return false;
        }
        if (tex == null || model == null || breaker.isBypassed(model.getClass())) {
            return false;
        }
        return model.bakedBones != null && !model.bakedBones.isEmpty();
    }

    public boolean canBatchGpu(GeoModel model, ResourceLocation tex) {
        return canFastDispatchGpu(model, tex) && TangyuanWorldContext.isWorldActive();
    }

    public boolean shouldSkipSpeculativeAsync(GeoEntity<?> entity, float partialTick) {
        if (!isFrameEnabled()) {
            return false;
        }
        if (!entity.needsReset && !entity.isFirstFrameAfterReset) {
            winCacheSkipOffscreen++;
            return true;
        }
        if (isAnimOptActive()) {
            Entity e = entity.getEntity();
            Minecraft mc = Minecraft.m_91087_();
            if (e != null && (mc == null || e != mc.f_91074_)) {
                YsmAnimatableAccessor acc = (YsmAnimatableAccessor) entity;
                AnimationData mgr = acc.shanhaiscroll$getManager();
                RateLimiter rl = acc.shanhaiscroll$getRateLimiter();
                if (mgr != null && rl != null && mgr.startTick != -1.0F && !entity.wasAnimationActiveLastTick) {
                    float tick = e.f_19797_ + partialTick;
                    if (tick > entity.lastTick) {
                        float delta = (tick - mgr.startTick) - mgr.limbSwing;
                        float nextSeekSec = (entity.seekTime + (delta > 0.0F ? delta : 0.0F)) / 20.0F;
                        YsmRateLimiterAccessor rla = (YsmRateLimiterAccessor) rl;
                        float interval = rla.shanhaiscroll$getInterval();
                        if (interval > 0.0F
                                && (rla.shanhaiscroll$getAggregate() + (nextSeekSec - rla.shanhaiscroll$getLastRequestTime()))
                                        < interval * 0.96F) {
                            winCacheSkipRate++;
                            return true;
                        }
                    }
                }
            }
        }
        winCacheAsyncSub++;
        return false;
    }

    public void recordRender(long nanos) {
        if (nanos <= 0L) return;
        winRenderCalls++;
        winRenderNs += nanos;
    }

    public void recordAnim(long nanos) {
        if (nanos <= 0L) return;
        winAnimCalls++;
        winAnimNs += nanos;
    }

    public void recordGpuMesh(long nanos) {
        if (nanos <= 0L) return;
        winGpuCalls++;
        winGpuNs += nanos;
    }

    public void recordLayer(long nanos) {
        if (nanos <= 0L) return;
        winLayerCalls++;
        winLayerNs += nanos;
    }

    public void recordCacheTickOnly(long nanos) {
        if (nanos <= 0L) return;
        winCacheTickCalls++;
        winCacheTickNs += nanos;
    }

    public void recordCacheClearOnly(long nanos) {
        if (nanos <= 0L) return;
        winCacheClearCalls++;
        winCacheClearNs += nanos;
    }

    public void recordCacheWeakScanned(int count) {
        if (count > 0) {
            winCacheWeakScanned += count;
        }
    }

    public void recordBatchFlush(int drawn, long nanos) {
        winBatchFlushes++;
        winBatchDraws += drawn;
        if (nanos > 0L) {
            winGpuFlushNs += nanos;
        }
    }

    public void recordCapCacheHit() {
        winCapCacheHits++;
    }

    public void recordBufSkip() {
        winBufSkips++;
    }

    public void recordModelInitSkip() {
        winModelInitSkips++;
    }

    public void recordFastDispatchHit() {
        winFastDispatchHits++;
    }

    public void recordSsboOrphan() {
        winSsboOrphans++;
    }

    public void recordTranslucent2Pass() {
        winTranslucent2Pass++;
    }

    public void recordAnimEval() {
        winAnimEval.incrementAndGet();
    }

    public void recordAnimSkip() {
        winAnimSkip.incrementAndGet();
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
            Settings.YSM_ENABLED.set(on);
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
                YsmGpuBatcher.flush();
                this.gpuFastActive = false;
            }
        }
        return cleared;
    }

    @Override
    public void resetCountersAndLatch() {
        this.latched = false;
        breaker.clear();
        onBeginWindow();
        if (RenderSystem.isOnRenderThread()) {
            this.frameEnabled = enabled && !latched && TangyuanEngine.isEngineEnabled();
            if (!this.frameEnabled) {
                this.gpuFastActive = false;
            }
        }
    }

    @Override
    public void onConfigSync() {
        this.animOptEnabled = Settings.ysmAnimOptEnabled();
        if (!overrideActive) {
            this.enabled = Settings.ysmEnabled();
        }
    }

    @Override
    public void onWorldFrameBegin(long frameId) {
        boolean active = enabled && !latched && TangyuanEngine.isEngineEnabled();
        this.frameEnabled = active;
        if (!active) {
            this.gpuFastActive = false;
            return;
        }
        try {
            cachedUseCompatRenderer = GeneralConfig.USE_COMPATIBILITY_RENDERER != null
                    && Boolean.TRUE.equals(GeneralConfig.USE_COMPATIBILITY_RENDERER.get());
            cachedUseGpuRenderer = GeneralConfig.USE_GPU_RENDERER != null
                    && Boolean.TRUE.equals(GeneralConfig.USE_GPU_RENDERER.get());
            cachedShaderPackInUse = OculusCompat.isShaderPackInUse();
            cachedGpuAvailable = GpuCapability.isAvailable();
            if (!cachedShaderCompiled && !cachedUseCompatRenderer && cachedUseGpuRenderer
                    && cachedGpuAvailable && !cachedShaderPackInUse) {
                cachedShaderCompiled = BoneSkinShader.ensureCompiled();
            }
            gpuFastActive = !cachedUseCompatRenderer && cachedUseGpuRenderer
                    && cachedGpuAvailable && !cachedShaderPackInUse
                    && cachedShaderCompiled && NativeLibLoader.isLoaded();
        } catch (Throwable t) {
            gpuFastActive = false;
        }
    }

    @Override
    public void onFlushStage(FlushStage stage) {
        if (stage == FlushStage.OPAQUE) {
            YsmGpuBatcher.flush();
        }
    }

    @Override
    public void onWorldFrameEnd() {
        YsmGpuBatcher.flush();
        this.frameEnabled = false;
        this.gpuFastActive = false;
        FangtangBridge.maybeReportOnFrameEnd();
    }

    @Override
    public void onResourceReset() {
        breaker.clear();
        YsmGpuBatcher.onResourceReset();
        this.cachedShaderCompiled = false;
        this.gpuFastActive = false;
    }

    @Override
    public void onBeginWindow() {
        winRenderCalls = 0L;
        winRenderNs = 0L;
        winAnimCalls = 0L;
        winAnimNs = 0L;
        winGpuCalls = 0L;
        winGpuNs = 0L;
        winLayerCalls = 0L;
        winLayerNs = 0L;
        winCacheTickCalls = 0L;
        winCacheTickNs = 0L;
        winCacheClearCalls = 0L;
        winCacheClearNs = 0L;
        winCacheWeakScanned = 0L;
        winCacheAsyncSub = 0L;
        winCacheSkipOffscreen = 0L;
        winCacheSkipRate = 0L;
        winGpuFlushNs = 0L;
        winBatchFlushes = 0L;
        winBatchDraws = 0L;
        winCapCacheHits = 0L;
        winBufSkips = 0L;
        winModelInitSkips = 0L;
        winFastDispatchHits = 0L;
        winSsboOrphans = 0L;
        winTranslucent2Pass = 0L;
        winErrors = 0L;
        winAnimEval.set(0L);
        winAnimSkip.set(0L);
    }

    @Override
    public AdapterStats snapshot() {
        String extra = String.format(
                Locale.ROOT,
                "ysmRenderMs=%.3f,ysmRenderCalls=%d,ysmAnimMs=%.3f,ysmAnimCalls=%d,ysmGpuMs=%.3f,ysmGpuCalls=%d,ysmLayerMs=%.3f,ysmLayerCalls=%d,cacheTickMs=%.3f,cacheTickCalls=%d,cacheClearMs=%.3f,cacheClearCalls=%d,cacheWeakScanned=%d,cacheAsyncSub=%d,cacheSkipOffscreen=%d,cacheSkipRate=%d,gpuFlushMs=%.3f,batchFlushes=%d,batchDraws=%d,capCacheHits=%d,animEval=%d,animSkip=%d,bufSkips=%d,modelInitSkips=%d,fastDispatchHits=%d,ssboOrphans=%d,translucent2Pass=%d",
                winRenderNs / 1_000_000.0, winRenderCalls,
                winAnimNs / 1_000_000.0, winAnimCalls,
                winGpuNs / 1_000_000.0, winGpuCalls,
                winLayerNs / 1_000_000.0, winLayerCalls,
                winCacheTickNs / 1_000_000.0, winCacheTickCalls,
                winCacheClearNs / 1_000_000.0, winCacheClearCalls,
                winCacheWeakScanned, winCacheAsyncSub,
                winCacheSkipOffscreen, winCacheSkipRate,
                winGpuFlushNs / 1_000_000.0, winBatchFlushes, winBatchDraws,
                winCapCacheHits,
                winAnimEval.get(), winAnimSkip.get(),
                winBufSkips, winModelInitSkips, winFastDispatchHits,
                winSsboOrphans, winTranslucent2Pass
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
                0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, 0L, winErrors,
                extra
        );
    }
}
