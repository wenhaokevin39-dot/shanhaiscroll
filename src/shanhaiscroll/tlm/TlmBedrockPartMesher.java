package shanhaiscroll.tlm;

import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCube;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCubeBox;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockCubePerFace;
import com.github.tartaricacid.simplebedrockmodel.client.bedrock.model.BedrockPart;
import it.unimi.dsi.fastutil.objects.ObjectList;
import shanhaiscroll.mixin.TlmBedrockCubeBoxAccessor;
import shanhaiscroll.mixin.TlmBedrockCubePerFaceAccessor;
import tangyuan.api.TangyuanMesh;

/**
 * Lazily converts TouhouLittleMaid's embedded simplebedrockmodel BedrockPart
 * cubes into a single immutable unit-space TangyuanMesh handle.
 */
public final class TlmBedrockPartMesher {
    public static final TangyuanMesh INVALID_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);
    public static final TangyuanMesh EMPTY_SENTINEL = TangyuanMesh.fromTriangles(new float[0]);

    private static final int[][] FACE_VERTS = {
            {5, 4, 0, 1}, // 0: DOWN
            {2, 3, 7, 6}, // 1: UP
            {1, 0, 3, 2}, // 2: NORTH
            {4, 5, 6, 7}, // 3: SOUTH
            {0, 4, 7, 3}, // 4: WEST
            {5, 1, 2, 6}  // 5: EAST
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

    private TlmBedrockPartMesher() {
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

    public static TangyuanMesh getOrBuild(BedrockPart part) {
        if (part == null) return INVALID_SENTINEL;
        ObjectList<BedrockCube> cubes = part.cubes;
        int cubeCount = (cubes == null) ? 0 : cubes.size();
        CachedTlmBedrockPart cache = (CachedTlmBedrockPart) (Object) part;
        int cur = epoch;
        if (cache.shanhaiscroll$getEpoch() == cur && cache.shanhaiscroll$getCubeCount() == cubeCount) {
            TangyuanMesh cached = cache.shanhaiscroll$getMesh();
            if (cached != null) return cached;
        }
        TangyuanMesh built = build(cubes, cubeCount);
        cache.shanhaiscroll$setMesh(built, cur, cubeCount);
        if (built != INVALID_SENTINEL && built != EMPTY_SENTINEL) {
            builtEntries++;
            builtBytes += built.estimatedBytes();
        }
        return built;
    }

    private static TangyuanMesh build(ObjectList<BedrockCube> cubes, int cubeCount) {
        if (cubeCount <= 0) return EMPTY_SENTINEL;

        int quadCount = 0;
        for (int i = 0; i < cubeCount; i++) {
            BedrockCube cube = cubes.get(i);
            if (cube == null) return INVALID_SENTINEL;
            if (isSupportedBox(cube)) {
                TlmBedrockCubeBoxAccessor acc = (TlmBedrockCubeBoxAccessor) cube;
                float[] uvs = acc.shanhaiscroll$uvs();
                int[][] uvOrder = acc.shanhaiscroll$uvOrder();
                if (uvs == null || uvOrder == null || uvOrder.length < 6) return INVALID_SENTINEL;
                for (int f = 0; f < 6; f++) {
                    int[] ord = uvOrder[f];
                    if (ord == null || ord.length < 4) return INVALID_SENTINEL;
                    if (ord[0] < 0 || ord[0] >= uvs.length
                            || ord[1] < 0 || ord[1] >= uvs.length
                            || ord[2] < 0 || ord[2] >= uvs.length
                            || ord[3] < 0 || ord[3] >= uvs.length) {
                        return INVALID_SENTINEL;
                    }
                }
                quadCount += 6;
            } else if (isSupportedPerFace(cube)) {
                TlmBedrockCubePerFaceAccessor acc = (TlmBedrockCubePerFaceAccessor) cube;
                float[][] uvs = acc.shanhaiscroll$uvs();
                int mask = acc.shanhaiscroll$emptyFacesMask();
                if (uvs == null || uvs.length < 6) return INVALID_SENTINEL;
                for (int f = 0; f < 6; f++) {
                    if ((mask & (1 << f)) != 0) continue;
                    if (uvs[f] == null || uvs[f].length < 8) return INVALID_SENTINEL;
                    quadCount++;
                }
            } else {
                return INVALID_SENTINEL;
            }
        }
        if (quadCount == 0) return EMPTY_SENTINEL;

        TangyuanMesh.Builder b = TangyuanMesh.builder(quadCount);
        float[] cx = new float[8];
        float[] cy = new float[8];
        float[] cz = new float[8];

        for (int i = 0; i < cubeCount; i++) {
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
                            fn[0], fn[1], fn[2],
                            cx[i0], cy[i0], cz[i0], fuv[0], fuv[1],
                            cx[i1], cy[i1], cz[i1], fuv[2], fuv[3],
                            cx[i2], cy[i2], cz[i2], fuv[4], fuv[5],
                            cx[i3], cy[i3], cz[i3], fuv[6], fuv[7]
                    );
                }
            }
        }
        return b.build();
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
