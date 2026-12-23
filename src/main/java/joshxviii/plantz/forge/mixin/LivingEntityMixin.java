// From upstream java/joshxviii/plantz/mixin/LivingEntityMixin.java (only the parts the port needs so far).
package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.PazEffects;
import joshxviii.plantz.PazSounds;
import joshxviii.plantz.entity.plant.Plant;
import joshxviii.plantz.forge.EffectLook;
import joshxviii.plantz.forge.EffectLookHolder;
import joshxviii.plantz.WornPlantHolder;
import joshxviii.plantz.WornPlants;
import joshxviii.plantz.item.RailGrindHolder;
import joshxviii.plantz.item.RailGrindState;
import joshxviii.plantz.item.RailGrinding;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin implements EffectLookHolder, WornPlantHolder, RailGrindHolder {
    @Unique private int plantz$look;
    @Override public int getPlantz$effectLook() { return plantz$look; }
    @Override public void setPlantz$effectLook(int look) { plantz$look = look; }
    @Unique private int plantz$paintColor;
    @Override public int getPlantz$paint() { return plantz$paintColor; }
    @Override public void setPlantz$paint(int paint) { plantz$paintColor = paint; }
    @Unique private float[] plantz$pose;
    @Override public float[] getPlantz$frozenPose() { return plantz$pose; }
    @Override public void setPlantz$frozenPose(float[] pose) { plantz$pose = pose; }

    // roller skates: grinding along rails, and no friction
    @Unique private RailGrindState plantz$grind;
    @Override public RailGrindState getPlantz$grindState() { return plantz$grind; }
    @Override public void setPlantz$grindState(RailGrindState state) { plantz$grind = state; }
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void plantz$railGrind(Vec3 input, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        boolean mine = self instanceof Player player ? player.isLocalPlayer() : self.isControlledByLocalInstance();
        if (mine && RailGrinding.tick(self)) { self.calculateEntityAnimation(false); ci.cancel(); }
    }
    @ModifyVariable(method = "travel", index = 8, at = @At(value = "INVOKE_ASSIGN", target = "Lnet/minecraft/world/level/block/state/BlockState;getFriction(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/Entity;)F", remap = false))
    private float plantz$skateFriction(float friction) { return RailGrinding.friction((LivingEntity) (Object) this, friction); }

    // the plant worn in a Plant Pot Helmet is saved with its wearer
    @Unique private Plant plantz$worn;
    @Unique private CompoundTag plantz$packedPlant;
    @Override public Plant getPlantz$wornPlant() { return plantz$worn; }
    @Override public void setPlantz$wornPlant(Plant plant) { plantz$worn = plant; }
    @Override public CompoundTag getPlantz$pendingPlant() { return plantz$packedPlant; }
    @Override public void setPlantz$pendingPlant(CompoundTag tag) { plantz$packedPlant = tag; }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void plantz$saveWornPlant(CompoundTag tag, CallbackInfo ci) { WornPlants.save((LivingEntity) (Object) this, tag); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void plantz$loadWornPlant(CompoundTag tag, CallbackInfo ci) { WornPlants.load((LivingEntity) (Object) this, tag); }
    @Inject(method = "remove", at = @At("HEAD"))
    private void plantz$wearerRemoved(Entity.RemovalReason reason, CallbackInfo ci) { WornPlants.onWearerRemoved((LivingEntity) (Object) this); }

    @Inject(method = "onEffectAdded", at = @At("TAIL"))
    private void plantz$lookAdded(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        EffectLook.update(self, null);
        if (!self.level().isClientSide && effect.getEffect() == PazEffects.INSTANCE.getZOMBIE_OMEN().get()) // 26.x withSoundOnAdded
            self.level().playSound(null, self.getX(), self.getY(), self.getZ(), PazSounds.INSTANCE.get("event.mob_effect.zombie_omen"), self.getSoundSource(), 1f, 1f);
    }
    @Inject(method = "tickEffects", at = @At("TAIL"))
    private void plantz$effectParticles(CallbackInfo ci) { if (((LivingEntity) (Object) this).level().isClientSide) EffectLook.particleTick((LivingEntity) (Object) this); }
    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true)
    private void plantz$stuck(CallbackInfo ci) { if (!EffectLook.canJump((LivingEntity) (Object) this)) ci.cancel(); }
    @Inject(method = "onEffectUpdated", at = @At("TAIL"))
    private void plantz$lookUpdated(MobEffectInstance effect, boolean forced, Entity source, CallbackInfo ci) { EffectLook.update((LivingEntity) (Object) this, null); }
    @Inject(method = "onEffectRemoved", at = @At("TAIL"))
    private void plantz$lookRemoved(MobEffectInstance effect, CallbackInfo ci) { EffectLook.update((LivingEntity) (Object) this, effect.getEffect()); }

    @Inject(method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("RETURN"), cancellable = true)
    private void plantz$noStopAttackingEffects(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        MobEffect hypno = PazEffects.INSTANCE.getHYPNOTIZE().get();
        if (self.hasEffect(PazEffects.INSTANCE.getFROZEN().get()) || self.hasEffect(PazEffects.INSTANCE.getBUTTERED().get())) cir.setReturnValue(false);
        if (self.hasEffect(hypno) && (target instanceof Plant || target instanceof Player || target.hasEffect(hypno))) cir.setReturnValue(false);
    }

    /** upstream: hitting a shield doesn't push the attacker back */
    @Inject(method = "blockedByShield", at = @At("HEAD"), cancellable = true)
    private void plantz$noKnockbackFromShields(LivingEntity defender, CallbackInfo ci) { ci.cancel(); }
}
