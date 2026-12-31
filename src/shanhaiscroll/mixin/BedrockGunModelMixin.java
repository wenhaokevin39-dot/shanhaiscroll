package shanhaiscroll.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.api.item.attachment.AttachmentType;
import com.tacz.guns.client.model.BedrockGunModel;
import com.tacz.guns.client.model.bedrock.BedrockModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import com.tacz.guns.client.model.functional.AttachmentRender;
import com.tacz.guns.compat.ar.ARCompat;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tacz.TaczAdapter;
import shanhaiscroll.tacz.TaczRenderPipeline;

/**
 * Skips redundant third-person/world full-screen GL_STENCIL_BUFFER_BIT clear and stencil
 * setup in BedrockGunModel.render when Tangyuan GPU fast path is active.
 */
@Mixin(value = BedrockGunModel.class, priority = 500, remap = false)
public abstract class BedrockGunModelMixin {
    @Shadow
    @Final
    private EnumMap<AttachmentType, ItemStack> currentAttachmentItem;

    @Shadow
    protected List<BedrockPart> scopePosPath;

    @Shadow
    private ItemStack currentGunItem;

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/client/renderer/RenderType;II)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/tacz/guns/compat/ar/ARCompat;shouldAccelerate()Z"
            ),
            cancellable = true
    )
    private void shanhaiscroll$skipThirdPersonStencil(
            PoseStack poseStack,
            ItemStack gunItem,
            ItemDisplayContext transformType,
            RenderType renderType,
            int light,
            int overlay,
            CallbackInfo ci
    ) {
        if (!TaczRenderPipeline.shouldFastPathThirdPersonGun(transformType) || ARCompat.shouldAccelerate()) {
            return;
        }
        if (this.scopePosPath != null) {
            ItemStack scopeItem = this.currentAttachmentItem.get(AttachmentType.SCOPE);
            if (scopeItem != null && !scopeItem.m_41619_()) {
                poseStack.m_85836_();
                try {
                    for (int i = 0, n = this.scopePosPath.size(); i < n; i++) {
                        BedrockPart part = this.scopePosPath.get(i);
                        if (part != null) {
                            part.translateAndRotateAndScale(poseStack);
                        }
                    }
                    AttachmentRender.renderAttachment(scopeItem, this.currentGunItem, poseStack, transformType, light, overlay);
                } finally {
                    poseStack.m_85849_();
                }
            }
        }
        ((BedrockModel) (Object) this).render(poseStack, transformType, renderType, light, overlay);
        TaczAdapter.INSTANCE.recordStencilSkip();
        ci.cancel();
    }
}
