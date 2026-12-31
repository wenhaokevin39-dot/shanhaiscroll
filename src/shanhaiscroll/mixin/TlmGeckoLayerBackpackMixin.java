package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.api.entity.IMaid;
import com.github.tartaricacid.touhoulittlemaid.client.renderer.entity.geckolayer.GeckoLayerMaidBackpack;
import com.github.tartaricacid.touhoulittlemaid.entity.backpack.BackpackManager;
import com.github.tartaricacid.touhoulittlemaid.entity.passive.EntityMaid;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmAdapter;

/**
 * Early-exits GeckoLayerMaidBackpack when backpack rendering is disabled or empty.
 */
@Mixin(value = GeckoLayerMaidBackpack.class, remap = false)
public abstract class TlmGeckoLayerBackpackMixin {
    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/Mob;FFFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$skipEmptyBackpack(
            PoseStack poseStack, MultiBufferSource buffer, int light, Mob entity,
            float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
            float netHeadYaw, float headPitch, CallbackInfo ci
    ) {
        if (TlmAdapter.INSTANCE.isFrameEnabled() && TlmAdapter.INSTANCE.isAnimOptEnabled()) {
            EntityMaid m = IMaid.convertToMaid(entity);
            if (m == null
                    || !m.getConfigManager().isShowBackpack()
                    || m.getMaidBackpackType() == BackpackManager.getEmptyBackpack()) {
                TlmAdapter.INSTANCE.recordLayerSkip();
                ci.cancel();
            }
        }
    }
}
