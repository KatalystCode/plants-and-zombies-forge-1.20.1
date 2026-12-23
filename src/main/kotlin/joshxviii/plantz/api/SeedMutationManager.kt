package joshxviii.plantz.api

import com.mojang.datafixers.util.Either
import com.mojang.serialization.Codec
import com.mojang.serialization.DataResult
import com.mojang.serialization.codecs.RecordCodecBuilder
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderSet
import net.minecraft.core.Registry
import net.minecraft.core.RegistryCodecs
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.storage.loot.LootParams
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets
import net.minecraft.world.level.storage.loot.parameters.LootContextParams
import net.minecraftforge.registries.ForgeRegistries
import java.util.Optional

/** Port of upstream api/SeedMutationManager.kt: what a plant gives when its seeds are ready. Data: data/<ns>/plantz/seed_mutation/<plant>.json. */
object SeedMutationManager {
    fun get(level: ServerLevel, type: EntityType<*>): SeedMutationData? =
        level.registryAccess().registry(SeedMutationData.REGISTRY).orElse(null)?.get(ForgeRegistries.ENTITY_TYPES.getKey(type))

    fun resolve(entity: Entity): List<ItemStack> {
        val level = entity.level() as? ServerLevel ?: return listOf(SeedPacketItem.stackFor(entity.type))
        val data = get(level, entity.type) ?: return listOf(SeedPacketItem.stackFor(entity.type))
        val random = level.random
        for (rule in data.mutations) if (rule.matches(level, entity.blockPosition(), random)) return rollResult(rule.result, entity, level, random)
        return listOf(SeedPacketItem.stackFor(entity.type))
    }

    private fun rollResult(result: SeedMutationResult, entity: Entity, level: ServerLevel, random: RandomSource): List<ItemStack> = when (result) {
        is SeedMutationResult.EntityTypeResult -> listOf(SeedPacketItem.stackFor(result.entityType))
        is SeedMutationResult.ItemStackResult -> listOf(ItemStack(result.item, result.count.roll(random)))
        is SeedMutationResult.LootTableResult -> {
            val params = LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, entity.position()).create(LootContextParamSets.CHEST)
            level.server.lootData.getLootTable(result.lootTable).getRandomItems(params)
        }
    }
}

data class SeedMutationData(val mutations: List<SeedMutationRule>) {
    companion object {
        val REGISTRY: ResourceKey<Registry<SeedMutationData>> = ResourceKey.createRegistryKey(pazResource("seed_mutation"))
        val CODEC: Codec<SeedMutationData> = RecordCodecBuilder.create { inst ->
            inst.group(
                SeedMutationRule.CODEC.listOf().fieldOf("mutations").forGetter { d: SeedMutationData -> d.mutations },
            ).apply(inst, ::SeedMutationData)
        }
    }
}

data class SeedMutationRule(
    val chance: Float, val biomes: Optional<HolderSet<Biome>>, val weather: Optional<WeatherPredicate>, val time: Optional<TimePredicate>, val result: SeedMutationResult,
) {
    fun matches(level: ServerLevel, pos: BlockPos, random: RandomSource): Boolean {
        if (random.nextFloat() >= chance) return false
        if (weather.isPresent && !weather.get().matches(level)) return false
        if (biomes.isPresent && !biomes.get().contains(level.getBiome(pos))) return false
        return !(time.isPresent && !time.get().matches(level))
    }
    companion object {
        val CODEC: Codec<SeedMutationRule> = RecordCodecBuilder.create { inst ->
            inst.group(
                Codec.FLOAT.optionalFieldOf("chance", 1f).forGetter { r: SeedMutationRule -> r.chance },
                RegistryCodecs.homogeneousList(Registries.BIOME).optionalFieldOf("biome").forGetter { r: SeedMutationRule -> r.biomes },
                WeatherPredicate.CODEC.optionalFieldOf("weather").forGetter { r: SeedMutationRule -> r.weather },
                TimePredicate.CODEC.optionalFieldOf("time").forGetter { r: SeedMutationRule -> r.time },
                SeedMutationResult.CODEC.fieldOf("result").forGetter { r: SeedMutationRule -> r.result },
            ).apply(inst, ::SeedMutationRule)
        }
    }
}

sealed interface SeedMutationResult {
    data class EntityTypeResult(val entityType: EntityType<*>) : SeedMutationResult
    data class ItemStackResult(val item: Item, val count: CountRange) : SeedMutationResult
    data class LootTableResult(val lootTable: ResourceLocation) : SeedMutationResult

    companion object {
        private val ITEM: Codec<ItemStackResult> = RecordCodecBuilder.create { inst ->
            inst.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter { r: ItemStackResult -> r.item },
                CountRange.CODEC.optionalFieldOf("count", CountRange(1, 1)).forGetter { r: ItemStackResult -> r.count },
            ).apply(inst, ::ItemStackResult)
        }
        private val LOOT: Codec<LootTableResult> = ResourceLocation.CODEC.fieldOf("loot_table").xmap(::LootTableResult, LootTableResult::lootTable).codec()
        private val OBJECT: Codec<SeedMutationResult> = Codec.either(ITEM, LOOT).xmap(
            { e -> e.map({ it }, { it }) },
            { r -> if (r is LootTableResult) Either.right(r) else Either.left(r as ItemStackResult) })
        val CODEC: Codec<SeedMutationResult> = Codec.either(BuiltInRegistries.ENTITY_TYPE.byNameCodec(), OBJECT).xmap(
            { e -> e.map({ EntityTypeResult(it) }, { it }) },
            { r -> if (r is EntityTypeResult) Either.left(r.entityType) else Either.right(r) })
    }
}

data class CountRange(val min: Int, val max: Int) {
    fun roll(random: RandomSource): Int = random.nextIntBetweenInclusive(min, max)
    companion object {
        private val RANGE: Codec<CountRange> = RecordCodecBuilder.create<CountRange> { inst ->
            inst.group(
                Codec.intRange(1, Int.MAX_VALUE).fieldOf("min").forGetter { r: CountRange -> r.min },
                Codec.intRange(1, Int.MAX_VALUE).fieldOf("max").forGetter { r: CountRange -> r.max },
            ).apply(inst, ::CountRange)
        }.flatXmap({ if (it.min <= it.max) DataResult.success(it) else DataResult.error { "Count range minimum must not exceed maximum" } }, { DataResult.success(it) })
        val CODEC: Codec<CountRange> = Codec.either(Codec.intRange(1, Int.MAX_VALUE), RANGE).xmap(
            { e -> e.map({ CountRange(it, it) }, { it }) },
            { r -> if (r.min == r.max) Either.left(r.min) else Either.right(r) })
    }
}

enum class WeatherPredicate {
    CLEAR, RAIN, THUNDER;
    fun matches(level: ServerLevel): Boolean = when (this) {
        CLEAR -> !level.isRaining
        RAIN -> level.isRaining && !level.isThundering
        THUNDER -> level.isThundering
    }
    companion object { val CODEC: Codec<WeatherPredicate> = Codec.STRING.xmap({ valueOf(it.uppercase()) }, { it.name.lowercase() }) }
}

sealed interface TimePredicate {
    fun matches(level: ServerLevel): Boolean
    data class Named(val day: Boolean) : TimePredicate { override fun matches(level: ServerLevel) = level.isDay == day }
    data class Range(val min: Int, val max: Int) : TimePredicate {
        override fun matches(level: ServerLevel): Boolean {
            val t = (level.dayTime % 24000L).toInt()
            return if (min <= max) t in min..max else t >= min || t <= max
        }
    }
    companion object {
        private val NAMED: Codec<Named> = Codec.STRING.xmap({ Named(it.equals("day", true)) }, { if (it.day) "day" else "night" })
        private val RANGE: Codec<Range> = RecordCodecBuilder.create { inst ->
            inst.group(Codec.INT.fieldOf("min").forGetter { r: Range -> r.min }, Codec.INT.fieldOf("max").forGetter { r: Range -> r.max }).apply(inst, ::Range)
        }
        val CODEC: Codec<TimePredicate> = Codec.either(NAMED, RANGE).xmap({ e -> e.map({ it }, { it }) },
            { p -> if (p is Named) Either.left(p) else Either.right(p as Range) })
    }
}
