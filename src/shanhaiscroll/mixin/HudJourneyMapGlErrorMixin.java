package shanhaiscroll.mixin;

import journeymap.client.render.map.GridRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;

/**
 * Skips JourneyMap's per-frame glGetError() driver pipeline syncs.
 */
@Mixin(value = GridRenderer.class, remap = false)
public abstract class HudJourneyMapGlErrorMixin {
    @Inject(method = "clearGlErrors(Z)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$skipClearGlErrors(boolean log, CallbackInfo ci) {
        if (HudAdapter.INSTANCE.isActive()) {
            HudAdapter.INSTANCE.recordJmGlErrorSkip();
            ci.cancel();
        }
    }
}
