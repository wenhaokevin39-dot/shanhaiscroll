package shanhaiscroll.mts;

import minecrafttransportsimulator.baseclasses.ComputedVariable;
import minecrafttransportsimulator.entities.components.AEntityD_Definable;

public interface ClockVarCache {
    AEntityD_Definable<?> shanhaiscroll$getVarEntity();

    ComputedVariable shanhaiscroll$getVar();

    int shanhaiscroll$getVarGen();

    void shanhaiscroll$setVar(AEntityD_Definable<?> entity, ComputedVariable var, int gen);

    AEntityD_Definable<?> shanhaiscroll$getInstEntity();

    int shanhaiscroll$getInstVarGen();

    int shanhaiscroll$getInstPartNum();

    String shanhaiscroll$getInstVarName();

    boolean shanhaiscroll$isInstNumbered();

    ComputedVariable shanhaiscroll$getInstPrimaryVar();

    ComputedVariable shanhaiscroll$getInstFallbackVar();

    void shanhaiscroll$setInstVar(AEntityD_Definable<?> entity, int gen, int partNum,
                                  String varName, boolean isNumbered,
                                  ComputedVariable primaryVar, ComputedVariable fallbackVar);

    void shanhaiscroll$setInstFallbackVar(ComputedVariable fallbackVar);
}
