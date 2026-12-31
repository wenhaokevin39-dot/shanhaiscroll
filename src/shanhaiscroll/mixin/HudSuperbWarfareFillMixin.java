package shanhaiscroll.mixin;

import com.atsuishio.superbwarfare.client.RenderHelper;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;
import tangyuan.api.HudApi;

/**
 * Routes SuperbWarfare float-coordinate HUD fills through Tangyuan's 2D GPU batch pipeline.
 */
@Mixin(value = RenderHelper.class, remap = false)
public abstract class HudSuperbWarfareFillMixin {
    @Inject(
            method = "fill(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/renderer/RenderType;FFFFFI)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$batchFloatFill(
            GuiGraphics guiGraphics,
            RenderType renderType,
            float minX, float minY, float maxX, float maxY, float z,
            int color,
            CallbackInfo ci
    ) {
        if (HudAdapter.INSTANCE.isActive()
                && guiGraphics != null
                && HudApi.submitFillFloat(guiGraphics.m_280168_(), renderType, minX, minY, maxX, maxY, z, color)) {
            HudAdapter.INSTANCE.recordSbwFillBatched();
            ci.cancel();
        }
    }
}
