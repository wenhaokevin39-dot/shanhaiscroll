package shanhaiscroll.sbm;

import tangyuan.api.TangyuanRiggedMesh;

public interface CachedSbmModel {
    TangyuanRiggedMesh shanhaiscroll$getRiggedQuadMesh();

    int shanhaiscroll$getRiggedQuadEpoch();

    void shanhaiscroll$setRiggedQuadMesh(TangyuanRiggedMesh mesh, int epoch);

    TangyuanRiggedMesh shanhaiscroll$getRiggedVertexMesh();

    int shanhaiscroll$getRiggedVertexEpoch();

    void shanhaiscroll$setRiggedVertexMesh(TangyuanRiggedMesh mesh, int epoch);
}
