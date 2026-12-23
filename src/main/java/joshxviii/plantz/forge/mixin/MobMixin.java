package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.PazWorldGen;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 26.x biome attribute gameplay/monsters_burn = false in the Graveyard. */
@Mixin(Mob.class)
public abstract class MobMixin {
    @Inject(method = "isSunBurnTick", at = @At("RETURN"), cancellable = true)
    private void plantz$graveyardShade(CallbackInfoReturnable<Boolean> cir) {
        Mob self = (Mob) (Object) this;
        if (cir.getReturnValueZ() && PazWorldGen.isGraveyard(self.level().getBiome(self.blockPosition()))) cir.setReturnValue(false);
    }
}
