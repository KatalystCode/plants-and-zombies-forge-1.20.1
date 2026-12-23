package joshxviii.plantz.timemachine

import joshxviii.plantz.entity.projectile.PazProjectile
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.ExperienceOrb
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeModifier
import net.minecraft.world.entity.item.FallingBlockEntity
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.item.PrimedTnt
import net.minecraft.world.entity.projectile.AbstractArrow
import net.minecraft.world.entity.projectile.ThrowableProjectile
import net.minecraft.world.level.block.BedBlock
import net.minecraftforge.common.ForgeMod
import net.minecraftforge.event.entity.EntityJoinLevelEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import java.util.UUID

/** What 26.x writes in the dimension type or in one getGravity(), 1.20.1 needs code for. */
object SpaceRules {
    private const val KEPT = 0.25 // gravity left in Gnome Space
    private val LOW_GRAVITY = AttributeModifier(UUID.nameUUIDFromBytes("plantz:gnome_space".toByteArray()), "plantz:gnome_space", KEPT - 1.0, AttributeModifier.Operation.MULTIPLY_TOTAL)

    fun onJoin(event: EntityJoinLevelEvent) {
        if (event.level.isClientSide) return
        val gravity = (event.entity as? LivingEntity)?.getAttribute(ForgeMod.ENTITY_GRAVITY.get()) ?: return
        gravity.removeModifier(LOW_GRAVITY)
        if (event.level.dimension() == TimeTravel.GNOME_SPACE) gravity.addTransientModifier(LOW_GRAVITY)
    }

    private fun gravityOf(e: Entity): Double = when (e) {
        is ItemEntity, is FallingBlockEntity, is PrimedTnt -> 0.04
        is ExperienceOrb -> 0.03
        is AbstractArrow -> 0.05
        is PazProjectile -> e.getDefaultGravity()
        is ThrowableProjectile -> 0.03
        else -> 0.0
    }
    /** things without attributes: give most of this tick's fall back */
    @JvmStatic fun lighten(e: Entity) {
        if (e.level().dimension() != TimeTravel.GNOME_SPACE || e is LivingEntity || e.isNoGravity || e.onGround() || e.isPassenger) return
        val back = gravityOf(e) * (1 - KEPT)
        if (back > 0 && e.deltaMovement.y != 0.0) e.deltaMovement = e.deltaMovement.add(0.0, back, 0.0)
    }

    /** beds do nothing there, not even explode */
    fun onUseBlock(event: PlayerInteractEvent.RightClickBlock) {
        if (event.isCanceled || !TimeTravel.isTimeDimension(event.level.dimension()) || event.level.getBlockState(event.pos).block !is BedBlock) return
        if (event.entity.isSecondaryUseActive && !event.itemStack.isEmpty) return
        event.isCanceled = true
        event.cancellationResult = InteractionResult.sidedSuccess(event.level.isClientSide)
    }
}
