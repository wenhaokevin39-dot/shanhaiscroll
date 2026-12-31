package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.animation.script.GlWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmJsAnimCache;

/**
 * Tracks GlWrapper matrix mutations so TlmJsAnimCache permanently blacklists
 * any BedrockModel whose JS animation script writes directly to the PoseStack.
 */
@Mixin(value = GlWrapper.class, remap = false)
public abstract class TlmGlWrapperTrackerMixin {
    @Inject(method = "translate(DDD)V", at = @At("HEAD"))
    private static void shanhaiscroll$trackTranslate(CallbackInfo ci) {
        TlmJsAnimCache.markGlWrapperMutated();
    }

    @Inject(method = "rotate(DDDD)V", at = @At("HEAD"))
    private static void shanhaiscroll$trackRotate(CallbackInfo ci) {
        TlmJsAnimCache.markGlWrapperMutated();
    }

    @Inject(method = "scale(DDD)V", at = @At("HEAD"))
    private static void shanhaiscroll$trackScale(CallbackInfo ci) {
        TlmJsAnimCache.markGlWrapperMutated();
    }

    @Inject(method = "pushMatrix()V", at = @At("HEAD"))
    private static void shanhaiscroll$trackPush(CallbackInfo ci) {
        TlmJsAnimCache.markGlWrapperMutated();
    }

    @Inject(method = "popMatrix()V", at = @At("HEAD"))
    private static void shanhaiscroll$trackPop(CallbackInfo ci) {
        TlmJsAnimCache.markGlWrapperMutated();
    }
}
