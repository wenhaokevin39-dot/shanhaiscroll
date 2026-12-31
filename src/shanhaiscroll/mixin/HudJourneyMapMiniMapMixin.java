package shanhaiscroll.mixin;

import journeymap.client.properties.MiniMapProperties;
import journeymap.client.ui.minimap.DisplayVars;
import journeymap.client.ui.minimap.MiniMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.JourneyMapFboCache;

/**
 * Replays or captures JourneyMap's minimap through JourneyMapFboCache.
 */
@Mixin(value = MiniMap.class, remap = false)
public abstract class HudJourneyMapMiniMapMixin {
    @Shadow
    @Final
    private Minecraft mc;

    @Shadow
    private DisplayVars dv;

    @Shadow
    private MiniMapProperties miniMapProperties;

    @Shadow
    private boolean minimapDragging;

    @Shadow
    private long initTime;

    @Inject(method = "drawMap(Lnet/minecraft/client/gui/GuiGraphics;Z)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$fboCachedDrawMap(GuiGraphics gui, boolean preview, CallbackInfo ci) {
        if (JourneyMapFboCache.renderOrReplay(
                (MiniMap) (Object) this, gui, preview,
                this.mc, this.dv, this.miniMapProperties,
                this.minimapDragging, this.initTime)) {
            ci.cancel();
        }
    }
}
