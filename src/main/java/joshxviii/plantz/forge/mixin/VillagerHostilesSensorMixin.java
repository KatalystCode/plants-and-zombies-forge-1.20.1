// From upstream java/joshxviii/plantz/mixin/VillagerHostilesSensorMixin.java: villagers run from P&Z zombies too.
package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.entity.zombie.PazZombie;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.sensing.VillagerHostilesSensor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VillagerHostilesSensor.class)
public abstract class VillagerHostilesSensorMixin {
    @Inject(method = "isMatchingEntity", at = @At("HEAD"), cancellable = true)
    private void plantz$fearPazZombies(LivingEntity villager, LivingEntity mob, CallbackInfoReturnable<Boolean> cir) {
        if (mob.getType().is(PazZombie.Companion.getZOMBIE_RAIDERS()) && mob.distanceToSqr(villager) <= 64.0) cir.setReturnValue(true);
    }
}
