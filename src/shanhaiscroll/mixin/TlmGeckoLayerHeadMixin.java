package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBipedHead;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;

/**
 * Early-exits GeckoLayerMaidBipedHead when the head slot is empty.
 */
@Mixin(value = GeckoLayerMaidBipedHead.class, remap = false)
public abstract class TlmGeckoLayerHeadMixin {
    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Mob;FFFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$skipEmptyHead(
            PoseStack poseStack, MultiBufferSource buffer, int light, Mob entity,
            float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci
    ) {
        if (TlmAdapter.INSTANCE.isFrameEnabled()
                && TlmAdapter.INSTANCE.isAnimOptEnabled()
                && entity.m_6844_(EquipmentSlot.HEAD).m_41619_()) {
            TlmAdapter.INSTANCE.recordLayerSkip();
            ci.cancel();
        }
    }
}
