package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.client.entity.IPreviewAnimatable;
import com.elfmcys.yesstevemodel.geckolib3.core.AnimatableEntity;
import com.elfmcys.yesstevemodel.geckolib3.core.util.RateLimiter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.ysm.YsmAdapter;

/**
 * Adds distance-adaptive animation refresh cadence for non-local-player OpenYSM entities
 * and thread-safe evaluation/skip telemetry on RateLimiter.request(float).
 */
@Mixin(value = AnimatableEntity.class, remap = false)
public abstract class YsmAnimatableEntityMixin {
    @Shadow
    @Final
    public Entity entity;

    @Shadow
    public boolean isFirstFrameAfterReset;

    @Inject(method = "getRefreshRate()I", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$adaptiveRefreshRate(CallbackInfoReturnable<Integer> cir) {
        if (!YsmAdapter.INSTANCE.isAnimOptActive()) {
            return;
        }
        if ((Object) this instanceof IPreviewAnimatable) {
            return;
        }
        Entity e = this.entity;
        if (e == null) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        LocalPlayer lp = (mc != null) ? mc.f_91074_ : null;
        if (lp == null || lp == e) {
            return;
        }
        if (!this.isFirstFrameAfterReset) {
            cir.setReturnValue(10);
            return;
        }
        if (e instanceof LivingEntity le && (le.f_20916_ > 0 || le.f_20911_)) {
            cir.setReturnValue(60);
            return;
        }
        double distSq = lp.m_20280_(e);
        if (distSq > 4096.0D) {
            cir.setReturnValue(10);
        } else if (distSq > 1024.0D) {
            cir.setReturnValue(20);
        } else if (distSq > 256.0D) {
            cir.setReturnValue(30);
        } else {
            cir.setReturnValue(60);
        }
    }

    @Redirect(
            method = "setCustomAnimations(Lcom/elfmcys/yesstevemodel/geckolib3/core/molang/context/AnimationContext;Lcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/geckolib3/core/util/RateLimiter;request(F)Z"
            )
    )
    private boolean shanhaiscroll$trackRateLimiter(RateLimiter limiter, float timeSec) {
        boolean triggered = limiter.request(timeSec);
        if (triggered) {
            YsmAdapter.INSTANCE.recordAnimEval();
        } else {
            YsmAdapter.INSTANCE.recordAnimSkip();
        }
        return triggered;
    }
}
