package shanhaiscroll.tlm;

import tangyuan.api.TangyuanMesh;

public interface CachedTlmGeoMesh {
    TangyuanMesh shanhaiscroll$getMesh();

    int shanhaiscroll$getEpoch();

    void shanhaiscroll$setMesh(TangyuanMesh mesh, int epoch);
}
