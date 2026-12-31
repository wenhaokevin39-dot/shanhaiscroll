package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.geckolib3.geo.render.built.GeoModel;
import java.nio.ByteBuffer;
import org.lwjgl.opengl.GL15;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import rip.ysm.gpu.BoneSkinShader;
import rip.ysm.gpu.GpuRenderPath;
import shanhaiscroll.ysm.YsmAdapter;
import tangyuan.api.TangyuanWorldContext;

/**
 * Optimizes OpenYSM GpuRenderPath:
 * - Orphans bone SSBO via GL15.glBufferData(..., GL_STREAM_DRAW) to avoid GPU pipeline stalls.
 * - Skips synchronized BoneSkinShader.ensureCompiled() once compiled this session.
 * - Tracks 2-pass translucent draw frequency.
 */
@Mixin(value = GpuRenderPath.class, remap = false)
public abstract class YsmGpuRenderPathMixin {

    @Redirect(
            method = "tryRender(Lcom/elfmcys/yesstevemodel/geckolib3/geo/render/built/GeoModel;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;[F[FIIIIFFFFLnet/minecraft/resources/ResourceLocation;)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/lwjgl/opengl/GL15;glBufferSubData(IJLjava/nio/ByteBuffer;)V"
            )
    )
    private static void shanhaiscroll$uploadBoneSsbo(int target, long offset, ByteBuffer data) {
        if (YsmAdapter.INSTANCE.isFrameEnabled()) {
            GL15.glBufferData(target, data, GL15.GL_STREAM_DRAW);
            YsmAdapter.INSTANCE.recordSsboOrphan();
        } else {
            GL15.glBufferSubData(target, offset, data);
        }
    }

    @Redirect(
            method = "tryRender(Lcom/elfmcys/yesstevemodel/geckolib3/geo/render/built/GeoModel;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;[F[FIIIIFFFFLnet/minecraft/resources/ResourceLocation;)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Lrip/ysm/gpu/BoneSkinShader;ensureCompiled()Z"
            )
    )
    private static boolean shanhaiscroll$ensureCompiled() {
        if (YsmAdapter.INSTANCE.isFrameEnabled() && YsmAdapter.INSTANCE.isCachedShaderCompiled()) {
            return true;
        }
        return BoneSkinShader.ensureCompiled();
    }

    @Redirect(
            method = "tryRender(Lcom/elfmcys/yesstevemodel/geckolib3/geo/render/built/GeoModel;Lcom/mojang/blaze3d/vertex/PoseStack$Pose;[F[FIIIIFFFFLnet/minecraft/resources/ResourceLocation;)Z",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/elfmcys/yesstevemodel/geckolib3/geo/render/built/GeoModel;isTranslucentTexture(I)Z"
            )
    )
    private static boolean shanhaiscroll$trackTranslucent(GeoModel model, int texIdx) {
        boolean trans = model.isTranslucentTexture(texIdx);
        if (trans && TangyuanWorldContext.isWorldActive()) {
            YsmAdapter.INSTANCE.recordTranslucent2Pass();
        }
        return trans;
    }
}
