package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.AnimatableEntity;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.manager.AnimationData;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.processor.AnimationProcessor;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.util.RateLimiter;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shanhaiscroll.tlm.TlmAdapter;

/**
 * Fixes TLM GeckoLib3's 400x RateLimiter unit bug (evaluating in true seconds seekTime / 20.0)
 * and applies distance-aware adaptive cadence while keeping instant bypass for critical events.
 */
@Mixin(value = AnimatableEntity.class, remap = false)
public abstract class TlmAnimatableEntityMixin {
    @Shadow
    private double seekTime;

    @Shadow
    @Final
    protected Entity entity;

    @Shadow
    @Final
    private AnimationData manager;

    @Shadow
    @Final
    private AnimationProcessor animationProcessor;

    @Shadow
    private AnimatedGeoModel currentModel;

    @Unique
    private float shanhaiscroll$lastAnimEvalSec = -1.0F;

    @Unique
    private AnimatedGeoModel shanhaiscroll$lastAnimatedModel;

    @Redirect(
            method = "setCustomAnimations(Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/molang/context/AnimationContext;Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/event/predicate/AnimationEvent;)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/util/RateLimiter;request(F)Z"
            )
    )
    private boolean shanhaiscroll$requestRateLimit(RateLimiter limiter, float brokenTime) {
        if (!TlmAdapter.INSTANCE.isFrameEnabled() || !TlmAdapter.INSTANCE.isAnimOptEnabled()) {
            shanhaiscroll$lastAnimEvalSec = -1.0F;
            return limiter.request(brokenTime);
        }

        float timeSec = (float) (this.seekTime / 20.0D);
        boolean bypass = shanhaiscroll$lastAnimEvalSec < 0.0F
                || timeSec < shanhaiscroll$lastAnimEvalSec
                || (this.manager != null && this.manager.isFirstTick)
                || (this.animationProcessor != null && this.animationProcessor.reloadAnimations)
                || (this.currentModel != this.shanhaiscroll$lastAnimatedModel)
                || (this.entity instanceof LivingEntity le && (le.f_20916_ > 0 || le.f_20911_));

        if (bypass) {
            shanhaiscroll$lastAnimEvalSec = timeSec;
            shanhaiscroll$lastAnimatedModel = this.currentModel;
            TlmAdapter.INSTANCE.recordGeoAnimEvaluated();
            return true;
        }

        float interval = 1.0F / 60.0F;
        Minecraft mc = Minecraft.m_91087_();
        Entity cam = (mc != null) ? mc.m_91288_() : null;
        if (cam != null && this.entity != null) {
            double distSq = this.entity.m_20280_(cam);
            if (distSq >= 1024.0D) {
                interval = 1.0F / 15.0F;
            } else if (distSq >= 256.0D) {
                interval = 1.0F / 30.0F;
            }
        }

        float elapsed = timeSec - shanhaiscroll$lastAnimEvalSec;
        if (elapsed < interval) {
            TlmAdapter.INSTANCE.recordGeoAnimSkipped();
            return false;
        }

        shanhaiscroll$lastAnimEvalSec = (elapsed < interval * 2.0F)
                ? (shanhaiscroll$lastAnimEvalSec + interval)
                : timeSec;
        shanhaiscroll$lastAnimatedModel = this.currentModel;
        TlmAdapter.INSTANCE.recordGeoAnimEvaluated();
        return true;
    }
}
