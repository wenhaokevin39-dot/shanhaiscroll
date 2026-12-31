package shanhaiscroll.mts;

import net.minecraft.client.renderer.RenderType;

public interface MtsRenderableDataCache {
    RenderType shanhaiscroll$getCachedRenderType(long expectedGen, String texture, boolean translucent,
                                                 Object lightingMode, boolean brightBlending);

    void shanhaiscroll$setCachedRenderType(long gen, String texture, boolean translucent,
                                           Object lightingMode, boolean brightBlending, RenderType rt);
}
