package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.animated.AnimatedGeoModel;
import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = AnimatedGeoModel.class, remap = false)
public interface TlmAnimatedGeoModelAccessor {
    @Accessor("geoModel")
    GeoModel shanhaiscroll$geoModel();
}
