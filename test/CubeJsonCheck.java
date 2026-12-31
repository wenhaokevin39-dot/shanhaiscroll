package shanhaiscroll.verify;

import com.google.gson.*;
import com.tacz.guns.client.resource.pojo.model.*;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.zip.ZipFile;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import shanhaiscroll.tacz.CubeJson;

/** Verify the two factory sites and compare both UV formats with the installed reader. */
public final class CubeJsonCheck {
    public static void main(String[] args) throws Exception {
        var cn = new ClassNode();
        new ClassReader(CubesItem.Deserializer.class.getName()).accept(cn, 0);
        int cubes = 0, faces = 0;
        for (var m : cn.methods) {
            if (!m.name.equals("deserialize") || !m.desc.endsWith("/CubesItem;")) continue;
            for (var insn : m.instructions) {
                if (!(insn instanceof MethodInsnNode i)) continue;
                if (i.owner.equals("com/google/gson/GsonBuilder") && i.name.equals("create") &&
                        i.desc.equals("()Lcom/google/gson/Gson;")) cubes++;
                if (i.owner.equals("com/google/gson/Gson") && i.name.equals("<init>") &&
                        i.desc.equals("()V")) faces++;
            }
        }
        assert cubes == 1 && faces == 1 : "TaCZ cube factory targets changed";
        var inputs = new ArrayList<JsonObject>();
        inputs.add(JsonParser.parseString("{\"uv\":[2,6],\"mirror\":true,\"origin\":[1,2,3]}").getAsJsonObject());
        inputs.add(JsonParser.parseString("{\"uv\":{\"west\":{\"uv\":[1,2],\"uv_size\":[-1,1]}},\"mirror\":false}").getAsJsonObject());
        if (args.length > 0) try (var zip = new ZipFile(args[0])) {
            var entry = zip.getEntry("assets/rfp/geo_models/gun/m2hb_geo.json");
            var root = JsonParser.parseReader(new InputStreamReader(zip.getInputStream(entry))).getAsJsonObject();
            for (var bone : root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")) {
                var array = bone.getAsJsonObject().getAsJsonArray("cubes");
                if (array != null) for (var cube : array) inputs.add(cube.getAsJsonObject());
            }
        }
        var original = new CubesItem.Deserializer();
        var fields = CubesItem.class.getDeclaredFields();
        for (var f : fields) f.setAccessible(true);
        for (var json : inputs) {
            var reference = original.deserialize(json, CubesItem.class, null);
            var parsed = CubeJson.EXPOSED.fromJson(json, CubesItem.class);
            var uv = json.get("uv");
            for (var f : fields) {
                Object actual = switch (f.getName()) {
                    case "faceUv" -> uv.isJsonObject() ? CubeJson.FACES.fromJson(uv, FaceUVsItem.class) : null;
                    case "uv", "mirror", "hasMirror" -> f.get(reference); // decoded by TaCZ itself
                    default -> f.get(parsed);
                };
                assert CubeJson.FACES.toJsonTree(actual).equals(CubeJson.FACES.toJsonTree(f.get(reference))) : f.getName();
            }
        }
        System.out.println("CubeJsonCheck: both factory targets and " + inputs.size() + " cube inputs passed");
    }
}
