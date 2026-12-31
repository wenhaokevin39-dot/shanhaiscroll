package shanhaiscroll.tlm;

import tangyuan.api.TangyuanMesh;

public interface CachedTlmBedrockPart {
    TangyuanMesh shanhaiscroll$getMesh();

    int shanhaiscroll$getEpoch();

    int shanhaiscroll$getCubeCount();

    void shanhaiscroll$setMesh(TangyuanMesh mesh, int epoch, int cubeCount);
}
