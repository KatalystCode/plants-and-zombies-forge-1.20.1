package joshxviii.plantz.forge.mixin.client;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Lets a renderer swap between its adult and baby model (upstream 26.x renderers take both models). */
@Mixin(LivingEntityRenderer.class)
public interface LivingEntityRendererAccessor {
    @Accessor("model") @Mutable
    void plantz$setModel(EntityModel<?> model);
    @Accessor("layers")
    java.util.List<?> plantz$getLayers();
}
