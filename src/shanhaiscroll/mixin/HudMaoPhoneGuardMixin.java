package shanhaiscroll.mixin;

import com.dricetea.rfm.patch.Guard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;
import shanhaiscroll.hud.MaoPhoneHelper;

/**
 * Fast-paths MaoPhone camera HUD Guard hooks when no phone camera is active.
 */
@Mixin(value = Guard.class, remap = false)
public abstract class HudMaoPhoneGuardMixin {
    @Inject(method = "drawHudPre(Ljava/lang/Object;)V", at = @At("HEAD"), cancellable = true)
    private static void shanhaiscroll$skipInactivePre(Object evt, CallbackInfo ci) {
        if (HudAdapter.INSTANCE.isActive() && !MaoPhoneHelper.isCameraActive()) {
            HudAdapter.INSTANCE.recordMaoPhoneCameraSkip();
            ci.cancel();
        }
    }

    @Inject(method = "drawHudPost(Ljava/lang/Object;)V", at = @At("HEAD"), cancellable = true)
    private static void shanhaiscroll$skipInactivePost(Object evt, CallbackInfo ci) {
        if (HudAdapter.INSTANCE.isActive() && !MaoPhoneHelper.isCameraActive()) {
            HudAdapter.INSTANCE.recordMaoPhoneCameraSkip();
            ci.cancel();
        }
    }
}
