package shanhaiscroll.tacz;

import tangyuan.api.TangyuanMesh;

public interface CachedBedrockPart {
    TangyuanMesh shanhaiscroll$getCachedMesh();

    int shanhaiscroll$getCacheEpoch();

    void shanhaiscroll$setCachedMesh(TangyuanMesh mesh, int epoch);
}
