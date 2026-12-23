package joshxviii.plantz.compat;

import joshxviii.plantz.forge.mixin.client.ModelPartAccessor;
import net.minecraft.client.model.geom.ModelPart;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** 1.20.1 stand-in for 26.x ModelPart.createPartLookup(): name -> first part with that name under root ("root" = root itself). */
public final class PartLookup {
    private PartLookup() {}

    public static Function<String, ModelPart> create(ModelPart root) {
        Map<String, ModelPart> map = new HashMap<>();
        collect(root, map);
        map.putIfAbsent("root", root);
        return map::get;
    }

    private static void collect(ModelPart part, Map<String, ModelPart> map) {
        for (Map.Entry<String, ModelPart> e : ((ModelPartAccessor) (Object) part).plantz$getChildren().entrySet()) {
            map.putIfAbsent(e.getKey(), e.getValue());
            collect(e.getValue(), map);
        }
    }
}
