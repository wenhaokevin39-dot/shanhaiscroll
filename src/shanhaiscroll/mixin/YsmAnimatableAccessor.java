package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.geckolib3.core.AnimatableEntity;
import com.elfmcys.yesstevemodel.geckolib3.core.manager.AnimationData;
import com.elfmcys.yesstevemodel.geckolib3.core.util.RateLimiter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Exposes AnimatableEntity manager and rateLimiter for zero-allocation speculative async gating.
 */
@Mixin(value = AnimatableEntity.class, remap = false)
public interface YsmAnimatableAccessor {
    @Accessor("manager")
    AnimationData shanhaiscroll$getManager();

    @Accessor("rateLimiter")
    RateLimiter shanhaiscroll$getRateLimiter();
}
