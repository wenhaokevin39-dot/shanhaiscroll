package shanhaiscroll.mixin;

import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.client.FTBChunksClient;
import dev.ftb.mods.ftbchunks.client.FTBChunksClientConfig;
import net.minecraft.client.Minecraft;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import shanhaiscroll.hud.HudAdapter;

/**
 * Skips FTBChunks minimap texture allocation/upload in renderHud when the minimap
 * is disabled or hidden, while still preserving dimension-change and 60s save checks.
 */
@Mixin(value = FTBChunksClient.class, remap = false)
public abstract class HudFtbChunksMixin {
    @Inject(
            method = "renderHud(Lnet/minecraft/client/gui/GuiGraphics;F)V",
            at = @At(
                    value = "FIELD",
                    target = "Ldev/ftb/mods/ftbchunks/client/FTBChunksClient;minimapTextureId:I",
                    opcode = Opcodes.GETFIELD,
                    ordinal = 0
            ),
            cancellable = true
    )
    private void shanhaiscroll$skipHiddenMinimap(CallbackInfo ci) {
        if (!HudAdapter.INSTANCE.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        if (!Boolean.TRUE.equals(FTBChunksClientConfig.MINIMAP_ENABLED.get())
                || Integer.valueOf(0).equals(FTBChunksClientConfig.MINIMAP_VISIBILITY.get())
                || (mc != null && mc.f_91074_ != null && !FTBChunksWorldConfig.shouldShowMinimap(mc.f_91074_))) {
            HudAdapter.INSTANCE.recordFtbChunksSkip();
            ci.cancel();
        }
    }
}
