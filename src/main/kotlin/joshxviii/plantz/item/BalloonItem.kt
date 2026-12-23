package joshxviii.plantz.item

import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.BlockTags
import net.minecraft.world.InteractionResult
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.UseOnContext

/** Port of upstream item/BalloonItem.kt: inflates a balloon you hold; used on a fence it is tied there. */
class BalloonItem(properties: Properties, val color: DyeColor) : Item(properties) {
    override fun useOn(context: UseOnContext): InteractionResult {
        val level = context.level
        val pos = context.clickedPos
        val player = context.player ?: return InteractionResult.PASS
        if (level !is ServerLevel) return InteractionResult.SUCCESS
        val at = if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty) pos else pos.relative(context.clickedFace)
        val balloon = PazEntities.BALLOON.get().create(level) ?: return InteractionResult.FAIL
        balloon.dyeColor = color
        balloon.moveTo(at.x + 0.5, at.y.toDouble(), at.z + 0.5, 0f, 0f)
        if (!level.addFreshEntity(balloon)) return InteractionResult.FAIL
        if (level.getBlockState(pos).`is`(BlockTags.FENCES)) balloon.tieToFence(level, pos) else balloon.holder = player
        balloon.playSound(PazSounds.get("item.balloon.inflate"))
        if (!player.abilities.instabuild) context.itemInHand.shrink(1)
        return InteractionResult.CONSUME
    }

    companion object {
        fun stackFor(color: DyeColor): ItemStack = ItemStack(PazItems.BALLOONS.getValue(color).get())
    }
}
