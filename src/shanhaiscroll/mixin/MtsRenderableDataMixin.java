package shanhaiscroll.mixin;

import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.mts.MtsRenderableDataCache;

@Mixin(targets = "minecrafttransportsimulator.rendering.RenderableData", remap = false)
public abstract class MtsRenderableDataMixin implements MtsRenderableDataCache {
    @Unique
    private long shanhaiscroll$rtGen;
    @Unique
    private String shanhaiscroll$rtTexture;
    @Unique
    private boolean shanhaiscroll$rtTranslucent;
    @Unique
    private Object shanhaiscroll$rtLighting;
    @Unique
    private boolean shanhaiscroll$rtBright;
    @Unique
    private RenderType shanhaiscroll$rtCached;

    @Override
    public RenderType shanhaiscroll$getCachedRenderType(long expectedGen, String texture, boolean translucent,
                                                        Object lightingMode, boolean brightBlending) {
        if (shanhaiscroll$rtCached != null
                && shanhaiscroll$rtGen == expectedGen
                && shanhaiscroll$rtTranslucent == translucent
                && shanhaiscroll$rtLighting == lightingMode
                && shanhaiscroll$rtBright == brightBlending
                && (shanhaiscroll$rtTexture == texture
                || (shanhaiscroll$rtTexture != null && shanhaiscroll$rtTexture.equals(texture)))) {
            return shanhaiscroll$rtCached;
        }
        return null;
    }

    @Override
    public void shanhaiscroll$setCachedRenderType(long gen, String texture, boolean translucent,
                                                  Object lightingMode, boolean brightBlending, RenderType rt) {
        shanhaiscroll$rtGen = gen;
        shanhaiscroll$rtTexture = texture;
        shanhaiscroll$rtTranslucent = translucent;
        shanhaiscroll$rtLighting = lightingMode;
        shanhaiscroll$rtBright = brightBlending;
        shanhaiscroll$rtCached = rt;
    }
}
