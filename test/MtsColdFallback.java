package shanhaiscroll.verify;

import shanhaiscroll.mts.MtsColdCache;

public final class MtsColdFallback {
    public static void main(String[] args) {
        assert !MtsColdCache.connect();
        assert !MtsColdCache.active();
        assert MtsColdCache.track(new Object(), 1, 1) == null;
        System.out.println("[PASS] MTS soft fallback");
    }
}
