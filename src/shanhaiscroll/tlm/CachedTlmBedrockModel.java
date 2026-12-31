package shanhaiscroll.tlm;

import tangyuan.api.TangyuanRiggedMesh;

public interface CachedTlmBedrockModel {
    TangyuanRiggedMesh shanhaiscroll$getRiggedMesh();

    int shanhaiscroll$getRiggedEpoch();

    int shanhaiscroll$getPartCount();

    void shanhaiscroll$setRiggedMesh(TangyuanRiggedMesh mesh, int epoch, int partCount);
}
