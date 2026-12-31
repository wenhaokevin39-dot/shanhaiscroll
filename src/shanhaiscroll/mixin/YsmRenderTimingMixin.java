package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.geckolib3.geo.GeoReplacedEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.ysm.YsmAdapter;
import tangyuan.api.TangyuanWorldContext;

/**
 * Zero-allocation timing breakdown for OpenYSM GeoReplacedEntityRenderer.renderEntityWithTexture.
 */
@Mixin(value = GeoReplacedEntityRenderer.class, remap = false)
public abstract class YsmRenderTimingMixin {
    @Unique
    private int shanhaiscroll$renderDepth;

    @Unique
    private long shanhaiscroll$renderStart;

    @Unique
    private long shanhaiscroll$animStart;

    @Unique
    private long shanhaiscroll$layerStart;

    @Inject(
            method = "renderEntityWithTexture(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lnet/minecraft/resources/ResourceLocation;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD")
    )
    private void shanhaiscroll$renderEnter(CallbackInfo ci) {
        if (shanhaiscroll$renderDepth == 0 && TangyuanWorldContext.isWorldActive()) {
            shanhaiscroll$renderStart = System.nanoTime();
        }
        shanhaiscroll$renderDepth++;
    }

    @Inject(
            method = "renderEntityWithTexture(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lnet/minecraft/resources/ResourceLocation;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$renderExit(CallbackInfo ci) {
        if (shanhaiscroll$renderDepth > 0) {
            shanhaiscroll$renderDepth--;
        }
        if (shanhaiscroll$renderDepth == 0 && shanhaiscroll$renderStart != 0L) {
            long start = shanhaiscroll$renderStart;
            shanhaiscroll$renderStart = 0L;
            YsmAdapter.INSTANCE.recordRender(System.nanoTime() - start);
        }
    }

    @Inject(
            method = "renderEntityWithTexture(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lnet/minecraft/resources/ResourceLocation;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;processAnimation(F)Lcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;",
                    shift = At.Shift.BEFORE
            )
    )
    private void shanhaiscroll$animBefore(CallbackInfo ci) {
        if (shanhaiscroll$renderDepth == 1 && TangyuanWorldContext.isWorldActive()) {
            shanhaiscroll$animStart = System.nanoTime();
        }
    }

    @Inject(
            method = "renderEntityWithTexture(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lnet/minecraft/resources/ResourceLocation;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;processAnimation(F)Lcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;",
                    shift = At.Shift.AFTER
            )
    )
    private void shanhaiscroll$animAfter(CallbackInfo ci) {
        if (shanhaiscroll$renderDepth == 1 && shanhaiscroll$animStart != 0L) {
            long start = shanhaiscroll$animStart;
            shanhaiscroll$animStart = 0L;
            YsmAdapter.INSTANCE.recordAnim(System.nanoTime() - start);
        }
    }

    @Inject(
            method = "renderEntityWithTexture(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lnet/minecraft/resources/ResourceLocation;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/geckolib3/geo/GeoReplacedEntityRenderer;render(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;Lcom/elfmcys/yesstevemodel/geckolib3/model/provider/data/EntityModelData;)V",
                    shift = At.Shift.BEFORE
            )
    )
    private void shanhaiscroll$layerBefore(CallbackInfo ci) {
        if (shanhaiscroll$renderDepth == 1 && TangyuanWorldContext.isWorldActive()) {
            shanhaiscroll$layerStart = System.nanoTime();
        }
    }

    @Inject(
            method = "renderEntityWithTexture(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;Lnet/minecraft/resources/ResourceLocation;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/geckolib3/geo/GeoReplacedEntityRenderer;render(Lcom/elfmcys/yesstevemodel/client/entity/LivingAnimatable;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILcom/elfmcys/yesstevemodel/geckolib3/core/event/predicate/AnimationEvent;Lcom/elfmcys/yesstevemodel/geckolib3/model/provider/data/EntityModelData;)V",
                    shift = At.Shift.AFTER
            )
    )
    private void shanhaiscroll$layerAfter(CallbackInfo ci) {
        if (shanhaiscroll$renderDepth == 1 && shanhaiscroll$layerStart != 0L) {
            long start = shanhaiscroll$layerStart;
            shanhaiscroll$layerStart = 0L;
            YsmAdapter.INSTANCE.recordLayer(System.nanoTime() - start);
        }
    }
}
