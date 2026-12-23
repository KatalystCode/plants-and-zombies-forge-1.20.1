package joshxviii.plantz.forge

import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.applyImpulse
import joshxviii.plantz.entity.projectile.ThrownSunBottle
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import net.minecraft.core.BlockSource
import net.minecraft.core.Direction
import net.minecraft.core.Position
import net.minecraft.core.dispenser.AbstractProjectileDispenseBehavior
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior
import net.minecraft.world.entity.EntitySelector
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.projectile.Projectile
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.DispenserBlock
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3

/** The dispenser part of upstream PazItems.initialize(). */
object PazDispensers {
    fun register() {
        // plants a seed packet in front of it, paid for by a Solar Battery attached to the dispenser
        DispenserBlock.registerBehavior(PazItems.SEED_PACKET.get(), object : DefaultDispenseItemBehavior() {
            override fun execute(source: BlockSource, stack: ItemStack): ItemStack {
                val facing = source.blockState.getValue(DispenserBlock.FACING)
                val turn = if (facing.axis.isHorizontal) facing else Direction.Plane.HORIZONTAL.getRandomDirection(source.level.random)
                if (SeedPacketItem.tryPlantFromDispenser(source.level, stack, source.pos, source.pos.relative(facing), facing, turn)) stack.shrink(1)
                return stack
            }
        })
        for (item in PazItems.BALLOONS) DispenserBlock.registerBehavior(item.value.get(), object : DefaultDispenseItemBehavior() {
            override fun execute(source: BlockSource, stack: ItemStack): ItemStack {
                val level = source.level
                val facing = source.blockState.getValue(DispenserBlock.FACING)
                val at = source.pos.relative(facing)
                val balloon = PazEntities.BALLOON.get().create(level) ?: return stack
                balloon.dyeColor = item.key
                balloon.moveTo(at.x + 0.5, at.y + 0.5, at.z + 0.5, 0f, 0f)
                balloon.applyImpulse(facing.stepX.toDouble(), facing.stepY.toDouble(), facing.stepZ.toDouble(), pow = 0.15f, uncertainty = 20.0f)
                if (!level.addFreshEntity(balloon)) { balloon.discard(); return stack }
                balloon.playSound(PazSounds.get("item.balloon.inflate"))
                stack.shrink(1)
                level.getEntitiesOfClass(LivingEntity::class.java, AABB(at), EntitySelector.NO_SPECTATORS)
                    .firstOrNull { it !is PazZombie || it.canEquipBalloons() }?.let { balloon.holder = it }
                return stack
            }
        })
        DispenserBlock.registerBehavior(PazItems.SUN_BOTTLE.get(), object : AbstractProjectileDispenseBehavior() {
            override fun getProjectile(level: Level, at: Position, stack: ItemStack): Projectile = ThrownSunBottle(PazEntities.THROWN_SUN_BOTTLE.get(), level).also {
                it.setPos(at.x(), at.y(), at.z()); it.item = stack }
            override fun getUncertainty(): Float = super.getUncertainty() * 0.5f
            override fun getPower(): Float = super.getPower() * 1.25f
        })
    }
}
