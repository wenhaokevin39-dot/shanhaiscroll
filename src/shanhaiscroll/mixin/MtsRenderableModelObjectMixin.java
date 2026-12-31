package shanhaiscroll.mixin;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import minecrafttransportsimulator.jsondefs.JSONText;
import minecrafttransportsimulator.rendering.RenderableData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import shanhaiscroll.mts.MtsAdapter;

@Mixin(targets = "minecrafttransportsimulator.rendering.RenderableModelObject", remap = false)
public abstract class MtsRenderableModelObjectMixin {
    @Shadow
    @Final
    public RenderableData renderable;

    @Unique
    private boolean shanhaiscroll$attachedTextChecked;
    @Unique
    private boolean shanhaiscroll$hasAttachedText;
    @Unique
    private Map<?, ?> shanhaiscroll$lastTextMap;
    @Unique
    private int shanhaiscroll$lastTextSize;

    @Redirect(
            method = "render(Lminecrafttransportsimulator/entities/components/AEntityD_Definable;Lminecrafttransportsimulator/baseclasses/TransformationMatrix;ZF)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ljava/util/Map;entrySet()Ljava/util/Set;",
                    ordinal = 1
            )
    )
    private Set<?> shanhaiscroll$skipEmptyAttachedText(Map<?, ?> map) {
        if (!MtsAdapter.INSTANCE.isEnabled()) {
            return map.entrySet();
        }
        if (map.isEmpty()) {
            MtsAdapter.INSTANCE.recordTextLoopSkip();
            return Collections.emptySet();
        }
        int size = map.size();
        if (shanhaiscroll$attachedTextChecked
                && shanhaiscroll$lastTextMap == map
                && shanhaiscroll$lastTextSize == size) {
            if (!shanhaiscroll$hasAttachedText) {
                MtsAdapter.INSTANCE.recordTextLoopSkip();
                return Collections.emptySet();
            }
            return map.entrySet();
        }
        String partName = (this.renderable != null && this.renderable.vertexObject != null)
                ? this.renderable.vertexObject.name
                : null;
        boolean found = false;
        if (partName != null) {
            for (Object key : map.keySet()) {
                if (key instanceof JSONText jt && jt.attachedTo != null && jt.attachedTo.equals(partName)) {
                    found = true;
                    break;
                }
            }
        }
        shanhaiscroll$lastTextMap = map;
        shanhaiscroll$lastTextSize = size;
        shanhaiscroll$hasAttachedText = found;
        shanhaiscroll$attachedTextChecked = true;
        if (!found) {
            MtsAdapter.INSTANCE.recordTextLoopSkip();
            return Collections.emptySet();
        }
        return map.entrySet();
    }
}
