package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.event.predicate.AnimationEvent;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.molang.context.AnimationContext;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.core.processor.AnimationProcessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.tlm.TlmAdapter;
import tangyuan.api.TangyuanWorldContext;

@Mixin(value = AnimationProcessor.class, remap = false)
public abstract class TlmGeoAnimTimingMixin {
    @Unique
    private long shanhaiscroll$geoAnimStart;

    @Inject(
            method = "tickAnimation(DLcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/event/predicate/AnimationEvent;Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/molang/context/AnimationContext;)Z",
            at = @At("HEAD")
    )
    private void shanhaiscroll$geoAnimBegin(double seekTime, AnimationEvent<?> event, AnimationContext<?> context,
                                            CallbackInfoReturnable<Boolean> cir) {
        shanhaiscroll$geoAnimStart = TangyuanWorldContext.isWorldActive() ? System.nanoTime() : 0L;
    }

    @Inject(
            method = "tickAnimation(DLcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/event/predicate/AnimationEvent;Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/core/molang/context/AnimationContext;)Z",
            at = @At("RETURN")
    )
    private void shanhaiscroll$geoAnimEnd(double seekTime, AnimationEvent<?> event, AnimationContext<?> context,
                                          CallbackInfoReturnable<Boolean> cir) {
        long start = shanhaiscroll$geoAnimStart;
        if (start != 0L) {
            shanhaiscroll$geoAnimStart = 0L;
            TlmAdapter.INSTANCE.recordGeoAnim(System.nanoTime() - start);
        }
    }
}
