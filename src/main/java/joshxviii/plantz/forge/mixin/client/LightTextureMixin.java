package joshxviii.plantz.forge.mixin.client;

import joshxviii.plantz.client.GraveyardMood;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Dimmer, purple daylight in the Graveyard (26.x biome attributes sky_light_color and sky_light_factor). */
@Mixin(LightTexture.class)
public abstract class LightTextureMixin {
    @Redirect(method = "updateLightTexture", require = 0, at = @At(value = "INVOKE", remap = false,
        target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;adjustLightmapColors(Lnet/minecraft/client/multiplayer/ClientLevel;FFFFIILorg/joml/Vector3f;)V"))
    private void plantz$graveyardLight(DimensionSpecialEffects effects, ClientLevel level, float partial, float skyDarken, float sky, float block, int x, int y, Vector3f colors) {
        effects.adjustLightmapColors(level, partial, skyDarken, sky, block, x, y, colors);
        GraveyardMood.tint(colors, x, y);
    }
}
