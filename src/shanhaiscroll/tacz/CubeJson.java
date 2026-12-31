package shanhaiscroll.tacz;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/** TaCZ uses @Expose filtering for cube fields only. Never share a mutable builder. */
public final class CubeJson {
    public static final Gson EXPOSED = new GsonBuilder().excludeFieldsWithoutExposeAnnotation().create();
    public static final Gson FACES = new Gson();
    private CubeJson() {}
}
