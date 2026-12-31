package shanhaiscroll.tlm;

import tangyuan.api.TangyuanRiggedMesh;

public interface CachedTlmGeoModel {
    TangyuanRiggedMesh shanhaiscroll$getRiggedMesh();

    int shanhaiscroll$getRiggedEpoch();

    int shanhaiscroll$getBoneCount();

    void shanhaiscroll$setRiggedMesh(TangyuanRiggedMesh mesh, int epoch, int boneCount);
}
