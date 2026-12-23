package joshxviii.plantz.entity

import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.item.enchantment.ProtectionEnchantment
import net.minecraft.world.level.Explosion
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.sqrt

/** 26.x Level.explode with a SimpleExplosionDamageCalculator(explodesBlocks = false, knockback multiplier): vanilla's entity maths, no block damage. */
fun ServerLevel.blastEntities(exploder: Entity?, source: DamageSource, center: Vec3, radius: Float, knockback: Double = 1.0, particle: ParticleOptions = ParticleTypes.EXPLOSION) {
    val reach = radius * 2.0
    for (e in getEntities(exploder, AABB.ofSize(center, reach * 2 + 2, reach * 2 + 2, reach * 2 + 2)) { !it.ignoreExplosion() }) {
        val distance = sqrt(e.distanceToSqr(center)) / reach
        if (distance > 1.0) continue
        val away = Vec3(e.x, e.eyeY, e.z).subtract(center)
        if (away.lengthSqr() < 1.0E-8) continue
        val impact = (1.0 - distance) * Explosion.getSeenPercent(center, e)
        val hit = e.hurt(source, ((impact * impact + impact) / 2.0 * 7.0 * reach + 1.0).toFloat())
        if (!hit) continue // zombies ignore each other's blasts, so they are not thrown around either
        val push = if (e is LivingEntity) ProtectionEnchantment.getExplosionKnockbackAfterDampener(e, impact) else impact
        e.deltaMovement = e.deltaMovement.add(away.normalize().scale(push * knockback))
        e.hurtMarked = true
    }
    sendParticles(particle, center.x, center.y, center.z, 1, 0.0, 0.0, 0.0, 0.0)
}
