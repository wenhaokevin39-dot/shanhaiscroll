package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.compat.sodium.SodiumCompat;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoBone;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.tlm.TlmRenderPipeline;

@Mixin(value = SodiumCompat.class, priority = 500, remap = false)
public abstract class TlmSodiumCompatMixin {
    @Inject(
            method = "sodiumRenderCubesOfBone(Lcom/github/tartaricacid/touhoulittlemaid/geckolib3/geo/animated/AnimatedGeoBone;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)Z",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$sodiumRenderCubesOfBone(
            AnimatedGeoBone bone,
            PoseStack poseStack,
            VertexConsumer bufferIn,
            int packedLightIn,
            int packedOverlayIn,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (TlmRenderPipeline.tryRenderGeoBone(bone, poseStack, bufferIn, packedLightIn, packedOverlayIn, red, green, blue, alpha)) {
            cir.setReturnValue(true);
        }
    }
}
