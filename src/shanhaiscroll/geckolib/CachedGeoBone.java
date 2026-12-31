package shanhaiscroll.geckolib;

import tangyuan.api.TangyuanMesh;

public interface CachedGeoBone {
    TangyuanMesh shanhaiscroll$getCachedMesh();

    int shanhaiscroll$getCacheEpoch();

    void shanhaiscroll$setCachedMesh(TangyuanMesh mesh, int epoch);
}
