package joshxviii.plantz

import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.forge.mixin.MobAccessor
import net.minecraft.core.registries.Registries
import net.minecraft.tags.TagKey
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal
import net.minecraft.world.entity.monster.ZombifiedPiglin
import net.minecraftforge.event.entity.EntityJoinLevelEvent

/**
 * Port of the entity-load hook in upstream PazEntities.initialize(): mobs in #plantz:attacks_plants hunt plants
 * (same priority as players) and bite collide-only plants (wall-nuts etc.) they bump into.
 */
object PazPlantTargeting {
    val ATTACKS_PLANTS: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("attacks_plants"))
    val ZOMBIE_ATTACK_ON_COLLIDE: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("zombie_attack_on_collide"))
    val IGNORED_BY_PLANT_ATTACKERS: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("ignored_by_plant_attackers"))

    fun onJoin(event: EntityJoinLevelEvent) {
        if (event.level.isClientSide) return
        val entity = event.entity as? Mob ?: return
        if (entity is net.minecraft.world.entity.PathfinderMob && entity.type.`is`(joshxviii.plantz.entity.zombie.PazZombie.ZOMBIE_RAIDERS) &&
            (entity as? joshxviii.plantz.entity.zombie.PazZombie)?.ignoresFlag != true) {
            (entity as MobAccessor).goalSelector.addGoal(1, joshxviii.plantz.ai.goal.PathfindToFlagGoal(entity))
            (entity as MobAccessor).goalSelector.addGoal(2, joshxviii.plantz.ai.goal.DestroyFlagGoal(entity))
        }
        if (entity is net.minecraft.world.entity.monster.Zombie)
            (entity as MobAccessor).targetSelector.addGoal(4, NearestAttackableTargetGoal(entity, joshxviii.plantz.entity.gnome.Gnome::class.java, 5, true, false, null))
        if (!entity.type.`is`(ATTACKS_PLANTS) || entity is ZombifiedPiglin) return
        val targets = (entity as MobAccessor).targetSelector
        targets.addGoal(0, object : NearestAttackableTargetGoal<Plant>(entity, Plant::class.java, 1, false, false, { target ->
            target.type.`is`(ZOMBIE_ATTACK_ON_COLLIDE) && entity.boundingBox.intersects(target.boundingBox.inflate(0.1))
        }) {
            override fun canContinueToUse(): Boolean {
                val current = entity.target ?: return false
                return super.canContinueToUse() && current.type.`is`(ZOMBIE_ATTACK_ON_COLLIDE) &&
                    entity.boundingBox.intersects(current.boundingBox.inflate(0.1))
            }
        })
        // same priority as player
        targets.addGoal(2, NearestAttackableTargetGoal(entity, Plant::class.java, 5, true, false) { target ->
            !target.type.`is`(IGNORED_BY_PLANT_ATTACKERS)
        })
    }
}
