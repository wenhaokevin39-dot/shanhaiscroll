package shanhaiscroll.mixin;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBedrockModel;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedBoneDefinition;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunk;
import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.runtime.BakedModelInstance;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.sbm.CachedSbmModel;
import shanhaiscroll.sbm.SbmRenderPipeline;
import tangyuan.api.TangyuanRiggedMesh;

@Mixin(value = BakedBedrockModel.class, priority = 500, remap = false)
public abstract class SbmBakedBedrockModelMixin implements CachedSbmModel {
    @Shadow
    @Final
    private BakedBoneDefinition[] bones;

    @Shadow
    @Final
    private BakedGeometryChunk[] chunkByBone;

    @Shadow
    @Final
    private BakedGeometryChunk rootChunk;

    @Unique
    private TangyuanRiggedMesh shanhaiscroll$riggedQuadMesh;
    @Unique
    private int shanhaiscroll$riggedQuadEpoch;
    @Unique
    private TangyuanRiggedMesh shanhaiscroll$riggedVertexMesh;
    @Unique
    private int shanhaiscroll$riggedVertexEpoch;

    @Override
    public TangyuanRiggedMesh shanhaiscroll$getRiggedQuadMesh() {
        return shanhaiscroll$riggedQuadMesh;
    }

    @Override
    public int shanhaiscroll$getRiggedQuadEpoch() {
        return shanhaiscroll$riggedQuadEpoch;
    }

    @Override
    public void shanhaiscroll$setRiggedQuadMesh(TangyuanRiggedMesh mesh, int epoch) {
        this.shanhaiscroll$riggedQuadMesh = mesh;
        this.shanhaiscroll$riggedQuadEpoch = epoch;
    }

    @Override
    public TangyuanRiggedMesh shanhaiscroll$getRiggedVertexMesh() {
        return shanhaiscroll$riggedVertexMesh;
    }

    @Override
    public int shanhaiscroll$getRiggedVertexEpoch() {
        return shanhaiscroll$riggedVertexEpoch;
    }

    @Override
    public void shanhaiscroll$setRiggedVertexMesh(TangyuanRiggedMesh mesh, int epoch) {
        this.shanhaiscroll$riggedVertexMesh = mesh;
        this.shanhaiscroll$riggedVertexEpoch = epoch;
    }

    @Inject(
            method = "renderBoneTree(Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/runtime/BakedModelInstance;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFFZZ)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderBoneTree(
            BakedModelInstance instance,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            boolean renderQuads,
            boolean cullBackfaces,
            CallbackInfo ci
    ) {
        int status = SbmRenderPipeline.tryRenderRiggedModel(
                (BakedBedrockModel) (Object) this,
                this.bones,
                this.chunkByBone,
                this.rootChunk,
                instance,
                poseStack,
                consumer,
                packedLight,
                packedOverlay,
                red,
                green,
                blue,
                alpha,
                renderQuads
        );
        if (status == SbmRenderPipeline.RIGGED_HANDLED) {
            ci.cancel();
            return;
        }
        SbmRenderPipeline.pushFallbackSkip(status == SbmRenderPipeline.RIGGED_FALLBACK_SKIP_CHUNKS);
    }

    @Inject(
            method = "renderBoneTree(Lcom/github/mcmodderanchor/simplebedrockmodel/v2/common/model/runtime/BakedModelInstance;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFFZZ)V",
            at = @At("RETURN")
    )
    private void shanhaiscroll$renderBoneTreeEnd(
            BakedModelInstance instance,
            PoseStack poseStack,
            VertexConsumer consumer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            boolean renderQuads,
            boolean cullBackfaces,
            CallbackInfo ci
    ) {
        SbmRenderPipeline.popFallbackSkip();
    }
}
