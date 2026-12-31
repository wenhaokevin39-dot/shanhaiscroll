package shanhaiscroll.mixin;

import journeymap.client.render.draw.DrawUtil;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.JourneyMapFboCache;

/**
 * Remaps JourneyMap DrawUtil.sizeDisplay ortho projection into the tight offscreen FBO
 * while capturing, and skips the redundant restoring sizeDisplay call.
 */
@Mixin(value = DrawUtil.class, remap = false)
public abstract class HudJourneyMapDrawUtilMixin {
    @Inject(
            method = "sizeDisplay(Lcom/mojang/blaze3d/vertex/PoseStack;DD)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$skipRestoreSizeDisplay(CallbackInfo ci) {
        if (JourneyMapFboCache.isCapturing() && JourneyMapFboCache.isSecondSizeDisplay()) {
            ci.cancel();
        }
    }

    @Redirect(
            method = "sizeDisplay(Lcom/mojang/blaze3d/vertex/PoseStack;DD)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Matrix4f;setOrtho(FFFFFF)Lorg/joml/Matrix4f;"
            )
    )
    private static Matrix4f shanhaiscroll$captureOrtho(
            Matrix4f mat,
            float left, float right, float bottom, float top, float zNear, float zFar
    ) {
        if (JourneyMapFboCache.isCapturing()) {
            return JourneyMapFboCache.applyCaptureOrtho(mat, left, right, bottom, top, zNear, zFar);
        }
        return mat.setOrtho(left, right, bottom, top, zNear, zFar);
    }
}
