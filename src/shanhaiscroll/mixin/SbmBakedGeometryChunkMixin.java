package shanhaiscroll.mixin;

import com.github.mcmodderanchor.simplebedrockmodel.v2.common.model.baked.BakedGeometryChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.sbm.CachedSbmChunk;
import tangyuan.api.TangyuanMesh;

@Mixin(value = BakedGeometryChunk.class, remap = false)
public abstract class SbmBakedGeometryChunkMixin implements CachedSbmChunk {
    @Unique
    private TangyuanMesh shanhaiscroll$quadMesh;
    @Unique
    private int shanhaiscroll$quadEpoch;
    @Unique
    private TangyuanMesh shanhaiscroll$vertexMesh;
    @Unique
    private int shanhaiscroll$vertexEpoch;

    @Override
    public TangyuanMesh shanhaiscroll$getQuadMesh() {
        return shanhaiscroll$quadMesh;
    }

    @Override
    public int shanhaiscroll$getQuadEpoch() {
        return shanhaiscroll$quadEpoch;
    }

    @Override
    public void shanhaiscroll$setQuadMesh(TangyuanMesh mesh, int epoch) {
        this.shanhaiscroll$quadMesh = mesh;
        this.shanhaiscroll$quadEpoch = epoch;
    }

    @Override
    public TangyuanMesh shanhaiscroll$getVertexMesh() {
        return shanhaiscroll$vertexMesh;
    }

    @Override
    public int shanhaiscroll$getVertexEpoch() {
        return shanhaiscroll$vertexEpoch;
    }

    @Override
    public void shanhaiscroll$setVertexMesh(TangyuanMesh mesh, int epoch) {
        this.shanhaiscroll$vertexMesh = mesh;
        this.shanhaiscroll$vertexEpoch = epoch;
    }
}
