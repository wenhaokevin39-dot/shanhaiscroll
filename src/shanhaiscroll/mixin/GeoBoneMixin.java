package shanhaiscroll.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.geckolib.CachedGeoBone;
import software.bernie.geckolib.cache.object.GeoBone;
import tangyuan.api.TangyuanMesh;

@Mixin(value = GeoBone.class, remap = false)
public abstract class GeoBoneMixin implements CachedGeoBone {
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
}
