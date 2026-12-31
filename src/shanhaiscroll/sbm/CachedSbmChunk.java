package shanhaiscroll.sbm;

import tangyuan.api.TangyuanMesh;

public interface CachedSbmChunk {
    TangyuanMesh shanhaiscroll$getQuadMesh();

    int shanhaiscroll$getQuadEpoch();

    void shanhaiscroll$setQuadMesh(TangyuanMesh mesh, int epoch);

    TangyuanMesh shanhaiscroll$getVertexMesh();

    int shanhaiscroll$getVertexEpoch();

    void shanhaiscroll$setVertexMesh(TangyuanMesh mesh, int epoch);
}
