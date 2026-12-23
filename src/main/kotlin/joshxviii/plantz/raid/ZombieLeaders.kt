package joshxviii.plantz.raid

import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.TagKey
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.level.ServerLevelAccessor

/** Vanilla's rare "leader" zombies hold a Brainz Flag (always dropped) and spawn with a group: where the first flag comes from. */
object ZombieLeaders {
    private val CAN_BE_LEADER: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("can_be_leader"))
    private const val BONUS_LEADER_CHANCE = 0.0015f
    private const val LEADER_GROUP_SIZE = 3
    /** 1.20.1 gives the bonus a random id, so it is recognised by name */
    private const val LEADER_BONUS = "Leader zombie bonus"

    @JvmStatic fun onSpawn(zombie: Zombie, level: ServerLevelAccessor, reason: MobSpawnType) {
        if (reason == MobSpawnType.REINFORCEMENT || reason == MobSpawnType.EVENT) return
        val bonus = zombie.getAttribute(Attributes.MAX_HEALTH)?.modifiers?.filter { it.name == LEADER_BONUS } ?: return
        if (!zombie.type.`is`(CAN_BE_LEADER)) {
            bonus.forEach { zombie.getAttribute(Attributes.MAX_HEALTH)!!.removeModifier(it) }
            zombie.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE)?.let { a -> a.modifiers.filter { it.name == LEADER_BONUS }.forEach { a.removeModifier(it) } }
            return
        }
        if (bonus.isEmpty() && level.random.nextFloat() >= BONUS_LEADER_CHANCE) return
        zombie.setItemSlot(EquipmentSlot.OFFHAND, PazItems.BRAINZ_FLAG_ITEM.get().defaultInstance)
        zombie.setDropChance(EquipmentSlot.OFFHAND, 1.0f)
        if (reason == MobSpawnType.NATURAL) spawnGroup(zombie, level.level)
    }

    private fun spawnGroup(leader: Zombie, level: ServerLevel) {
        var amount = LEADER_GROUP_SIZE
        val multi = level.getCurrentDifficultyAt(leader.blockPosition()).specialMultiplier
        if (multi > 0) repeat(3) { if (leader.random.nextFloat() < 0.3 * multi) amount++ }
        val around = leader.blockPosition()
        // after this spawn is done: natural spawning may still be running on a chunk that is being counted
        level.server.tell(net.minecraft.server.TickTask(level.server.tickCount + 1) {
            for (i in 0..amount) {
                val at = PazZombie.findSpawnPosition(level, around) ?: return@TickTask
                val zombie = PazZombie.rollZombieType(level.random).create(level) ?: return@TickTask
                zombie.moveTo(at.x + 0.5, at.y.toDouble(), at.z + 0.5, level.random.nextFloat() * 360f, 0f)
                zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.REINFORCEMENT, null, null)
                level.addFreshEntity(zombie)
            }
        })
    }
}
