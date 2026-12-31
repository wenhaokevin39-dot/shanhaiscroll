package shanhaiscroll.mixin;

import minecrafttransportsimulator.baseclasses.ComputedVariable;
import minecrafttransportsimulator.entities.components.AEntityD_Definable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import shanhaiscroll.mts.ClockVarCache;

@Mixin(targets = "minecrafttransportsimulator.rendering.DurationDelayClock", remap = false)
public abstract class DurationDelayClockMixin implements ClockVarCache {
    @Unique
    private AEntityD_Definable<?> shanhaiscroll$varEntity;
    @Unique
    private ComputedVariable shanhaiscroll$var;
    @Unique
    private int shanhaiscroll$varGen;

    @Unique
    private AEntityD_Definable<?> shanhaiscroll$instEntity;
    @Unique
    private int shanhaiscroll$instVarGen;
    @Unique
    private int shanhaiscroll$instPartNum;
    @Unique
    private String shanhaiscroll$instVarName;
    @Unique
    private boolean shanhaiscroll$instIsNumbered;
    @Unique
    private ComputedVariable shanhaiscroll$instPrimaryVar;
    @Unique
    private ComputedVariable shanhaiscroll$instFallbackVar;

    @Override
    public AEntityD_Definable<?> shanhaiscroll$getVarEntity() {
        return shanhaiscroll$varEntity;
    }

    @Override
    public ComputedVariable shanhaiscroll$getVar() {
        return shanhaiscroll$var;
    }

    @Override
    public int shanhaiscroll$getVarGen() {
        return shanhaiscroll$varGen;
    }

    @Override
    public void shanhaiscroll$setVar(AEntityD_Definable<?> entity, ComputedVariable var, int gen) {
        this.shanhaiscroll$varEntity = entity;
        this.shanhaiscroll$var = var;
        this.shanhaiscroll$varGen = gen;
    }

    @Override
    public AEntityD_Definable<?> shanhaiscroll$getInstEntity() {
        return shanhaiscroll$instEntity;
    }

    @Override
    public int shanhaiscroll$getInstVarGen() {
        return shanhaiscroll$instVarGen;
    }

    @Override
    public int shanhaiscroll$getInstPartNum() {
        return shanhaiscroll$instPartNum;
    }

    @Override
    public String shanhaiscroll$getInstVarName() {
        return shanhaiscroll$instVarName;
    }

    @Override
    public boolean shanhaiscroll$isInstNumbered() {
        return shanhaiscroll$instIsNumbered;
    }

    @Override
    public ComputedVariable shanhaiscroll$getInstPrimaryVar() {
        return shanhaiscroll$instPrimaryVar;
    }

    @Override
    public ComputedVariable shanhaiscroll$getInstFallbackVar() {
        return shanhaiscroll$instFallbackVar;
    }

    @Override
    public void shanhaiscroll$setInstVar(AEntityD_Definable<?> entity, int gen, int partNum,
                                         String varName, boolean isNumbered,
                                         ComputedVariable primaryVar, ComputedVariable fallbackVar) {
        this.shanhaiscroll$instEntity = entity;
        this.shanhaiscroll$instVarGen = gen;
        this.shanhaiscroll$instPartNum = partNum;
        this.shanhaiscroll$instVarName = varName;
        this.shanhaiscroll$instIsNumbered = isNumbered;
        this.shanhaiscroll$instPrimaryVar = primaryVar;
        this.shanhaiscroll$instFallbackVar = fallbackVar;
    }

    @Override
    public void shanhaiscroll$setInstFallbackVar(ComputedVariable fallbackVar) {
        this.shanhaiscroll$instFallbackVar = fallbackVar;
    }
}
