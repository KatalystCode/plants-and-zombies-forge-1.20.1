package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.GraveyardHolder;
import joshxviii.plantz.PazWorldGen;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.stream.Stream;

/** The overworld's Graveyard, see PazWorldGen. Low priority: answers before other mods that take over this method. */
@Mixin(value = MultiNoiseBiomeSource.class, priority = 900)
public abstract class MultiNoiseBiomeSourceMixin implements GraveyardHolder {
    @Unique private PazWorldGen.Placement plantz$place;
    @Override public PazWorldGen.Placement getPlantz$graveyard() { return plantz$place; }
    @Override public void setPlantz$graveyard(PazWorldGen.Placement place) { plantz$place = place; }

    @Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;", at = @At("HEAD"), cancellable = true)
    private void plantz$graveyard(int x, int y, int z, Climate.Sampler climate, CallbackInfoReturnable<Holder<Biome>> cir) {
        if (plantz$place != null && plantz$place.covers(x, y, z, climate)) cir.setReturnValue(plantz$place.getBiome());
    }
    @Inject(method = "collectPossibleBiomes", at = @At("RETURN"), cancellable = true)
    private void plantz$possible(CallbackInfoReturnable<Stream<Holder<Biome>>> cir) {
        if (plantz$place != null) cir.setReturnValue(Stream.concat(cir.getReturnValue(), Stream.of(plantz$place.getBiome())));
    }
}
