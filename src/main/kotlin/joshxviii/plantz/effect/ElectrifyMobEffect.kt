package joshxviii.plantz.effect

import joshxviii.plantz.PazDamageTypes
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazSounds
import joshxviii.plantz.hasSameRootOwner
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.TagKey
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.effect.MobEffectCategory
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.targeting.TargetingConditions
import net.minecraft.world.entity.monster.Enemy
import net.minecraftforge.event.entity.living.LivingHurtEvent

/**
 * Upstream effect/ElectrifyMobEffect.kt. Zaps the mob every 12 ticks in water, and electric hits chain to a nearby mob.
 * 1.20.1 MobEffect has no onMobHurt, so the chain runs from Forge's LivingHurtEvent (onHurt).
 */
class ElectrifyMobEffect(category: MobEffectCategory, color: Int) : PazMobEffect(category, color) {
    companion object {
        const val ZAP_INTERVAL: Int = 12
        const val ZAP_RANGE: Double = 3.0
        const val MIN_CHAIN_DAMAGE: Float = 0.25f
        val IS_ELECTRIC: TagKey<DamageType> = TagKey.create(Registries.DAMAGE_TYPE, joshxviii.plantz.pazResource("is_electric"))

        fun onHurt(event: LivingHurtEvent) {
            val mob = event.entity
            val level = mob.level() as? ServerLevel ?: return
            if (!mob.hasEffect(PazEffects.ELECTRIFIED.get())) return
            val source = event.source
            val damage = event.amount
            if (!source.`is`(IS_ELECTRIC) || damage < MIN_CHAIN_DAMAGE) return
            val root = source.entity
            val conditions = TargetingConditions.forNonCombat().ignoreLineOfSight().ignoreInvisibilityTesting().selector { e ->
                if (!e.isPickable || e == mob) return@selector false
                val isRootSource = root?.let { e.hasSameRootOwner(it) || it == e } ?: false
                val sameTeam = (e is Enemy && mob is Enemy) || (e !is Enemy && mob !is Enemy)
                val canHurt = (root as? LivingEntity)?.canAttack(e) ?: true
                e.hurtTime == 0 && !isRootSource && canHurt && sameTeam
            }
            val next = level.getNearbyEntities(LivingEntity::class.java, conditions, mob, mob.boundingBox.inflate(ZAP_RANGE)).randomOrNull() ?: return
            mob.getEffect(PazEffects.ELECTRIFIED.get())?.let { effect ->
                if (effect.amplifier > 0) {
                    val duration = if (effect.isInfiniteDuration) 300 else (effect.duration * 0.25f).toInt()
                    next.addEffect(MobEffectInstance(PazEffects.ELECTRIFIED.get(), duration.coerceAtMost(300), effect.amplifier - 1))
                }
            }
            zap(level, next, damage * 0.5f, root)
            root?.playSound(PazSounds.get("entity.projectile.electric_zap"))
            level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.arc(net.minecraft.world.phys.Vec3(next.getRandomX(0.2), next.randomY, next.getRandomZ(0.2)), 0xBDFDF5, 0.15f),
                mob.getRandomX(0.2), mob.randomY, mob.getRandomZ(0.2), 1, 0.0, 0.0, 0.0, 0.0)
        }

        private fun zap(level: ServerLevel, target: LivingEntity, damage: Float, cause: Entity? = null) {
            target.hurt(PazDamageTypes.source(level, PazDamageTypes.ZAP, cause, cause), damage)
            level.sendParticles(joshxviii.plantz.particles.PazParticleTypes.ELECTRIFIED.get(), target.x, target.y + target.bbHeight * 0.5, target.z, 10,
                target.bbWidth * 0.55, target.bbHeight * 0.25, target.bbWidth * 0.55, 0.0)
        }
    }

    override fun applyEffectTick(mob: LivingEntity, amplifier: Int) {
        val level = mob.level() as? ServerLevel ?: return
        if (mob.isInWater) zap(level, mob, 1.25f)
    }

    override fun isDurationEffectTick(duration: Int, amplifier: Int): Boolean = duration % ZAP_INTERVAL == 0
}
