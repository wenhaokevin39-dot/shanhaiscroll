package shanhaiscroll.mixin;

import com.mojang.blaze3d.systems.RenderSystem;
import journeymap.client.render.RenderWrapper;
import org.lwjgl.opengl.GL11C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.JourneyMapFboCache;

/**
 * Ensures exact premultiplied-alpha accumulation inside JourneyMapFboCache's
 * offscreen FBO without affecting normal rendering.
 */
@Mixin(value = RenderWrapper.class, remap = false)
public abstract class HudJourneyMapRenderWrapperMixin {
    @Inject(method = "blendFunc(II)V", at = @At("HEAD"), cancellable = true)
    private static void shanhaiscroll$blendFuncPremul(int src, int dst, CallbackInfo ci) {
        if (!JourneyMapFboCache.isCapturing()) {
            return;
        }
        if (src == GL11C.GL_SRC_ALPHA && dst == GL11C.GL_ONE_MINUS_SRC_ALPHA) {
            RenderSystem.blendFuncSeparate(
                    GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA
            );
            ci.cancel();
        } else if (src == GL11C.GL_SRC_ALPHA && dst == GL11C.GL_ZERO) {
            RenderSystem.blendFuncSeparate(
                    GL11C.GL_SRC_ALPHA, GL11C.GL_ZERO,
                    GL11C.GL_ONE, GL11C.GL_ZERO
            );
            ci.cancel();
        }
    }

    @Inject(method = "blendFuncSeparate(IIII)V", at = @At("HEAD"), cancellable = true)
    private static void shanhaiscroll$blendFuncSepPremul(int srcRgb, int dstRgb, int srcA, int dstA, CallbackInfo ci) {
        if (JourneyMapFboCache.isCapturing()
                && srcRgb == GL11C.GL_SRC_ALPHA
                && dstRgb == GL11C.GL_ONE_MINUS_SRC_ALPHA
                && srcA == GL11C.GL_ONE
                && dstA == GL11C.GL_ZERO) {
            RenderSystem.blendFuncSeparate(
                    srcRgb, dstRgb,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA
            );
            ci.cancel();
        }
    }

    @Inject(method = "defaultBlendFunc()V", at = @At("HEAD"), cancellable = true)
    private static void shanhaiscroll$defaultBlendPremul(CallbackInfo ci) {
        if (JourneyMapFboCache.isCapturing()) {
            RenderSystem.blendFuncSeparate(
                    GL11C.GL_SRC_ALPHA, GL11C.GL_ONE_MINUS_SRC_ALPHA,
                    GL11C.GL_ONE, GL11C.GL_ONE_MINUS_SRC_ALPHA
            );
            ci.cancel();
        }
    }
}
