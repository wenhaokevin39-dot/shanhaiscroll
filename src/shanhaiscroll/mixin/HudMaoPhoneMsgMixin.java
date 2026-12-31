package shanhaiscroll.mixin;

import com.dricetea.rfm.az.c;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;

/**
 * Skips MaoPhone's offscreen message toast rendering after its timer updates
 * when both toasts are inactive (st <= 0 && su <= 0).
 */
@Mixin(value = c.class, remap = false)
public abstract class HudMaoPhoneMsgMixin {
    @Shadow
    public int st;

    @Shadow
    public int su;

    @Inject(
            method = "a(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/gui/GuiGraphics;FII)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/mojang/blaze3d/systems/RenderSystem;enableBlend()V",
                    shift = At.Shift.BEFORE
            ),
            cancellable = true
    )
    private void shanhaiscroll$skipOffscreenToasts(CallbackInfo ci) {
        if (HudAdapter.INSTANCE.isActive() && this.st <= 0 && this.su <= 0) {
            HudAdapter.INSTANCE.recordMaoPhoneMsgSkip();
            ci.cancel();
        }
    }
}
