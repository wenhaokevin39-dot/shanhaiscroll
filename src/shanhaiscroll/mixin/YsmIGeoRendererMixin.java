package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.geckolib3.core.AnimatableEntity;
import com.elfmcys.yesstevemodel.geckolib3.geo.IGeoRenderer;
import com.elfmcys.yesstevemodel.geckolib3.geo.NativeModelRenderer;
import com.elfmcys.yesstevemodel.geckolib3.geo.animated.AnimatedGeoModel;
import com.elfmcys.yesstevemodel.geckolib3.util.EModelRenderCycle;
import com.elfmcys.yesstevemodel.geckolib3.util.IRenderCycle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.ysm.YsmAdapter;

/**
 * Bypasses rtb.getBuffer(renderType) in OpenYSM IGeoRenderer.renderWithBoneAndRenderType
 * when GPU fast path is active, eliminating forced MultiBufferSource.BufferSource flushes
 * on every YSM entity.
 */
@Mixin(value = IGeoRenderer.class, remap = false)
public interface YsmIGeoRendererMixin {
    @Shadow
    void setCurrentModelRenderCycle(IRenderCycle cycle);

    @Inject(
            method = "renderWithBoneAndRenderType(Lcom/elfmcys/yesstevemodel/geckolib3/geo/animated/AnimatedGeoModel;Lcom/elfmcys/yesstevemodel/geckolib3/core/AnimatableEntity;FLnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$bypassVertexConsumer(
            AnimatedGeoModel model,
            AnimatableEntity<?> animatable,
            float partialTicks,
            RenderType renderType,
            PoseStack poseStack,
            MultiBufferSource rtb,
            int texIndex,
            VertexConsumer bufferIn,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (bufferIn == null && YsmAdapter.INSTANCE.canBypassVertexConsumer(model, animatable)) {
            YsmAdapter.INSTANCE.recordBufSkip();
            animatable.resetAnimationState();
            ResourceLocation tex = animatable.getTextureLocation();
            NativeModelRenderer.renderMesh(
                    null,
                    poseStack.m_85850_(),
                    model.getGeoModel(),
                    model.getMatrixData(),
                    model.getAbsPivotData(),
                    texIndex,
                    0,
                    packedLight,
                    packedOverlay,
                    red,
                    green,
                    blue,
                    alpha,
                    tex
            );
            this.setCurrentModelRenderCycle(EModelRenderCycle.REPEATED);
            ci.cancel();
        }
    }
}
