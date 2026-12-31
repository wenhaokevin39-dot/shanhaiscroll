package fangtang.core;

import fangtang.api.FangtangApi;
import fangtang.api.ManagedResource;
import fangtang.core.Model.PressureLevel;
import java.lang.reflect.Proxy;
import java.lang.ref.Reference;
import shanhaiscroll.mts.MtsColdCache;
import tangyuan.api.TangyuanMesh;

/** Exercise both compiled modules without starting the game or touching graphics. */
public final class MtsColdIntegration {
    public static void main(String[] args) {
        ResourceRegistry registry = new ResourceRegistry(null);
        var backend = (FangtangApi.Backend) Proxy.newProxyInstance(
                FangtangApi.class.getClassLoader(), new Class<?>[]{FangtangApi.Backend.class},
                (proxy, method, values) -> {
                    if ("register".equals(method.getName())) return registry.register((ManagedResource)values[0]);
                    throw new AssertionError(method);
                });
        assert !MtsColdCache.connect();
        FangtangApi.bind(backend);
        try {
            assert MtsColdCache.connect() && MtsColdCache.connect();
            assert registry.size() == 1;
            var worker = new ProgressiveEviction(registry, () -> 0L);
            long now = System.nanoTime(), cold = now - 61_000_000_000L;
            float[] vertices = new float[24];
            vertices[11] = 1;
            vertices[20] = 1;
            var mesh = TangyuanMesh.fromTriangles(vertices);
            long size = mesh.estimatedBytes();
            var active = MtsColdCache.track(mesh, size, now);
            var renewed = MtsColdCache.track(mesh, size, cold);
            var invalid = MtsColdCache.track(mesh, size, cold);
            var victim = MtsColdCache.track(mesh, size, cold);
            var ledger = registry.captureLedger(1, 1);
            assert ledger.registeredHeapBytes() == size * 4 && ledger.totalReclaimableBytes() == size * 3;
            assert registry.simulateEvictBytes("shanhaiscroll:mts_cache", size * 8) == size * 3;
            assert renewed.get(System.nanoTime()) == mesh;
            invalid.invalidate();
            worker.enable(true);
            worker.sample(worker.epoch(), PressureLevel.HIGH, ledger, 1);
            worker.frame(1, Runnable::run);
            assert worker.status().contains("successes=1 detachedBytes=" + size) : worker.status();
            assert victim.get(now) == null;
            assert active.get(now) == mesh && renewed.get(now) == mesh;
            assert mesh.vertexCount() == 3; // detached handles remain usable by existing draw queues
            MtsColdCache.reset();
            var rebuilt = MtsColdCache.track(TangyuanMesh.fromTriangles(vertices), size, cold, true);
            var protectedLedger = registry.captureLedger(2, 1);
            assert protectedLedger.registeredHeapBytes() == size && protectedLedger.totalReclaimableBytes() == 0;
            assert rebuilt.get(now).vertexCount() == mesh.vertexCount();
            MtsColdCache.reset();
            var next = MtsColdCache.track(mesh, size, cold);
            var candidate = registry.candidate("shanhaiscroll:mts_cache");
            assert candidate.snapshot().entryCount() == 1;
            assert candidate.evict(size - 1, 250000) == 0 && next.get(now) == mesh;
            MtsColdCache.reset();
            var unloaded = MtsColdCache.track(mesh, size, cold);
            assert candidate.snapshot().reclaimableBytes() == size;
            MtsColdCache.reset();
            assert candidate.evict(size, 250000) == 0;
            assert candidate.snapshot().usedBytes() == 0;
            Reference.reachabilityFence(unloaded);
            System.out.println("[PASS] MTS integration: real mesh, reheat, invalidation, detach, rebuild, cap, reset");
        } finally {
            FangtangApi.unbind(backend);
        }
    }
}
