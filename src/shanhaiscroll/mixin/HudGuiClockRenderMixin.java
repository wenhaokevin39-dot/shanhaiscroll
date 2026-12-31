package shanhaiscroll.mixin;

import com.natamus.guiclock_common_forge.config.ConfigHandler;
import com.natamus.guiclock_common_forge.events.GUIEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;

/**
 * Exits GuiClock's GUIEvent.renderOverlay early when config requires a clock in
 * inventory and the player does not have one, avoiding PoseStack push leak,
 * clock slot scanning, and StringFunctions.getPCLocalTime().
 */
@Mixin(value = GUIEvent.class, remap = false)
public abstract class HudGuiClockRenderMixin {
    @Inject(
            method = "renderOverlay(Lnet/minecraft/client/gui/GuiGraphics;F)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$skipWithoutClock(GuiGraphics gui, float partialTick, CallbackInfo ci) {
        if (!HudAdapter.INSTANCE.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        LocalPlayer player = (mc != null) ? mc.f_91074_ : null;
        if (player == null) {
            return;
        }
        boolean needGame = ConfigHandler.mustHaveClockInInventoryForGameTime;
        boolean needReal = ConfigHandler.mustHaveClockInInventoryForRealTime;
        boolean requiresClock;
        if (ConfigHandler.showOnlyMinecraftClockIcon) {
            requiresClock = needGame;
        } else if (ConfigHandler.showBothTimes) {
            requiresClock = needGame && needReal;
        } else if (ConfigHandler.showRealTime) {
            requiresClock = needReal;
        } else {
            requiresClock = needGame;
        }
        if (requiresClock && !HudAdapter.INSTANCE.playerHasClock(player)) {
            HudAdapter.INSTANCE.recordGuiClockEarlySkip();
            ci.cancel();
        }
    }
}
