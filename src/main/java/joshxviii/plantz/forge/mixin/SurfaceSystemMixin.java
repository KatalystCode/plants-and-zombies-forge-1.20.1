package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.PazWorldGen;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The Graveyard's ground, added in code so that noise settings of other mods and datapacks stay untouched. */
@Mixin(SurfaceSystem.class)
public abstract class SurfaceSystemMixin {
    @ModifyVariable(method = {"buildSurface", "topMaterial"}, at = @At("HEAD"), argsOnly = true)
    private SurfaceRules.RuleSource plantz$graveyardGround(SurfaceRules.RuleSource rules) { return PazWorldGen.withGround(rules); }
}
