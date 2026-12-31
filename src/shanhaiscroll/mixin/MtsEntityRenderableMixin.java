package shanhaiscroll.mixin;

import minecrafttransportsimulator.baseclasses.BoundingBox;
import minecrafttransportsimulator.entities.components.AEntityC_Renderable;
import minecrafttransportsimulator.entities.components.AEntityE_Interactable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.mts.MtsAdapter;
import tangyuan.api.TangyuanWorldContext;

/**
 * Off-screen world frustum culling for MTS renderable entities with a generous
 * +8 block safety margin on every axis and preserved audio updates.
 */
@Mixin(value = AEntityC_Renderable.class, remap = false)
public abstract class MtsEntityRenderableMixin {
    @Inject(method = "render(ZF)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$frustumCull(boolean blendingEnabled, float partialTick, CallbackInfo ci) {
        if (!MtsAdapter.INSTANCE.isEnabled() || TangyuanWorldContext.isShadowPass() || !TangyuanWorldContext.hasWorldFrustum()) {
            return;
        }
        AEntityC_Renderable self = (AEntityC_Renderable) (Object) this;
        if (self.rider != null || self.activeCamera != null) {
            return;
        }

        double cx, cy, cz, rx, ry, rz;
        if (self instanceof AEntityE_Interactable ie
                && ie.encompassingBox != null
                && ie.encompassingBox.globalCenter != null) {
            BoundingBox b = ie.encompassingBox;
            cx = b.globalCenter.x;
            cy = b.globalCenter.y;
            cz = b.globalCenter.z;
            rx = Math.max(1.5, b.widthRadius) + 2.0;
            ry = Math.max(1.5, b.heightRadius) + 2.0;
            rz = Math.max(1.5, b.depthRadius) + 2.0;
        } else if (self.boundingBox != null && self.boundingBox.globalCenter != null) {
            BoundingBox b = self.boundingBox;
            cx = b.globalCenter.x;
            cy = b.globalCenter.y;
            cz = b.globalCenter.z;
            rx = Math.max(1.5, b.widthRadius) + 3.0;
            ry = Math.max(1.5, b.heightRadius) + 3.0;
            rz = Math.max(1.5, b.depthRadius) + 3.0;
        } else if (self.position != null) {
            cx = self.position.x;
            cy = self.position.y;
            cz = self.position.z;
            rx = 12.0;
            ry = 12.0;
            rz = 12.0;
        } else {
            return;
        }

        if (!TangyuanWorldContext.isWorldBoxVisible(cx - rx, cy - ry, cz - rz, cx + rx, cy + ry, cz + rz)) {
            if (!blendingEnabled) {
                self.updateSounds(partialTick);
            }
            MtsAdapter.INSTANCE.recordFrustumCulled();
            ci.cancel();
        }
    }
}
