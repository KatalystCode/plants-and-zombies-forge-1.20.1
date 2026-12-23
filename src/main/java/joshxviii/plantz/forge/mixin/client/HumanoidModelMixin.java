// From upstream java/joshxviii/plantz/mixin/client/HumanoidModelMixin.java, see HumanoidPoses.kt
package joshxviii.plantz.forge.mixin.client;

import joshxviii.plantz.client.HumanoidPoses;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
    @Unique private static final String SETUP = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V";
    @Unique private HumanoidPoses plantz$poses;

    @Inject(method = SETUP, at = @At("HEAD"))
    private void plantz$undoPose(LivingEntity entity, float walkPos, float walkSpeed, float age, float yaw, float pitch, CallbackInfo ci) {
        if (plantz$poses != null) plantz$poses.undo();
    }
    @Inject(method = SETUP, at = @At("TAIL"))
    private void plantz$pose(LivingEntity entity, float walkPos, float walkSpeed, float age, float yaw, float pitch, CallbackInfo ci) {
        if (plantz$poses == null) plantz$poses = new HumanoidPoses((HumanoidModel<?>) (Object) this);
        plantz$poses.apply(entity, walkPos, walkSpeed);
    }
}
