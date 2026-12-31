package shanhaiscroll.mixin;

import com.possible_triangle.create_jetpack.client.ControlsDisplay;
import com.possible_triangle.flightlib.api.IFlightApi;
import com.possible_triangle.flightlib.api.IJetpack;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shanhaiscroll.hud.JetpackCache;

/**
 * Caches CreateJetpack's IFlightApi.findJetpack(entity) per LocalPlayer tick.
 */
@Mixin(value = ControlsDisplay.class, remap = false)
public abstract class HudCreateJetpackMixin {
    @Redirect(
            method = "render(Lnet/minecraftforge/client/gui/overlay/ForgeGui;Lnet/minecraft/client/gui/GuiGraphics;FII)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/possible_triangle/flightlib/api/IFlightApi;findJetpack(Lnet/minecraft/world/entity/LivingEntity;)Lcom/possible_triangle/flightlib/api/IJetpack$Context;"
            )
    )
    private IJetpack.Context shanhaiscroll$findJetpackCached(IFlightApi api, LivingEntity entity) {
        return JetpackCache.findJetpackCached(api, entity);
    }
}
