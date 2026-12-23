package joshxviii.plantz.entity.projectile

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEntities
import net.minecraft.core.particles.ItemParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.Level
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec2

/** Upstream entity/projectile/Pea.kt: a burning pea turns into a fire pea. */
class Pea : PazProjectile {
    constructor(type: EntityType<out Pea>, level: Level) : super(type, level)
    constructor(level: Level, owner: LivingEntity? = null, spawnOffset: Vec2 = Vec2.ZERO) :
        super(PazEntities.PEA.get(), level, owner, spawnOffset, PazDamageTypes.PLANT)

    override fun tick() {
        val level = level() as? ServerLevel
        if (level != null && isOnFire && !isRemoved) {
            val fire = PeaFire(level, owner as? LivingEntity)
            fire.moveTo(x, y, z, yRot, xRot)
            fire.deltaMovement = deltaMovement
            level.addFreshEntity(fire)
            discard()
            return
        }
        super.tick()
    }

    override fun onHit(hitResult: HitResult) {
        super.onHit(hitResult)
        spawnParticle(joshxviii.plantz.particles.PazParticleTypes.PEA_HIT.get())
    }
}
