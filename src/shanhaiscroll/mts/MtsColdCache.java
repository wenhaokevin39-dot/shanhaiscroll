package shanhaiscroll.mts;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLongFieldUpdater;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.LongBinaryOperator;
import java.util.function.Supplier;

/**
 * Optional global index. Only the vertex owner holds a slot strongly. Nothing in
 * the sampler retains a vertex, mesh, world, text LRU or graphics context.
 */
public final class MtsColdCache {
    static final long COLD_NS = 60_000_000_000L;
    private static final long DEAD = Long.MIN_VALUE;
    private static final int LIMIT = 8192;
    private static volatile MtsColdCache current;
    private static AutoCloseable registration;
    private static boolean unsupported;
    private final AtomicReferenceArray<WeakReference<Slot<?>>> index = new AtomicReferenceArray<>(LIMIT);
    private int cursor; // single render writer
    private volatile Batch batch;

    private MtsColdCache() {}

    public static boolean connect() {
        if (registration != null) return true;
        if (unsupported) return false;
        try {
            Class<?> api = Class.forName("fangtang.api.FangtangApi");
            var method = api.getMethod("registerColdHeapCache", String.class, String.class,
                    double.class, Supplier.class, LongBinaryOperator.class);
            registration = (AutoCloseable) method.invoke(null, "shanhaiscroll:mts_cache",
                    "shanhaiscroll", 2.5, (Supplier<long[]>) MtsColdCache::snapshot,
                    (LongBinaryOperator) MtsColdCache::evict);
            if (registration != null) current = new MtsColdCache();
        } catch (ReflectiveOperationException | LinkageError ignored) {
            unsupported = true;
            return false;
        }
        return registration != null;
    }

    public static boolean active() { return current != null; }

    public static void reset() {
        if (current != null) current = new MtsColdCache();
    }

    public static final class Slot<T> {
        private static final AtomicLongFieldUpdater<Slot> TOUCH =
                AtomicLongFieldUpdater.newUpdater(Slot.class, "touch");
        private volatile long touch;
        private volatile T value;
        private final long bytes;
        private final boolean protectedRebuild;

        private Slot(T value, long bytes, long now, boolean protectedRebuild) {
            this.protectedRebuild = protectedRebuild;
            this.value = value;
            this.bytes = bytes;
            touch = now;
        }

        public T get(long now) {
            long seen = touch;
            if (seen == DEAD) return null;
            // Repeated draws in one pass share a timestamp. No allocation on hit.
            if (seen != now && !TOUCH.compareAndSet(this, seen, now)) return null;
            return value;
        }

        public void invalidate() {
            touch = DEAD;
            value = null;
        }

        private long detach(long now, long limit) {
            long seen = touch;
            if (protectedRebuild || seen == DEAD || bytes > limit || now - seen < COLD_NS
                    || !TOUCH.compareAndSet(this, seen, DEAD)) return 0;
            value = null;
            return bytes;
        }
    }

    public static <T> Slot<T> track(T value, long bytes, long now) {
        return track(value, bytes, now, false);
    }

    public static <T> Slot<T> track(T value, long bytes, long now, boolean protectedRebuild) {
        MtsColdCache pool = current;
        if (pool == null || value == null || bytes <= 0) return null;
        // Bounded probing. On saturation leave the owner's normal cache untouched.
        for (int i = 0; i < 16; i++) {
            int pos = pool.cursor++ & (LIMIT - 1);
            var ref = pool.index.get(pos);
            Slot<?> old = ref == null ? null : ref.get();
            if (old != null && old.touch != DEAD) continue;
            Slot<T> slot = new Slot<>(value, bytes, now, protectedRebuild);
            pool.index.set(pos, new WeakReference<>(slot));
            return slot;
        }
        return null;
    }

    private static final class Batch {
        final long created;
        final ArrayList<WeakReference<Slot<?>>> cold = new ArrayList<>();
        volatile long[] totals;
        int next;
        Batch(long now) { created = now; }
    }

    static long[] snapshot() {
        MtsColdCache pool = current;
        if (pool == null) return new long[4];
        long now = System.nanoTime();
        Batch b = pool.batch;
        if (b == null || now - b.created >= 500_000_000L) {
            b = new Batch(now);
            long used = 0, reclaim = 0, entries = 0;
            for (int i = 0; i < LIMIT; i++) {
                var ref = pool.index.get(i);
                Slot<?> slot = ref == null ? null : ref.get();
                if (slot == null) continue;
                long stamp = slot.touch;
                if (stamp == DEAD) continue;
                used += slot.bytes;
                entries++;
                if (!slot.protectedRebuild && now - stamp >= COLD_NS) {
                    b.cold.add(ref);
                    reclaim += slot.bytes;
                }
            }
            b.totals = new long[]{used, reclaim, entries, b.cold.size()};
            pool.batch = b;
        }
        return b.totals;
    }

    static long evict(long targetBytes, long budgetNs) {
        long start = System.nanoTime();
        MtsColdCache pool = current;
        Batch b = pool == null ? null : pool.batch;
        if (b == null || targetBytes <= 0) return 0;
        // Only the Fangtang sampler consumes the batch. Recheck activity after planning.
        while (b.next < b.cold.size()) {
            long now = System.nanoTime();
            if (now - start >= budgetNs || current != pool || pool.batch != b) break;
            Slot<?> slot = b.cold.get(b.next++).get();
            if (slot == null) continue;
            long bytes = slot.detach(now, targetBytes);
            if (bytes == 0) continue;
            long[] t = b.totals;
            b.totals = new long[]{t[0] - bytes, t[1] - bytes, t[2] - 1, t[3] - 1};
            return bytes;
        }
        return 0;
    }
}
