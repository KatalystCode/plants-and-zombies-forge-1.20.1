package joshxviii.plantz.ai.goal

import joshxviii.plantz.entity.plant.ExplosivePlant
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.level.gameevent.GameEvent
import java.util.EnumSet
import java.util.function.Predicate

/** Upstream ai/goal/ExplodeGoal.kt (verbatim logic). */
class ExplodeGoal(
    private val explosiveEntity: ExplosivePlant,
    val explosionRadius: Float = 2.5f,
    val sound: SoundEvent = SoundEvents.GENERIC_EXPLODE,
    val startSound: SoundEvent? = SoundEvents.CREEPER_PRIMED, // null = upstream SoundEvents.EMPTY
    val destroyBlocks: Boolean = false,
    val activateRange: Double = 3.0,
    val actionPredicate: Predicate<PathfinderMob> = Predicate { true },
    val actionEndEffect: () -> Unit = {},
) : Goal() {
    companion object { private const val DISTANCE_SQR = 49.0 }
    private var target: LivingEntity? = null

    init {
        explosiveEntity.cooldown = 20
        flags = EnumSet.of(Flag.MOVE)
    }

    override fun canUse(): Boolean {
        if (explosiveEntity.cooldown > 0) return false
        if (!actionPredicate.test(explosiveEntity)) return false
        if (explosiveEntity.swellDir >= 0) return true
        if (explosiveEntity.isAsleep || explosiveEntity.isGrowingSeeds) return false
        target = explosiveEntity.target
        target?.let {
            return (!it.isDeadOrDying && explosiveEntity.distanceToSqr(it) < activateRange * activateRange) || explosiveEntity.swell > 0
        }
        return false
    }

    override fun start() { explosiveEntity.navigation.stop() }
    override fun stop() { target = null; explosiveEntity.swellDir = -1 }
    override fun requiresUpdateEveryTick(): Boolean = true

    override fun tick() {
        val t = target
        if (explosiveEntity.swellDir != 2) explosiveEntity.swellDir = when {
            t == null -> -1
            t.isDeadOrDying -> -1
            explosiveEntity.distanceToSqr(t) > DISTANCE_SQR -> -1
            !explosiveEntity.canAttack(t) -> -1
            else -> 1
        }
        if (explosiveEntity.swellDir > 0 && explosiveEntity.swell == 0) {
            startSound?.let { snd -> explosiveEntity.playSound(snd, 1.0f, 1f + (1 - explosiveEntity.getMaxSwellTime() / 30)) }
            explosiveEntity.gameEvent(GameEvent.PRIME_FUSE)
        }
        if (explosiveEntity.swell == explosiveEntity.getMaxSwellTime()) {
            actionEndEffect()
            explosiveEntity.explode(explosionRadius, sound, destroyBlocks)
        }
    }
}
