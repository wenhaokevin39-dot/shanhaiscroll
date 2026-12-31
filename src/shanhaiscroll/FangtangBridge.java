package shanhaiscroll;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import shanhaiscroll.geckolib.GeckoLibAdapter;
import shanhaiscroll.hud.HudAdapter;
import shanhaiscroll.mts.MtsColdCache;
import shanhaiscroll.mts.MtsTextCache;
import shanhaiscroll.sbm.SbmAdapter;
import shanhaiscroll.tacz.TaczAdapter;
import shanhaiscroll.tlm.TlmAdapter;

/**
 * Zero-compile-dependency soft ledger bridge to Fangtang 0.2.0+.
 * Binds {@code fangtang.api.FangtangApi#reportGauge} once via MethodHandle
 * and reports ShanhaiScroll's HEAP / VRAM gauges at 1 Hz on the render thread.
 * Optional-mod caches are queried only when their corresponding adapter was registered.
 */
public final class FangtangBridge {
    private static final long REPORT_INTERVAL_NS = 1_000_000_000L;
    private static final MethodHandle REPORT_GAUGE = resolveHandle();

    private static volatile boolean sbmActive;
    private static volatile boolean sbwActive;
    private static volatile boolean mtsActive;
    private static volatile boolean taczActive;
    private static volatile boolean tlmActive;
    private static volatile boolean geckoActive;
    private static volatile boolean jmActive;
    private static long lastReportNs;

    private FangtangBridge() {
    }

    static void markSbmActive(boolean superbWarfareLoaded) {
        sbmActive = true;
        sbwActive = superbWarfareLoaded;
    }

    static void markMtsActive() {
        mtsActive = true;
    }

    static void markTaczActive() {
        taczActive = true;
    }

    static void markTlmActive() {
        tlmActive = true;
    }

    static void markGeckoActive() {
        geckoActive = true;
    }

    static void markJmActive() {
        jmActive = true;
    }

    private static MethodHandle resolveHandle() {
        try {
            Class<?> api = Class.forName("fangtang.api.FangtangApi");
            MethodType type = MethodType.methodType(
                    boolean.class,
                    String.class, String.class, String.class, String.class,
                    boolean.class, long.class, long.class,
                    int.class, int.class, double.class, double.class
            );
            return MethodHandles.publicLookup().findStatic(api, "reportGauge", type);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void maybeReportOnFrameEnd() {
        MethodHandle h = REPORT_GAUGE;
        if (h == null) return;
        long now = System.nanoTime();
        if (lastReportNs != 0L && (now - lastReportNs) < REPORT_INTERVAL_NS) return;
        lastReportNs = now;

        if (sbmActive) {
            long sbmBytes = SbmAdapter.cacheBytes(sbwActive);
            int sbmEntries = SbmAdapter.cacheEntries(sbwActive);
            report(h, "shanhaiscroll:sbm_cache", "HEAP", "COLD_CACHE", false,
                    sbmBytes, sbmBytes, sbmEntries, -1, -1.0, 3.0);
        }

        if (mtsActive) {
            // The text LRU is render-thread-only. Never offer it to the background worker.
            if (!MtsColdCache.connect()) {
                report(h, "shanhaiscroll:mts_cache", "HEAP", "COLD_CACHE", false,
                        -1L, -1L, -1, -1, -1.0, 2.5);
            }
            report(h, "shanhaiscroll:mts_text_cache", "HEAP", "WARM_CACHE", false,
                    MtsTextCache.estimatedBytes(), 0L, MtsTextCache.entryCount(), 0, -1.0, 2.5);
        }

        if (taczActive || tlmActive || geckoActive) {
            long meshBytes = 0L;
            int meshEntries = 0;
            if (taczActive) {
                meshBytes += TaczAdapter.cacheBytes();
                meshEntries += TaczAdapter.cacheEntries();
            }
            if (tlmActive) {
                meshBytes += TlmAdapter.cacheBytes();
                meshEntries += TlmAdapter.cacheEntries();
            }
            if (geckoActive) {
                meshBytes += GeckoLibAdapter.cacheBytes();
                meshEntries += GeckoLibAdapter.cacheEntries();
            }
            report(h, "shanhaiscroll:model_mesh_cache", "HEAP", "COLD_CACHE", false,
                    meshBytes, meshBytes, meshEntries, -1, -1.0, 2.0);
        }

        if (jmActive) {
            long jmVram = HudAdapter.jmFboVramBytes();
            int jmEntries = HudAdapter.jmFboEntries();
            double jmHitRate = HudAdapter.jmFboHitRate();
            report(h, "shanhaiscroll:jm_fbo", "VRAM", "WARM_CACHE", false,
                    jmVram, jmVram, jmEntries, 0, jmHitRate, 0.5);
        }
    }

    private static void report(
            MethodHandle h,
            String id, String domainName, String priorityName,
            boolean worldScoped, long usedBytes, long reclaimableBytes,
            int entryCount, int coldEntryCount, double hitRate, double rebuildCostMsPerMb
    ) {
        try {
            boolean ignored = (boolean) h.invokeExact(
                    id, "shanhaiscroll", domainName, priorityName,
                    worldScoped, usedBytes, reclaimableBytes,
                    entryCount, coldEntryCount, hitRate, rebuildCostMsPerMb
            );
        } catch (Throwable ignored) {
        }
    }
}
