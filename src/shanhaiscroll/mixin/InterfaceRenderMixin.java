package shanhaiscroll.mixin;

import java.util.concurrent.ConcurrentHashMap;
import minecrafttransportsimulator.rendering.RenderableData;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.mts.MtsRenderPipeline;

@Mixin(targets = "mcinterface1201.InterfaceRender", remap = false)
public abstract class InterfaceRenderMixin {

    @Shadow
    @Final
    private static ConcurrentHashMap<String, RenderType> renderTypes;

    @Shadow
    private static boolean renderingGUI;

    @Inject(method = "renderVertices", at = @At("HEAD"), cancellable = true)
    private void shanhaiscroll$handleVertices(RenderableData data, boolean changedSinceLastRender, CallbackInfo ci) {
        if (MtsRenderPipeline.handleVertices(data, changedSinceLastRender, renderingGUI, renderTypes)) {
            ci.cancel();
        }
    }

    @Inject(method = "doRenderCall", at = @At("HEAD"))
    private static void shanhaiscroll$beginFrame(boolean blendingEnabled, float partialTicks, CallbackInfo ci) {
        MtsRenderPipeline.beginRenderCall(blendingEnabled, renderTypes);
    }

    @Inject(method = "doRenderCall", at = @At("RETURN"))
    private static void shanhaiscroll$flushFrame(boolean blendingEnabled, float partialTicks, CallbackInfo ci) {
        MtsRenderPipeline.endRenderCall(blendingEnabled);
    }
}
