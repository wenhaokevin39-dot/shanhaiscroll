package shanhaiscroll.mixin;

import mcinterface1201.InterfaceRender;
import minecrafttransportsimulator.baseclasses.ColorRGB;
import minecrafttransportsimulator.baseclasses.Point3D;
import minecrafttransportsimulator.baseclasses.RotationMatrix;
import minecrafttransportsimulator.baseclasses.TransformationMatrix;
import minecrafttransportsimulator.rendering.RenderText;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.mts.MtsAdapter;
import shanhaiscroll.mts.MtsRenderPipeline;
import shanhaiscroll.mts.MtsTextCache;

@Mixin(targets = "minecrafttransportsimulator.rendering.RenderText$FontData", remap = false)
public abstract class MtsFontDataMixin {
    @Shadow
    @Final
    private static Point3D adjustmentOffset;

    @Shadow
    @Final
    private float charScale;

    @Shadow
    private float getStringWidth(String text) {
        throw new AssertionError();
    }

    @Inject(
            method = "renderText(Ljava/lang/String;Lminecrafttransportsimulator/baseclasses/TransformationMatrix;Lminecrafttransportsimulator/baseclasses/RotationMatrix;Lminecrafttransportsimulator/rendering/RenderText$TextAlignment;FZIZLminecrafttransportsimulator/baseclasses/ColorRGB;ZIZ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderTextHead(
            String text,
            TransformationMatrix transform,
            RotationMatrix rotation,
            RenderText.TextAlignment alignment,
            float scale,
            boolean autoScale,
            int wrapWidth,
            boolean renderScaled,
            ColorRGB color,
            boolean renderLit,
            int worldLightValue,
            boolean isGUI,
            CallbackInfo ci
    ) {
        if (!MtsAdapter.INSTANCE.canSubmit()
                || !MtsRenderPipeline.isInRenderCall()
                || isGUI
                || !MtsRenderPipeline.isRenderingModeZero()
                || InterfaceRender.projectionMatrix == null
                || InterfaceRender.matrixStack == null
                || color == null
                || alignment == null
                || transform == null
                || MtsTextCache.isCapturing()
                || !MtsTextCache.isCacheableText(text)) {
            return;
        }
        MtsTextCache.CachedTextEntry entry = MtsTextCache.lookup(
                this, text, alignment, scale, autoScale, wrapWidth, renderScaled, color);
        if (entry != null) {
            if (MtsTextCache.submitCached(entry, transform, rotation, renderLit, worldLightValue,
                    MtsRenderPipeline.currentRenderTypes())) {
                ci.cancel();
            }
            return;
        }
        String effText = (text.length() > 1000) ? text.substring(0, 1000) : text;
        float effScale = scale * this.charScale;
        if (autoScale && wrapWidth > 0) {
            float scaledWidth = effScale * this.getStringWidth(effText);
            if (scaledWidth > (float) wrapWidth) {
                double factor = (double) ((float) wrapWidth / scaledWidth);
                effScale = (float) ((double) effScale * factor);
            }
        }
        if (!renderScaled) {
            effScale /= 16.0F;
        }
        MtsTextCache.beginCapture(this, text, alignment, scale, autoScale, wrapWidth, renderScaled, color, effScale);
    }

    @Inject(
            method = "renderText(Ljava/lang/String;Lminecrafttransportsimulator/baseclasses/TransformationMatrix;Lminecrafttransportsimulator/baseclasses/RotationMatrix;Lminecrafttransportsimulator/rendering/RenderText$TextAlignment;FZIZLminecrafttransportsimulator/baseclasses/ColorRGB;ZIZ)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$renderTextReturn(CallbackInfo ci) {
        if (!MtsTextCache.isCapturingFor(this)) {
            return;
        }
        MtsTextCache.finishCapture(adjustmentOffset.x, adjustmentOffset.y, adjustmentOffset.z);
    }
}
