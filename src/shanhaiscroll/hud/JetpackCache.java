package shanhaiscroll.hud;

import com.possible_triangle.flightlib.api.IFlightApi;
import com.possible_triangle.flightlib.api.IJetpack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Isolated per-tick LocalPlayer jetpack lookup cache so HudAdapter never eagerly
 * links flightlib classes when create_jetpack is absent.
 */
public final class JetpackCache {
    private static LocalPlayer cachedPlayer;
    private static int cachedTick = Integer.MIN_VALUE;
    private static IJetpack.Context cachedContext;

    private JetpackCache() {
    }

    public static IJetpack.Context findJetpackCached(IFlightApi api, LivingEntity entity) {
        if (!HudAdapter.INSTANCE.isActive() || !(entity instanceof LocalPlayer lp)) {
            return api.findJetpack(entity);
        }
        int tick = lp.f_19797_;
        if (cachedPlayer == lp && cachedTick == tick) {
            HudAdapter.INSTANCE.recordJetpackCacheHit();
            return cachedContext;
        }
        IJetpack.Context ctx = api.findJetpack(entity);
        cachedPlayer = lp;
        cachedTick = tick;
        cachedContext = ctx;
        HudAdapter.INSTANCE.recordJetpackCacheMiss();
        return ctx;
    }

    public static void clear() {
        cachedPlayer = null;
        cachedTick = Integer.MIN_VALUE;
        cachedContext = null;
    }
}
