package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBackItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Vanishable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;

/**
 * Early-exits GeckoLayerMaidBackItem when the maid has no Vanishable backpack show item.
 */
@Mixin(value = GeckoLayerMaidBackItem.class, remap = false)
public abstract class TlmGeckoLayerBackItemMixin {
    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Mob;FFFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$skipNonVanishableBackItem(
            PoseStack poseStack, MultiBufferSource buffer, int light, Mob entity,
            float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci
    ) {
        if (TlmAdapter.INSTANCE.isFrameEnabled() && TlmAdapter.INSTANCE.isAnimOptEnabled()) {
            IMaid m = IMaid.convert(entity);
            if (m == null || !(m.getBackpackShowItem().m_41720_() instanceof Vanishable)) {
                TlmAdapter.INSTANCE.recordLayerSkip();
                ci.cancel();
            }
        }
    }
}
