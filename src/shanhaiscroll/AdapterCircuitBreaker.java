package shanhaiscroll;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Per-type / per-model runtime circuit breaker for rendering adapters.
 * Isolates offending models/renderers on CPU fallback without tripping the
 * whole-adapter latch until {@code maxDistinctFailures} distinct targets fail
 * or a global (null-key) error occurs.
 */
public final class AdapterCircuitBreaker {
    private static final Logger LOG = LogManager.getLogger("ShanhaiScroll");
    public static final int DEFAULT_MAX_DISTINCT_FAILURES = 8;

    private final String adapterId;
    private final int maxDistinctFailures;
    private final Set<Object> bypassed = ConcurrentHashMap.newKeySet();
    private volatile boolean hasBypassed;

    public AdapterCircuitBreaker(String adapterId) {
        this(adapterId, DEFAULT_MAX_DISTINCT_FAILURES);
    }

    public AdapterCircuitBreaker(String adapterId, int maxDistinctFailures) {
        this.adapterId = adapterId;
        this.maxDistinctFailures = Math.max(1, maxDistinctFailures);
    }

    public boolean isBypassed(Object key) {
        if (!hasBypassed || key == null) {
            return false;
        }
        return bypassed.contains(key);
    }

    /**
     * Records a failure for {@code key}.
     * Returns {@code true} when the error should escalate to the whole-adapter latch
     * (either {@code key == null} or distinct bypassed targets reached the threshold).
     */
    public boolean recordFailure(Object key, Throwable t) {
        if (key == null) {
            return true;
        }
        if (bypassed.add(key)) {
            hasBypassed = true;
            LOG.warn(
                    "[ShanhaiScroll/{}] Bypassed offending target '{}' ({}/{}): {}",
                    adapterId,
                    describeKey(key),
                    bypassed.size(),
                    maxDistinctFailures,
                    String.valueOf(t)
            );
        }
        return bypassed.size() >= maxDistinctFailures;
    }

    public int bypassedCount() {
        return hasBypassed ? bypassed.size() : 0;
    }

    public void clear() {
        if (hasBypassed) {
            bypassed.clear();
            hasBypassed = false;
        }
    }

    private static String describeKey(Object key) {
        if (key instanceof Class<?> c) {
            return c.getName();
        }
        return String.valueOf(key);
    }
}
