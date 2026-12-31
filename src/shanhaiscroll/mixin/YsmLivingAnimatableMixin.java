package shanhaiscroll.mixin;

import com.elfmcys.yesstevemodel.client.entity.LivingAnimatable;
import java.util.Objects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.ysm.YsmAdapter;
import tangyuan.api.TangyuanEngine;

/**
 * Makes LivingAnimatable.initModelWithTexture idempotent when the exact model/texture
 * is already initialized and ready.
 */
@Mixin(value = LivingAnimatable.class, remap = false)
public abstract class YsmLivingAnimatableMixin {

    @Inject(method = "initModelWithTexture(Ljava/lang/String;Ljava/lang/String;)V", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$skipRedundantInit(String modelId, String texture, CallbackInfo ci) {
        if (!YsmAdapter.INSTANCE.isEnabled() || YsmAdapter.INSTANCE.isLatched() || !TangyuanEngine.isEngineEnabled()) {
            return;
        }
        LivingAnimatable<?> self = (LivingAnimatable<?>) (Object) this;
        if (self.isModelInitialized()
                && self.isModelReady()
                && self.getModelAssembly() != null
                && Objects.equals(self.getModelId(), modelId)
                && Objects.equals(self.currentTextureName, texture)) {
            YsmAdapter.INSTANCE.recordModelInitSkip();
            ci.cancel();
        }
    }
}
