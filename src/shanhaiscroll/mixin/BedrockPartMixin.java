package shanhaiscroll.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tacz.guns.client.model.bedrock.BedrockPart;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.tacz.CachedBedrockPart;
import shanhaiscroll.tacz.TaczRenderPipeline;
import tangyuan.api.TangyuanMesh;

@Mixin(value = BedrockPart.class, priority = 500, remap = false)
public abstract class BedrockPartMixin implements CachedBedrockPart {
    @Unique
    private TangyuanMesh shanhaiscroll$cachedMesh;

    @Unique
    private int shanhaiscroll$cacheEpoch;

    @Override
    public TangyuanMesh shanhaiscroll$getCachedMesh() {
        return shanhaiscroll$cachedMesh;
    }

    @Override
    public int shanhaiscroll$getCacheEpoch() {
        return shanhaiscroll$cacheEpoch;
    }

    @Override
    public void shanhaiscroll$setCachedMesh(TangyuanMesh mesh, int epoch) {
        this.shanhaiscroll$cachedMesh = mesh;
        this.shanhaiscroll$cacheEpoch = epoch;
    }

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void shanhaiscroll$renderBedrockPart(
            PoseStack poseStack,
            ItemDisplayContext transformType,
            VertexConsumer consumer,
            int light,
            int overlay,
            float red,
            float green,
            float blue,
            float alpha,
            CallbackInfo ci
    ) {
        if (TaczRenderPipeline.tryRenderBedrockPart(
                (BedrockPart) (Object) this,
                poseStack,
                transformType,
                consumer,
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
