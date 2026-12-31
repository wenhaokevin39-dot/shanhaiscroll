package shanhaiscroll.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.tacz.guns.client.model.IFunctionalRenderer;
import com.tacz.guns.client.model.bedrock.BedrockModel;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tacz.TaczRenderPipeline;

@Mixin(value = BedrockModel.class, priority = 500, remap = false)
public abstract class BedrockModelMixin {
    @Shadow
    @Final
    protected List<BedrockPart> shouldRender;

    @Shadow
    protected List<IFunctionalRenderer> delegateRenderers;

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;Lnet/minecraft/client/renderer/RenderType;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderBedrockModel(
            PoseStack poseStack,
            ItemDisplayContext transformType,
            RenderType renderType,
            int light,
            int overlay,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (TaczRenderPipeline.tryRenderBedrockModel(
                this.shouldRender,
                this.delegateRenderers,
                poseStack,
                transformType,
                renderType,
                light,
                overlay,
                red,
                green,
                blue,
                alpha
        )) {
            ci.cancel();
        }
    }
}
