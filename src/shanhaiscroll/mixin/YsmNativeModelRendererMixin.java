package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.geckolib3.geo.NativeModelRenderer;
import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import rip.ysm.gpu.GpuRenderPath;
import shanhaiscroll.ysm.YsmAdapter;
import shanhaiscroll.ysm.YsmGpuBatcher;
import tangyuan.api.TangyuanWorldContext;

/**
 * Routes OpenYSM NativeModelRenderer.renderMesh into YsmGpuBatcher (flushed once per frame
 * at FlushStage.OPAQUE), falling back to immediate GpuRenderPath.tryRender when batching
 * is unavailable (e.g. post-opaque layers or preview rendering).
 */
@Mixin(value = NativeModelRenderer.class, remap = false)
public abstract class YsmNativeModelRendererMixin {
    @Unique
    private static long shanhaiscroll$meshStart;

    @Inject(
            method = "renderMesh(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/elfmcys/yesstevemodel/geckolib3/geo/render/built/GeoModel;[F[FIIIIFFFFLnet/minecraft/resources/ResourceLocation;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private static void shanhaiscroll$renderMeshHead(
            VertexConsumer buffer,
            PoseStack.Pose pose,
            GeoModel model,
            float[] matrixData,
            float[] absPivotData,
            int texIndex,
            int partMask,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            ResourceLocation tex,
            CallbackInfo ci
    ) {
        long start = TangyuanWorldContext.isWorldActive() ? System.nanoTime() : 0L;
        shanhaiscroll$meshStart = start;
        if (YsmAdapter.INSTANCE.canBatchGpu(model, tex)
                && YsmGpuBatcher.enqueue(
                        model, pose, matrixData, absPivotData,
                        texIndex, partMask, packedLight, packedOverlay,
                        red, green, blue, alpha, tex
                )) {
            YsmAdapter.INSTANCE.recordFastDispatchHit();
            if (start != 0L) {
                shanhaiscroll$meshStart = 0L;
                YsmAdapter.INSTANCE.recordGpuMesh(System.nanoTime() - start);
            }
            ci.cancel();
            return;
        }
        if (YsmAdapter.INSTANCE.canFastDispatchGpu(model, tex)) {
            if (GpuRenderPath.tryRender(
                    model, pose, matrixData, absPivotData,
                    texIndex, partMask, packedLight, packedOverlay,
                    red, green, blue, alpha, tex
            )) {
                YsmAdapter.INSTANCE.recordFastDispatchHit();
                if (start != 0L) {
                    shanhaiscroll$meshStart = 0L;
                    YsmAdapter.INSTANCE.recordGpuMesh(System.nanoTime() - start);
                }
                ci.cancel();
            }
        }
    }

    @Inject(
            method = "renderMesh(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/elfmcys/yesstevemodel/geckolib3/geo/render/built/GeoModel;[F[FIIIIFFFFLnet/minecraft/resources/ResourceLocation;)V",
            at = @At("RETURN")
    )
    private static void shanhaiscroll$renderMeshReturn(CallbackInfo ci) {
        long start = shanhaiscroll$meshStart;
        if (start != 0L) {
            shanhaiscroll$meshStart = 0L;
            YsmAdapter.INSTANCE.recordGpuMesh(System.nanoTime() - start);
        }
    }
}
