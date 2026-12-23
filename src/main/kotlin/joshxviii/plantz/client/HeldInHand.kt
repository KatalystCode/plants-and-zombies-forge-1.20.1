package joshxviii.plantz.client

import com.mojang.blaze3d.vertex.PoseStack
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.InteractionHand
import net.minecraft.world.entity.HumanoidArm
import net.minecraft.world.item.ItemStack
import net.minecraftforge.client.extensions.common.IClientItemExtensions

/**
 * 26.x moves every used item into the hand before its use animation (ItemUseAnimation.hasCustomArmTransform = false).
 * 1.20.1 does nothing at all for CROSSBOW and TOOT_HORN, so such items would hang in front of the camera.
 */
interface HeldInHand : IClientItemExtensions {
    override fun applyForgeHandTransform(pose: PoseStack, player: LocalPlayer, arm: HumanoidArm, stack: ItemStack, partialTick: Float, equip: Float, swing: Float): Boolean {
        val usedArm = if (player.usedItemHand == InteractionHand.MAIN_HAND) player.mainArm else player.mainArm.opposite
        if (!player.isUsingItem || player.useItemRemainingTicks <= 0 || arm != usedArm) return false
        pose.translate(if (arm == HumanoidArm.RIGHT) 0.56f else -0.56f, -0.52f + equip * -0.6f, -0.72f)
        return true
    }
}
