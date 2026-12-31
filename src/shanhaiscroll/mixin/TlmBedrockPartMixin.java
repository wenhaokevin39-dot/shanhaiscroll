package shanhaiscroll.mixin;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockPart;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tlm.CachedTlmBedrockPart;
import shanhaiscroll.tlm.TlmRenderPipeline;
import tangyuan.api.TangyuanMesh;

@Mixin(value = BedrockPart.class, priority = 500, remap = false)
public abstract class TlmBedrockPartMixin implements CachedTlmBedrockPart {
    @Unique
    private TangyuanMesh shanhaiscroll$mesh;
    @Unique
    private int shanhaiscroll$epoch;
    @Unique
    private int shanhaiscroll$cubeCount;

    @Override
    public TangyuanMesh shanhaiscroll$getMesh() {
        return shanhaiscroll$mesh;
    }

    @Override
    public int shanhaiscroll$getEpoch() {
        return shanhaiscroll$epoch;
    }

    @Override
    public int shanhaiscroll$getCubeCount() {
        return shanhaiscroll$cubeCount;
    }

    @Override
    public void shanhaiscroll$setMesh(TangyuanMesh mesh, int epoch, int cubeCount) {
        this.shanhaiscroll$mesh = mesh;
        this.shanhaiscroll$epoch = epoch;
        this.shanhaiscroll$cubeCount = cubeCount;
    }

    @Inject(
            method = "compile(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$compile(
            PoseStack.Pose pose,
            VertexConsumer buffer,
            int packedLight,
            int packedOverlay,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (TlmRenderPipeline.tryRenderBedrockPart((BedrockPart) (Object) this, pose, buffer, packedLight, packedOverlay, red, green, blue, alpha)) {
            ci.cancel();
        }
    }
}
