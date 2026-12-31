package shanhaiscroll.mts;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import minecrafttransportsimulator.jsondefs.AJSONMultiModelProvider;
import minecrafttransportsimulator.jsondefs.JSONSubDefinition;

/** Shared caches for MTS hot paths (render thread only, guarded for safety). */
public final class MtsFastPaths {
    public static final String NULL_TEXTURE = "\u0000shanhaiscroll-null";
    private static final Object CACHE_LOCK = new Object();
    private static final WeakHashMap<AJSONMultiModelProvider, IdentityHashMap<JSONSubDefinition, Map<Integer, String>>> TEXTURE_CACHE = new WeakHashMap<>();

    private static final int MAX_NUMBERED_CACHE = 1024;
    private static final int MAX_CACHED_PART_NUM = 16;
    private static final HashMap<String, String[]> NUMBERED_NAME_CACHE = new HashMap<>(128);
    private static int numberedNameEntries;

    static void clear() {
        synchronized (CACHE_LOCK) {
            TEXTURE_CACHE.clear();
            NUMBERED_NAME_CACHE.clear();
            numberedNameEntries = 0;
        }
    }

    private MtsFastPaths() {
    }

    /** Zero-alloc exact equivalent of regex "^.*_\\d+$" (without DOTALL). */
    public static boolean isNumberedVariable(String s) {
        if (s == null) return false;
        int len = s.length();
        if (len < 2) return false;
        int i = len - 1;
        char c = s.charAt(i);
        if (c < '0' || c > '9') return false;
        while (i > 0) {
            i--;
            c = s.charAt(i);
            if (c < '0' || c > '9') {
                if (c != '_') return false;
                for (int j = 0; j < i; j++) {
                    char p = s.charAt(j);
                    if (p == '\n' || p == '\r') return false;
                }
                return true;
            }
        }
        return false;
    }

    /** Cached "variable_partNumber" formatter for partNumber in [0, 16]. */
    public static String numberedVariableName(String variable, int partNumber) {
        if (partNumber < 0 || partNumber > MAX_CACHED_PART_NUM || variable == null) {
            return variable + "_" + partNumber;
        }
        synchronized (CACHE_LOCK) {
            String[] slots = NUMBERED_NAME_CACHE.get(variable);
            if (slots != null) {
                String hit = slots[partNumber];
                if (hit != null) return hit;
            } else if (numberedNameEntries < MAX_NUMBERED_CACHE) {
                slots = new String[MAX_CACHED_PART_NUM + 1];
                NUMBERED_NAME_CACHE.put(variable, slots);
            } else {
                return variable + "_" + partNumber;
            }
            String built = variable + "_" + partNumber;
            if (numberedNameEntries < MAX_NUMBERED_CACHE) {
                slots[partNumber] = built;
                numberedNameEntries++;
            }
            return built;
        }
    }

    /** Returns cached texture location, or null when not cached. */
    public static String cachedTexture(AJSONMultiModelProvider def, JSONSubDefinition sub, int index) {
        synchronized (CACHE_LOCK) {
            IdentityHashMap<JSONSubDefinition, Map<Integer, String>> bySub = TEXTURE_CACHE.get(def);
            if (bySub == null) {
                return null;
            }
            Map<Integer, String> byIndex = bySub.get(sub);
            if (byIndex == null) {
                return null;
            }
            return byIndex.get(index);
        }
    }

    public static void storeTexture(AJSONMultiModelProvider def, JSONSubDefinition sub, int index, String result) {
        String value = result == null ? NULL_TEXTURE : result;
        synchronized (CACHE_LOCK) {
            IdentityHashMap<JSONSubDefinition, Map<Integer, String>> bySub = TEXTURE_CACHE.get(def);
            if (bySub == null) {
                bySub = new IdentityHashMap<>();
                TEXTURE_CACHE.put(def, bySub);
            }
            Map<Integer, String> byIndex = bySub.get(sub);
            if (byIndex == null) {
                byIndex = new HashMap<>();
                bySub.put(sub, byIndex);
            }
            byIndex.put(index, value);
        }
    }
}
