// From upstream java/joshxviii/plantz/mixin/EntityMixin.java: skates make no footsteps.
package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.item.RailGrinding;
import joshxviii.plantz.entity.plant.WallNut;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "walkingStepSound", at = @At("HEAD"), cancellable = true)
    private void plantz$silentSkates(BlockPos pos, BlockState state, CallbackInfo ci) {
        if ((Object) this instanceof LivingEntity living && RailGrinding.isSkating(living)) ci.cancel();
    }

    /** #plantz:ignore_wallnut_collision: upstream asks the wall-nut who may pass, 1.20.1 asks the mover. */
    @Inject(method = "canCollideWith", at = @At("HEAD"), cancellable = true)
    private void plantz$passWallNuts(Entity other, CallbackInfoReturnable<Boolean> cir) {
        if (other instanceof WallNut && ((Entity) (Object) this).getType().is(WallNut.IGNORE_COLLISION)) cir.setReturnValue(false);
    }
}
