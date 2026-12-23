package joshxviii.plantz.entity.projectile

import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.Sun
import joshxviii.plantz.item.PazItems
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.projectile.ThrowableItemProjectile
import net.minecraft.world.item.Item
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.LevelEvent
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3

/** Upstream entity/projectile/ThrownSunBottle.kt. */
class ThrownSunBottle(type: EntityType<out ThrownSunBottle>, level: Level) : ThrowableItemProjectile(type, level) {
    constructor(level: Level, thrower: LivingEntity) : this(PazEntities.THROWN_SUN_BOTTLE.get(), level) {
        owner = thrower
        setPos(thrower.x, thrower.y + thrower.eyeHeight * 0.75, thrower.z)
    }
    override fun getDefaultItem(): Item = PazItems.SUN_BOTTLE.get()
    override fun getGravity(): Float = 0.03f
    override fun onHit(hit: HitResult) {
        super.onHit(hit)
        val level = level() as? ServerLevel ?: return
        playSound(PazSounds.PLANT_GENERATE_SUN, 0.2f, 1.5f)
        level.levelEvent(LevelEvent.PARTICLES_SPELL_POTION_SPLASH, blockPosition(), -79907)
        val away = if (hit is BlockHitResult) Vec3.atLowerCornerOf(hit.direction.normal) else deltaMovement.scale(-1.0)
        Sun.awardWithDirection(level, hit.location, away, 8)
        discard()
    }
}
