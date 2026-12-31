package shanhaiscroll.tlm;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.AbstractBedrockEntityModel;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCube;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCubeBox;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCubePerFace;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockPart;
import it.unimi.dsi.fastutil.objects.ObjectList;
import java.util.List;
import shanhaiscroll.mixin.TlmBedrockCubeBoxAccessor;
import shanhaiscroll.mixin.TlmBedrockCubePerFaceAccessor;
import tangyuan.api.TangyuanRiggedMesh;

/**
 * Merges an entire TouhouLittleMaid AbstractBedrockEntityModel into a single
 * TangyuanRiggedMesh using DFS pre-order part indexing over shouldRender -> part.children.
 */
public final class TlmRiggedBedrockMesher {
    public static final TangyuanRiggedMesh INVALID_SENTINEL = TangyuanRiggedMesh.builder(1, 1).build();
    public static final TangyuanRiggedMesh EMPTY_SENTINEL = TangyuanRiggedMesh.builder(1, 1).build();

    private static final int[][] FACE_VERTS = {
            {5, 4, 0, 1},
            {2, 3, 7, 6},
            {1, 0, 3, 2},
            {4, 5, 6, 7},
            {0, 4, 7, 3},
            {5, 1, 2, 6}
    };

    private static final float[][] FACE_NORMALS = {
            {0.0F, -1.0F, 0.0F},
            {0.0F, 1.0F, 0.0F},
            {0.0F, 0.0F, -1.0F},
            {0.0F, 0.0F, 1.0F},
            {-1.0F, 0.0F, 0.0F},
            {1.0F, 0.0F, 0.0F}
    };

    private static volatile int epoch = 1;
    private static int builtEntries;
    private static long builtBytes;

    private TlmRiggedBedrockMesher() {
    }

    public static void clear() {
        int next = epoch + 1;
        epoch = (next == 0) ? 1 : next;
        builtEntries = 0;
        builtBytes = 0L;
    }

    public static int entryCount() {
        return builtEntries;
    }

    public static long estimatedBytes() {
        return builtBytes;
    }

    private static boolean isSupportedBox(BedrockCube cube) {
        return cube instanceof BedrockCubeBox
                && (cube.getClass() == BedrockCubeBox.class
                || "com.github.tartaricacid.simplebedrockmodel.client.compat.sodium.SodiumBedrockCubeBox".equals(cube.getClass().getName()));
    }

    private static boolean isSupportedPerFace(BedrockCube cube) {
        return cube instanceof BedrockCubePerFace
                && (cube.getClass() == BedrockCubePerFace.class
                || "com.github.tartaricacid.simplebedrockmodel.client.compat.sodium.SodiumBedrockCubePerFace".equals(cube.getClass().getName()));
    }

    public static int getPartCount(AbstractBedrockEntityModel<?> model) {
        return ((CachedTlmBedrockModel) (Object) model).shanhaiscroll$getPartCount();
    }

    public static TangyuanRiggedMesh getOrBuild(AbstractBedrockEntityModel<?> model, List<BedrockPart> shouldRender) {
        if (model == null) return INVALID_SENTINEL;
        CachedTlmBedrockModel cache = (CachedTlmBedrockModel) (Object) model;
        int cur = epoch;
        if (cache.shanhaiscroll$getRiggedEpoch() == cur) {
            TangyuanRiggedMesh cached = cache.shanhaiscroll$getRiggedMesh();
            if (cached != null) return cached;
        }
        if (shouldRender == null || shouldRender.isEmpty()) {
            cache.shanhaiscroll$setRiggedMesh(EMPTY_SENTINEL, cur, 0);
            return EMPTY_SENTINEL;
        }
        int[] counts = new int[2]; // [0] = partCount, [1] = quadCount
        for (int i = 0, n = shouldRender.size(); i < n; i++) {
            if (!countPart(shouldRender.get(i), counts)) {
                cache.shanhaiscroll$setRiggedMesh(INVALID_SENTINEL, cur, 0);
                return INVALID_SENTINEL;
            }
        }
        int partCount = counts[0];
        int quadCount = counts[1];
        if (partCount <= 0 || quadCount <= 0) {
            cache.shanhaiscroll$setRiggedMesh(EMPTY_SENTINEL, cur, partCount);
            return EMPTY_SENTINEL;
        }
        TangyuanRiggedMesh.Builder b = TangyuanRiggedMesh.builder(quadCount, partCount);
        float[] cx = new float[8];
        float[] cy = new float[8];
        float[] cz = new float[8];
        int[] cursor = {0};
        for (int i = 0, n = shouldRender.size(); i < n; i++) {
            emitPart(b, shouldRender.get(i), cursor, cx, cy, cz);
        }
        TangyuanRiggedMesh built = b.build();
        cache.shanhaiscroll$setRiggedMesh(built, cur, partCount);
        builtEntries++;
        builtBytes += built.estimatedBytes();
        return built;
    }

    private static boolean countPart(BedrockPart part, int[] counts) {
        if (part == null) return false;
        counts[0]++;
        ObjectList<BedrockCube> cubes = part.cubes;
        if (cubes != null) {
            for (int i = 0, n = cubes.size(); i < n; i++) {
                BedrockCube cube = cubes.get(i);
                if (cube == null) return false;
                if (isSupportedBox(cube)) {
                    TlmBedrockCubeBoxAccessor acc = (TlmBedrockCubeBoxAccessor) cube;
                    float[] uvs = acc.shanhaiscroll$uvs();
                    int[][] uvOrder = acc.shanhaiscroll$uvOrder();
                    if (uvs == null || uvOrder == null || uvOrder.length < 6) return false;
                    for (int f = 0; f < 6; f++) {
                        int[] ord = uvOrder[f];
                        if (ord == null || ord.length < 4) return false;
                        if (ord[0] < 0 || ord[0] >= uvs.length
                                || ord[1] < 0 || ord[1] >= uvs.length
                                || ord[2] < 0 || ord[2] >= uvs.length
                                || ord[3] < 0 || ord[3] >= uvs.length) {
                            return false;
                        }
                    }
                    counts[1] += 6;
                } else if (isSupportedPerFace(cube)) {
                    TlmBedrockCubePerFaceAccessor acc = (TlmBedrockCubePerFaceAccessor) cube;
                    float[][] uvs = acc.shanhaiscroll$uvs();
                    int mask = acc.shanhaiscroll$emptyFacesMask();
                    if (uvs == null || uvs.length < 6) return false;
                    for (int f = 0; f < 6; f++) {
                        if ((mask & (1 << f)) != 0) continue;
                        if (uvs[f] == null || uvs[f].length < 8) return false;
                        counts[1]++;
                    }
                } else {
                    return false;
                }
            }
        }
        ObjectList<BedrockPart> children = part.children;
        if (children != null) {
            for (int i = 0, n = children.size(); i < n; i++) {
                if (!countPart(children.get(i), counts)) return false;
            }
        }
        return true;
    }

    private static void emitPart(TangyuanRiggedMesh.Builder b, BedrockPart part, int[] cursor,
                                 float[] cx, float[] cy, float[] cz) {
        int boneId = cursor[0]++;
        ObjectList<BedrockCube> cubes = part.cubes;
        if (cubes != null) {
            for (int i = 0, n = cubes.size(); i < n; i++) {
                BedrockCube cube = cubes.get(i);
                if (isSupportedBox(cube)) {
                    TlmBedrockCubeBoxAccessor acc = (TlmBedrockCubeBoxAccessor) cube;
                    fillCorners(cx, cy, cz,
                            acc.shanhaiscroll$x(), acc.shanhaiscroll$y(), acc.shanhaiscroll$z(),
                            acc.shanhaiscroll$width(), acc.shanhaiscroll$height(), acc.shanhaiscroll$depth());
                    float[] uvs = acc.shanhaiscroll$uvs();
                    int[][] uvOrder = acc.shanhaiscroll$uvOrder();
                    for (int f = 0; f < 6; f++) {
                        int[] fv = FACE_VERTS[f];
                        float[] fn = FACE_NORMALS[f];
                        int[] ord = uvOrder[f];
                        int i0 = fv[0], i1 = fv[1], i2 = fv[2], i3 = fv[3];
                        b.quadUnit(
                                boneId,
                                fn[0], fn[1], fn[2],
                                cx[i0], cy[i0], cz[i0], uvs[ord[1]], uvs[ord[2]],
                                cx[i1], cy[i1], cz[i1], uvs[ord[0]], uvs[ord[2]],
                                cx[i2], cy[i2], cz[i2], uvs[ord[0]], uvs[ord[3]],
                                cx[i3], cy[i3], cz[i3], uvs[ord[1]], uvs[ord[3]]
                        );
                    }
                } else {
                    TlmBedrockCubePerFaceAccessor acc = (TlmBedrockCubePerFaceAccessor) cube;
                    fillCorners(cx, cy, cz,
                            acc.shanhaiscroll$x(), acc.shanhaiscroll$y(), acc.shanhaiscroll$z(),
                            acc.shanhaiscroll$width(), acc.shanhaiscroll$height(), acc.shanhaiscroll$depth());
                    float[][] uvs = acc.shanhaiscroll$uvs();
                    int mask = acc.shanhaiscroll$emptyFacesMask();
                    for (int f = 0; f < 6; f++) {
                        if ((mask & (1 << f)) != 0) continue;
                        int[] fv = FACE_VERTS[f];
                        float[] fn = FACE_NORMALS[f];
                        float[] fuv = uvs[f];
                        int i0 = fv[0], i1 = fv[1], i2 = fv[2], i3 = fv[3];
                        b.quadUnit(
                                boneId,
                                fn[0], fn[1], fn[2],
                                cx[i0], cy[i0], cz[i0], fuv[0], fuv[1],
                                cx[i1], cy[i1], cz[i1], fuv[2], fuv[3],
                                cx[i2], cy[i2], cz[i2], fuv[4], fuv[5],
                                cx[i3], cy[i3], cz[i3], fuv[6], fuv[7]
                        );
                    }
                }
            }
        }
        ObjectList<BedrockPart> children = part.children;
        if (children != null) {
            for (int i = 0, n = children.size(); i < n; i++) {
                emitPart(b, children.get(i), cursor, cx, cy, cz);
            }
        }
    }

    private static void fillCorners(float[] cx, float[] cy, float[] cz,
                                    float x, float y, float z,
                                    float w, float h, float d) {
        float x1 = x + w;
        float y1 = y + h;
        float z1 = z + d;
        cx[0] = x;  cy[0] = y;  cz[0] = z;
        cx[1] = x1; cy[1] = y;  cz[1] = z;
        cx[2] = x1; cy[2] = y1; cz[2] = z;
        cx[3] = x;  cy[3] = y1; cz[3] = z;
        cx[4] = x;  cy[4] = y;  cz[4] = z1;
        cx[5] = x1; cy[5] = y;  cz[5] = z1;
        cx[6] = x1; cy[6] = y1; cz[6] = z1;
        cx[7] = x;  cy[7] = y1; cz[7] = z1;
    }
}
