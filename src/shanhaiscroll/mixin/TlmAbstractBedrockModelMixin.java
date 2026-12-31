package shanhaiscroll.mixin;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.AbstractBedrockEntityModel;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.CachedTlmBedrockModel;
import shanhaiscroll.tlm.TlmRenderPipeline;
import tangyuan.api.TangyuanRiggedMesh;

@Mixin(value = AbstractBedrockEntityModel.class, priority = 500, remap = false)
public abstract class TlmAbstractBedrockModelMixin implements CachedTlmBedrockModel {
    @Shadow
    @Final
    protected List<BedrockPart> shouldRender;

    @Unique
    private TangyuanRiggedMesh shanhaiscroll$riggedMesh;
    @Unique
    private int shanhaiscroll$riggedEpoch;
    @Unique
    private int shanhaiscroll$partCount;

    @Override
    public TangyuanRiggedMesh shanhaiscroll$getRiggedMesh() {
        return shanhaiscroll$riggedMesh;
    }

    @Override
    public int shanhaiscroll$getRiggedEpoch() {
        return shanhaiscroll$riggedEpoch;
    }

    @Override
    public int shanhaiscroll$getPartCount() {
        return shanhaiscroll$partCount;
    }

    @Override
    public void shanhaiscroll$setRiggedMesh(TangyuanRiggedMesh mesh, int epoch, int partCount) {
        this.shanhaiscroll$riggedMesh = mesh;
        this.shanhaiscroll$riggedEpoch = epoch;
        this.shanhaiscroll$partCount = partCount;
    }

    @Inject(
            method = "m_7695_(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderToBuffer(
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
        if (TlmRenderPipeline.tryRenderRiggedBedrockModel(
                (AbstractBedrockEntityModel<?>) (Object) this,
                this.shouldRender,
                poseStack,
                consumer,
                packedLight,
                packedOverlay,
                1.0F, 1.0F, 1.0F, 1.0F
        )) {
            ci.cancel();
        }
    }
}
