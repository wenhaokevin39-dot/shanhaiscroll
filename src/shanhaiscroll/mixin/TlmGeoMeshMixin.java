package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoMesh;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.tlm.CachedTlmGeoMesh;
import tangyuan.api.TangyuanMesh;

@Mixin(value = GeoMesh.class, remap = false)
public abstract class TlmGeoMeshMixin implements CachedTlmGeoMesh {
    @Unique
    private TangyuanMesh shanhaiscroll$mesh;
    @Unique
    private int shanhaiscroll$epoch;

    @Override
    public TangyuanMesh shanhaiscroll$getMesh() {
        return shanhaiscroll$mesh;
    }

    @Override
    public int shanhaiscroll$getEpoch() {
        return shanhaiscroll$epoch;
    }

    @Override
    public void shanhaiscroll$setMesh(TangyuanMesh mesh, int epoch) {
        this.shanhaiscroll$mesh = mesh;
        this.shanhaiscroll$epoch = epoch;
    }
}
