package shanhaiscroll.tlm;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;

/**
 * Bounded pure-JDK SHA-1 hex cache for TLM SpecialMaidRenderEvent easter-egg lookups.
 */
public final class TlmSha1Cache {
    private static final int MAX_ENTRIES = 512;
    private static final char[] HEX = "0123456789abcdef".toCharArray();
    private static final HashMap<String, String> CACHE = new HashMap<>(64);

    private TlmSha1Cache() {
    }

    public static void clear() {
        CACHE.clear();
    }

    public static int entryCount() {
        return CACHE.size();
    }

    public static long estimatedBytes() {
        return CACHE.size() * 160L;
    }

    public static String sha1Hex(String input) {
        if (input == null) {
            return "";
        }
        String cached = CACHE.get(input);
        if (cached != null) {
            TlmAdapter.INSTANCE.recordSha1CacheHit();
            return cached;
        }
        String computed = computeSha1Hex(input);
        if (CACHE.size() < MAX_ENTRIES) {
            CACHE.put(input, computed);
        }
        return computed;
    }

    private static String computeSha1Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            char[] out = new char[digest.length * 2];
            for (int i = 0; i < digest.length; i++) {
                int v = digest[i] & 0xFF;
                out[i * 2] = HEX[v >>> 4];
                out[i * 2 + 1] = HEX[v & 0x0F];
            }
            return new String(out);
        } catch (Throwable t) {
            return "";
        }
    }
}
