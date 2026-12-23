package joshxviii.plantz.forge.mixin;

import joshxviii.plantz.item.PazItems;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ducky tube: 26.x WATER_MOVEMENT_EFFICIENCY at its maximum. 1.20.1 has the same formula, but only for Depth Strider (3 levels = full). */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentHelperMixin {
    @Inject(method = "getDepthStrider", at = @At("RETURN"), cancellable = true)
    private static void plantz$duckyTubeSwimming(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValue() < 3 && entity.getItemBySlot(EquipmentSlot.LEGS).is(PazItems.INSTANCE.getDUCKY_TUBE().get())) cir.setReturnValue(3);
    }
}
