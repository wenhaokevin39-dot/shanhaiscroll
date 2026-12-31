package shanhaiscroll.mixin;

import minecrafttransportsimulator.jsondefs.AJSONMultiModelProvider;
import minecrafttransportsimulator.jsondefs.JSONSubDefinition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import shanhaiscroll.mts.MtsFastPaths;

@Mixin(targets = "minecrafttransportsimulator.jsondefs.AJSONMultiModelProvider", remap = false)
public abstract class AJSONMultiModelProviderMixin {

    @Inject(method = "getTextureLocation(Lminecrafttransportsimulator/jsondefs/JSONSubDefinition;I)Ljava/lang/String;",
            at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$cachedTextureLocation(JSONSubDefinition subDefinition, int textureIndex,
                                                     CallbackInfoReturnable<String> cir) {
        String hit = MtsFastPaths.cachedTexture((AJSONMultiModelProvider) (Object) this, subDefinition, textureIndex);
        if (hit != null) {
            cir.setReturnValue(MtsFastPaths.NULL_TEXTURE.equals(hit) ? null : hit);
        }
    }

    @Inject(method = "getTextureLocation(Lminecrafttransportsimulator/jsondefs/JSONSubDefinition;I)Ljava/lang/String;",
            at = @At("RETURN"))
    private void shanhaiscroll$storeTextureLocation(JSONSubDefinition subDefinition, int textureIndex,
                                                    CallbackInfoReturnable<String> cir) {
        MtsFastPaths.storeTexture((AJSONMultiModelProvider) (Object) this, subDefinition, textureIndex, cir.getReturnValue());
    }
}
