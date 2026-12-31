package shanhaiscroll.mixin;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunk;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunkRenderer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.sbm.SbmRenderPipeline;

@Mixin(value = BakedGeometryChunkRenderer.class, priority = 500, remap = false)
public abstract class SbmBakedGeometryChunkRendererMixin {
    @Inject(
            method = "renderQuadChunk(Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakedGeometryChunk;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFFZ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderQuadChunk(
            BakedGeometryChunk chunk,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            boolean cullBackfaces,
            CallbackInfo ci
    ) {
        if (SbmRenderPipeline.tryRenderQuads(chunk, poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha)) {
            ci.cancel();
        }
    }

    @Inject(
            method = "renderVertexChunk(Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/baked/BakedGeometryChunk;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderVertexChunk(
            BakedGeometryChunk chunk,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (SbmRenderPipeline.tryRenderVertices(chunk, poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha)) {
            ci.cancel();
        }
    }
}
