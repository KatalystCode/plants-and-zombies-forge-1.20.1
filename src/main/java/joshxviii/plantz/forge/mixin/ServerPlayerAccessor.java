package joshxviii.plantz.forge.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Upstream reads player.seenCredits (public in 26.x): raids get harder once the End is beaten. */
@Mixin(ServerPlayer.class)
public interface ServerPlayerAccessor {
    @Accessor("seenCredits")
    boolean getSeenCreditsFlag();
}
