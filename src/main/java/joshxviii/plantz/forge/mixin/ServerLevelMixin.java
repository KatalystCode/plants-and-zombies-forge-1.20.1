// Stands in for upstream's EntityMixin.getGravity in Gnome Space, for everything that has no gravity attribute in 1.20.1.
package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.timemachine.SpaceRules;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
    @Inject(method = "tickNonPassenger", at = @At("TAIL"))
    private void plantz$gnomeSpaceGravity(Entity entity, CallbackInfo ci) { SpaceRules.lighten(entity); }
}
