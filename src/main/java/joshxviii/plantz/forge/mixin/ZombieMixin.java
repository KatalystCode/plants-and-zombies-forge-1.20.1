// From upstream java/joshxviii/plantz/mixin/ZombieMixin.java: zombie leaders carry a Brainz Flag and bring a group.
package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.raid.ZombieLeaders;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Zombie.class)
public abstract class ZombieMixin {
    @Inject(method = "finalizeSpawn", at = @At("RETURN"))
    private void plantz$checkForLeader(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData group, CompoundTag tag, CallbackInfoReturnable<SpawnGroupData> cir) {
        ZombieLeaders.onSpawn((Zombie) (Object) this, level, reason);
    }
}
