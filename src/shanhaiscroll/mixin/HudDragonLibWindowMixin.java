package shanhaiscroll.mixin;

import de.mrjulsen.mcdragonlib.client.gui.events.DLGuiStandardEvents;
import de.mrjulsen.mcdragonlib.client.gui.widgets.base.DLWindowManager;
import de.mrjulsen.mcdragonlib.client.util.DLGuiGraphics;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;

/**
 * Skips DragonLib DLWindowManager.render when no windows, management components,
 * input overlay components, or RenderEvent listeners are registered.
 */
@Mixin(value = DLWindowManager.class, remap = false)
public abstract class HudDragonLibWindowMixin {
    @Shadow
    @Final
    private ConcurrentLinkedDeque<?> windows;

    @Shadow
    @Final
    private PriorityQueue<?> managementComponents;

    @Shadow
    @Final
    private Queue<?> renderInputOverlayComponents;

    @Shadow
    @Final
    private Map<Class<?>, PriorityQueue<?>> eventListeners;

    @Inject(
            method = "render(Lde/mrjulsen/mcdragonlib/client/util/DLGuiGraphics;II)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$skipEmptyRender(DLGuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (HudAdapter.INSTANCE.isActive()
                && this.windows.isEmpty()
                && this.managementComponents.isEmpty()
                && this.renderInputOverlayComponents.isEmpty()) {
            PriorityQueue<?> q = this.eventListeners.get(DLGuiStandardEvents.RenderEvent.class);
            if (q == null || q.isEmpty()) {
                HudAdapter.INSTANCE.recordDragonLibSkip();
                ci.cancel();
            }
        }
    }
}
