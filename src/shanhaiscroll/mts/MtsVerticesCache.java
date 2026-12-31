package shanhaiscroll.mts;

import tangyuan.api.TangyuanMesh;

public interface MtsVerticesCache {
    TangyuanMesh shanhaiscroll$getMesh(long expectedGen);

    void shanhaiscroll$setMesh(TangyuanMesh mesh, long gen);

    boolean shanhaiscroll$isDynamicText();

    int shanhaiscroll$getMutationCount();
}
