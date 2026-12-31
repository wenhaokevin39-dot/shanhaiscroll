package shanhaiscroll.mixin;

import com.github.tartaricacid.touhoulittlemaid.geckolib3.geo.render.built.GeoModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.tlm.CachedTlmGeoModel;
import tangyuan.api.TangyuanRiggedMesh;

@Mixin(value = GeoModel.class, remap = false)
public abstract class TlmGeoModelMixin implements CachedTlmGeoModel {
    @Unique
    private TangyuanRiggedMesh shanhaiscroll$riggedMesh;
    @Unique
    private int shanhaiscroll$riggedEpoch;
    @Unique
    private int shanhaiscroll$boneCount;

    @Override
    public TangyuanRiggedMesh shanhaiscroll$getRiggedMesh() {
        return shanhaiscroll$riggedMesh;
    }

    @Override
    public int shanhaiscroll$getRiggedEpoch() {
        return shanhaiscroll$riggedEpoch;
    }

    @Override
    public int shanhaiscroll$getBoneCount() {
        return shanhaiscroll$boneCount;
    }

    @Override
    public void shanhaiscroll$setRiggedMesh(TangyuanRiggedMesh mesh, int epoch, int boneCount) {
        this.shanhaiscroll$riggedMesh = mesh;
        this.shanhaiscroll$riggedEpoch = epoch;
        this.shanhaiscroll$boneCount = boneCount;
    }
}
