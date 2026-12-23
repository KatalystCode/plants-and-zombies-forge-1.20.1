package joshxviii.plantz

import com.google.gson.JsonObject
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance
import net.minecraft.advancements.critereon.ContextAwarePredicate
import net.minecraft.advancements.critereon.DeserializationContext
import net.minecraft.advancements.critereon.SerializationContext
import net.minecraft.advancements.critereon.SimpleCriterionTrigger
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity

/** Port of upstream PazCriteria.kt + advancement/ (own advancement triggers). */
object PazCriteria {
    private val all = mutableListOf<SimpleCriterionTrigger<*>>()

    /** Fires whenever it is called. */
    class Check(name: String) : SimpleCriterionTrigger<Check.Instance>() {
        private val key = pazResource(name)
        override fun getId(): ResourceLocation = key
        override fun createInstance(json: JsonObject, player: ContextAwarePredicate, ctx: DeserializationContext) = Instance(key, player)
        fun trigger(player: Entity?) { if (player is ServerPlayer) trigger(player) { true } }
        class Instance(id: ResourceLocation, player: ContextAwarePredicate) : AbstractCriterionTriggerInstance(id, player)
    }
    /** Fires with a number that must match (exactly) or reach the JSON's [field]. */
    class Count(name: String, private val field: String, private val exact: Boolean) : SimpleCriterionTrigger<Count.Instance>() {
        private val key = pazResource(name)
        override fun getId(): ResourceLocation = key
        override fun createInstance(json: JsonObject, player: ContextAwarePredicate, ctx: DeserializationContext) =
            Instance(key, player, field, if (json.has(field)) json.get(field).asInt else null)
        fun trigger(player: ServerPlayer, n: Int) = trigger(player) { it.wanted == null || if (exact) it.wanted == n else it.wanted <= n }
        class Instance(id: ResourceLocation, player: ContextAwarePredicate, private val field: String, val wanted: Int?) : AbstractCriterionTriggerInstance(id, player) {
            override fun serializeToJson(ctx: SerializationContext): JsonObject = super.serializeToJson(ctx).also { if (wanted != null) it.addProperty(field, wanted) }
        }
    }
    private fun <T : SimpleCriterionTrigger<*>> T.add(): T = also { all += it }
    private fun check(name: String) = Check(name).add()

    val RAID_WAVE = Count("raid_wave", "wave_number", false).add()
    val BOWLING = Count("wallnut_bowling", "hit_count", false).add()
    private val BOSS_COUNT = Count("boss_defeat", "boss_defeats", true).add()
    val PLANT_POT_MINECART = check("plant_pot_minecart")
    val SEND_MAIL = check("send_mail")
    val RECEIVE_HERO_MAIL = check("receive_hero_mail")
    val RELOCATION = check("relocate")
    val GROW_SEEDS = check("grow_seeds")
    val GRAVE_BUSTER_BUST = check("grave_buster_bust")
    val DISCO_HYPNO = check("disco_hypno")
    val WIN_ZOMBIE_RAID = check("win_zombie_raid")
    val WIN_HARDEST_RAID = check("win_hardest_raid")

    /** Upstream BossDefeatTrigger: the n-th boss a player beats, counted on the boss_slayer advancement itself. */
    object BOSS_DEFEAT {
        fun trigger(player: ServerPlayer) {
            val slayer = player.server.advancements.getAdvancement(pazResource("boss_slayer")) ?: return
            BOSS_COUNT.trigger(player, player.advancements.getOrStartProgress(slayer).completedCriteria.count() + 1)
        }
    }
    fun register() { all.forEach { joshxviii.plantz.forge.mixin.CriteriaTriggersInvoker.`plantz$register`(it) } }
}
