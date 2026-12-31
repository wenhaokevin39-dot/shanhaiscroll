package shanhaiscroll.mixin;

import com.natamus.guiclock.forge.events.ForgeGUIEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;

/**
 * Restricts GuiClock's ForgeGUIEvent listener strictly to CHAT_PANEL overlay post.
 */
@Mixin(value = ForgeGUIEvent.class, remap = false)
public abstract class HudGuiClockEventMixin {
    @Inject(
            method = "renderOverlay(Lnet/minecraftforge/client/event/RenderGuiOverlayEvent$Post;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$skipNonChatOverlay(RenderGuiOverlayEvent.Post event, CallbackInfo ci) {
        if (!HudAdapter.INSTANCE.isActive()) {
            return;
        }
        if (event.getOverlay() == null || !VanillaGuiOverlay.CHAT_PANEL.id().equals(event.getOverlay().id())) {
            HudAdapter.INSTANCE.recordGuiClockEventSkip();
            ci.cancel();
        }
    }
}
