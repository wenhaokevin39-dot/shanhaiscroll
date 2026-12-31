package shanhaiscroll.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.model.BedrockAttachmentModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tacz.TaczRenderPipeline;

/**
 * Fast-paths BedrockAttachmentModel.renderTempPart (scopeBodyPath / ocularRingPath)
 * through Tangyuan GPU pipeline, eliminating forced OculusCompat.endBatch flushes.
 */
@Mixin(value = BedrockAttachmentModel.class, priority = 500, remap = false)
public abstract class BedrockAttachmentModelMixin {
    @Inject(
            method = "renderTempPart(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/client/renderer/RenderType;IILjava/util/List;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderTempPart(
            PoseStack poseStack,
            ItemDisplayContext transformType,
            RenderType renderType,
            int light,
            int overlay,
            List<BedrockPart> path,
            CallbackInfo ci
    ) {
        if (TaczRenderPipeline.tryRenderTempPart(poseStack, transformType, renderType, light, overlay, path)) {
            ci.cancel();
        }
    }
}
