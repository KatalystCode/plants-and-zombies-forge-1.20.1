// The client half of ServerLevelMixin, or thrown things would jitter.
package joshxviii.plantz.forge.mixin.client;

import joshxviii.plantz.timemachine.SpaceRules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
    @Inject(method = "tickNonPassenger", at = @At("TAIL"))
    private void plantz$gnomeSpaceGravity(Entity entity, CallbackInfo ci) { SpaceRules.lighten(entity); }
}
