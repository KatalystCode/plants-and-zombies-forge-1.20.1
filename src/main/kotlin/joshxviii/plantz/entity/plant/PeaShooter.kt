package joshxviii.plantz.entity.plant

import joshxviii.plantz.ai.goal.ProjectileAttackGoal
import joshxviii.plantz.entity.projectile.Pea
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.monster.Creeper
import joshxviii.plantz.PazEntities
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageTypes
import net.minecraft.world.entity.monster.Enemy
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.level.Level

/** Upstream entity/plant/PeaShooter.kt. Lightning turns it into an Electric Peashooter. */
class PeaShooter(type: EntityType<out Plant>, level: Level) : Plant(type, level) {
    override fun registerGoals() {
        super.registerGoals()
        this.goalSelector.addGoal(2, ProjectileAttackGoal(
            usingEntity = this, cooldownTime = 19,
            projectileFactory = { Pea(level(), this) },
            actionDelay = 3))
        this.targetSelector.addGoal(4, NearestAttackableTargetGoal(this, LivingEntity::class.java, 5, true, false) { target ->
            target !is Plant && target !is Creeper && (target is Zombie || (target is Enemy && isTame))
        })
    }

    override fun actuallyHurt(source: DamageSource, amount: Float) {
        super.actuallyHurt(source, amount)
        if (!level().isClientSide && isAlive && source.`is`(DamageTypes.LIGHTNING_BOLT)) convertToPlantType(PazEntities.ELECTRIC_PEA_SHOOTER.get())
    }
}
