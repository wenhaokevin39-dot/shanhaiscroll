package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.compat.sodium.SodiumCompat;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.IGeoRenderer;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.util.EModelRenderCycle;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.util.IRenderCycle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.TlmRenderPipeline;

@Mixin(value = IGeoRenderer.class, priority = 500, remap = false)
public interface TlmIGeoRendererMixin {
    @Shadow
    void setCurrentModelRenderCycle(IRenderCycle cycle);

    @Inject(
            method = "render(Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/geo/animated/AnimatedGeoModel;Ljava/lang/Object;FLnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/geo/animated/AnimatedGeoModel;topLevelBones()Ljava/util/List;",
                    shift = At.Shift.BEFORE
            ),
            cancellable = true
    )
    private void shanhaiscroll$renderRiggedModel(
            AnimatedGeoModel model,
            Object animatable,
            float partialTicks,
            RenderType renderType,
            PoseStack poseStack,
            MultiBufferSource rtb,
            VertexConsumer bufferIn,
            int packedLightIn,
            int packedOverlayIn,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (TlmRenderPipeline.tryRenderRiggedGeoModel(
                model, renderType, poseStack, rtb, bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha)) {
            this.setCurrentModelRenderCycle(EModelRenderCycle.REPEATED);
            ci.cancel();
        }
    }

    @Inject(
            method = "renderCubesOfBone(Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/geo/animated/AnimatedGeoBone;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderCubesOfBone(
            AnimatedGeoBone bone,
            PoseStack poseStack,
            VertexConsumer bufferIn,
            int packedLightIn,
            int packedOverlayIn,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (!SodiumCompat.isSodiumInstalled()
                && TlmRenderPipeline.tryRenderGeoBone(bone, poseStack, bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha)) {
            ci.cancel();
        }
    }
}
