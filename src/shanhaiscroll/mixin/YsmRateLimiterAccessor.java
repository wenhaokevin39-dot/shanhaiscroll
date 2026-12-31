package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.geckolib3.core.util.RateLimiter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes RateLimiter timing state for zero-allocation speculative async gating.
 */
@Mixin(value = RateLimiter.class, remap = false)
public interface YsmRateLimiterAccessor {
    @Accessor("interval")
    float shanhaiscroll$getInterval();

    @Accessor("aggregate")
    float shanhaiscroll$getAggregate();

    @Accessor("lastRequestTime")
    float shanhaiscroll$getLastRequestTime();
}
