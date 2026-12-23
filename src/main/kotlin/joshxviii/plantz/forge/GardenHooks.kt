package joshxviii.plantz.forge

import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazEntities
import joshxviii.plantz.api.SeedMutationData
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.pazResource
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerLevel
import net.minecraft.tags.TagKey
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.npc.VillagerProfession
import net.minecraft.world.entity.npc.VillagerTrades
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.trading.MerchantOffer
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.storage.loot.LootPool
import net.minecraft.world.level.storage.loot.entries.LootTableReference
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator
import net.minecraftforge.event.LootTableLoadEvent
import net.minecraftforge.event.entity.living.MobEffectEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import net.minecraftforge.event.village.VillagerTradesEvent
import net.minecraftforge.eventbus.api.Event
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.registries.DataPackRegistryEvent
import thedarkcolour.kotlinforforge.forge.FORGE_BUS
import thedarkcolour.kotlinforforge.forge.MOD_BUS

/** The gardening half's loader hooks: datapack registries, loot added to vanilla tables, farmer trades, effect immunities. */
object GardenHooks {
    private val CANNOT_HYPNOTIZE: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("cannot_be_hypnotized"))
    private val VILLAGE_HOUSES = setOf("desert", "plains", "savanna", "snowy", "taiga").map { "chests/village/village_${it}_house" }.toSet()
    private val INJECTED = setOf("gameplay/fishing/fish", "gameplay/fishing/treasure", "chests/bastion_treasure", "chests/bastion_other")

    fun register() {
        MOD_BUS.addListener(EventPriority.NORMAL, false, DataPackRegistryEvent.NewRegistry::class.java) {
            it.dataPackRegistry(SeedMutationData.REGISTRY, SeedMutationData.CODEC)
        }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, LootTableLoadEvent::class.java, ::onLootTable)
        FORGE_BUS.addListener(EventPriority.NORMAL, false, VillagerTradesEvent::class.java, ::onTrades)
        FORGE_BUS.addListener(EventPriority.NORMAL, false, MobEffectEvent.Applicable::class.java, ::onEffect)
        FORGE_BUS.addListener(EventPriority.LOW, false, PlayerInteractEvent.RightClickBlock::class.java, ::onCarve)
    }

    /** upstream PazLootTables.attemptInjection */
    private fun onLootTable(event: LootTableLoadEvent) {
        if (event.name.namespace != "minecraft") return
        val extra = when (event.name.path) {
            in VILLAGE_HOUSES -> "injection/chests/village_house"
            in INJECTED -> "injection/${event.name.path}"
            else -> return
        }
        event.table.addPool(LootPool.lootPool().name("plantz_injected").add(LootTableReference.lootTableReference(pazResource(extra)))
            .setBonusRolls(UniformGenerator.between(0f, 1f)).build())
    }

    /** upstream injects into minecraft:carve/pumpkin; 1.20.1 has no loot table for carving. */
    private fun onCarve(event: PlayerInteractEvent.RightClickBlock) {
        val level = event.level as? ServerLevel ?: return
        if (!event.itemStack.`is`(Items.SHEARS) || !level.getBlockState(event.pos).`is`(Blocks.PUMPKIN) || event.entity.isSecondaryUseActive) return
        if (level.random.nextFloat() < 0.055f) Block.popResource(level, event.pos.relative(event.face ?: return), SeedPacketItem.stackFor(PazEntities.PUMPKIN.get()))
    }

    private fun onEffect(event: MobEffectEvent.Applicable) {
        val effect = event.effectInstance.effect
        if (effect == PazEffects.HYPNOTIZE.get() && event.entity.type.`is`(CANNOT_HYPNOTIZE)) event.result = Event.Result.DENY
        if ((effect == PazEffects.CHILLED.get() || effect == PazEffects.FROZEN.get()) && !event.entity.canFreeze()) event.result = Event.Result.DENY
    }

    // farmer trades (upstream data/plantz/villager_trade/farmer)
    private fun RandomSource.roll(r: IntRange) = nextIntBetweenInclusive(r.first, r.last)
    private fun buys(emeralds: IntRange, sun: IntRange?, result: () -> ItemStack, uses: Int, xp: Int, discount: Float) = VillagerTrades.ItemListing { _, rnd ->
        MerchantOffer(ItemStack(Items.EMERALD, rnd.roll(emeralds)), sun?.let { ItemStack(PazItems.SUN.get(), rnd.roll(it)) } ?: ItemStack.EMPTY, result(), uses, xp, discount)
    }
    private fun onTrades(event: VillagerTradesEvent) {
        if (event.type != VillagerProfession.FARMER) return
        fun add(level: Int, t: VillagerTrades.ItemListing) { event.trades[level]?.add(t) }
        add(1) { _, _ -> MerchantOffer(ItemStack(PazItems.SUN.get(), 32), ItemStack(Items.EMERALD), 10, 5, 0.1f) }
        add(2, buys(10..15, 10..16, { ItemStack(PazItems.WATERING_CAN.get()) }, 3, 25, 0.3f))
        add(2, buys(1..2, null, { SeedPacketItem.stackFor(PazEntities.POTATO_MINE.get()) }, 10, 8, 0.2f))
        add(3, buys(12..20, 12..22, { ItemStack(PazItems.GARDENING_GLOVE.get()) }, 1, 15, 0.1f))
        add(3, buys(8..16, null, { SeedPacketItem.stackFor(PazEntities.CHERRY_BOMB.get()) }, 10, 8, 0.2f))
    }
}
