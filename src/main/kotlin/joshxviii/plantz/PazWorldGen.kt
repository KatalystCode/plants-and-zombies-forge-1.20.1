package joshxviii.plantz

import net.minecraft.core.Holder
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.biome.Biome
import net.minecraft.world.level.biome.Climate
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.DecoratedPotBlockEntity
import net.minecraft.world.level.dimension.LevelStem
import net.minecraft.world.level.levelgen.LegacyRandomSource
import net.minecraft.world.level.levelgen.SurfaceRules
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement
import net.minecraft.world.level.levelgen.synth.SimplexNoise
import net.minecraft.world.level.storage.loot.LootParams
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets
import net.minecraft.world.level.storage.loot.parameters.LootContextParams
import net.minecraft.world.phys.Vec3
import net.minecraftforge.event.level.BlockEvent
import net.minecraftforge.eventbus.api.EventPriority
import thedarkcolour.kotlinforforge.forge.FORGE_BUS

/** Upstream PazWorldGen.kt + PazTerraBlender.kt: where the Graveyard goes and what its ground is made of. */
object PazWorldGen {
    @JvmField val GRAVEYARD: ResourceKey<Biome> = ResourceKey.create(Registries.BIOME, pazResource("graveyard"))
    @JvmStatic fun isGraveyard(biome: Holder<Biome>): Boolean = biome.`is`(GRAVEYARD)

    /**
     * Where the Graveyard lies. Upstream makes it a TerraBlender region with a climate range; that comes out as scraps of every size, a quarter of it under water.
     * Here it is whole patches instead, about 100 blocks across, on dry and fairly flat land with upstream's temperature and humidity: a bit under 1% of
     * the world, each around a Mausoleum. The overworld's own biome source is asked, so it needs no other mod and works in worlds with a biome list of their own (Terralith).
     * Only near the surface: below that the caves of whatever lies around it go on. All coordinates are biome cells of 4 blocks.
     */
    class Placement(val biome: Holder<Biome>, private val seed: Long, private val tombs: RandomSpreadStructurePlacement?) {
        private val edge = SimplexNoise(LegacyRandomSource(seed xor 0x706C616E747AL))
        /** one square of the world -> centre of its patch, or NONE */
        private val patches = java.util.concurrent.ConcurrentHashMap<Long, Long>()

        fun covers(x: Int, y: Int, z: Int, climate: Climate.Sampler): Boolean {
            val cx = Math.floorDiv(x, SQUARE); val cz = Math.floorDiv(z, SQUARE)
            val key = ChunkPos.asLong(cx, cz)
            val centre = patches[key] ?: find(cx, cz, climate).also { patches[key] = it }
            if (centre == NONE) return false
            val dx = (x - ChunkPos.getX(centre)).toDouble(); val dz = (z - ChunkPos.getZ(centre)).toDouble()
            val far = dx * dx + dz * dz
            if (far > MAX_RADIUS * MAX_RADIUS) return false
            val radius = RADIUS * (1.0 + 0.2 * edge.getValue(x / 16.0, z / 16.0))
            return far <= radius * radius && climate.sample(x, SEA_LEVEL, z).depth() >= DRY && climate.sample(x, y, z).depth() < DEPTH
        }
        private fun find(cx: Int, cz: Int, climate: Climate.Sampler): Long {
            val r = LegacyRandomSource(seed xor (cx * 341873128712L + cz * 132897987541L + 1649204715L))
            r.nextInt() // the first numbers of neighbouring seeds are alike
            val room = SQUARE - 2 * MAX_RADIUS
            repeat(64) {
                var x = cx * SQUARE + MAX_RADIUS + r.nextInt(room); var z = cz * SQUARE + MAX_RADIUS + r.nextInt(room)
                if (tombs != null) { // a patch this small would often miss the Mausoleum's grid: lay it around one of its places
                    val tomb = tombs.getPotentialStructureChunk(seed, x shr 2, z shr 2)
                    x = tomb.x * 4 + r.nextIntBetweenInclusive(-4, 4); z = tomb.z * 4 + r.nextIntBetweenInclusive(-4, 4)
                    if (x - cx * SQUARE !in MAX_RADIUS..SQUARE - MAX_RADIUS || z - cz * SQUARE !in MAX_RADIUS..SQUARE - MAX_RADIUS) return@repeat
                }
                if (fits(x, z, climate) && RING.count { (dx, dz) -> level(climate.sample(x + dx, SEA_LEVEL, z + dz)) } >= RING.size - 2) return ChunkPos.asLong(x, z)
            }
            return NONE
        }
        private fun fits(x: Int, z: Int, climate: Climate.Sampler): Boolean {
            val at = climate.sample(x, SEA_LEVEL, z)
            return level(at) && TEMPERATURE.distance(at.temperature()) == 0L && HUMIDITY.distance(at.humidity()) == 0L && INLAND.distance(at.continentalness()) == 0L
        }
        private fun level(at: Climate.TargetPoint) = at.depth() in DRY..GENTLE && FLAT.distance(at.erosion()) == 0L
    }
    private const val NONE = Long.MIN_VALUE
    private const val SQUARE = 160
    private const val RADIUS = 13
    private const val MAX_RADIUS = 16
    private const val SEA_LEVEL = 16
    private val RING = listOf(6, 12).flatMap { r -> (0 until 8).map { (Math.cos(it * Math.PI / 4) * r).toInt() to (Math.sin(it * Math.PI / 4) * r).toInt() } }
    private val DEPTH = Climate.quantizeCoord(0.2f)
    private const val DRY = 100L // the climate's depth at sea level tells how far the ground lies above it
    private val GENTLE = Climate.quantizeCoord(0.4f) // no mountain tops
    private val TEMPERATURE = Climate.Parameter.span(-0.45f, 0.55f)
    private val HUMIDITY = Climate.Parameter.span(-0.1f, 1.0f)
    private val INLAND = Climate.Parameter.span(0.03f, 1.0f)
    private val FLAT = Climate.Parameter.span(-0.2225f, 1.0f)

    /** before any world is loaded: tell the overworld's biome source about the Graveyard */
    private fun place(server: net.minecraft.server.MinecraftServer) {
        val source = server.registries().compositeAccess().registryOrThrow(Registries.LEVEL_STEM).get(LevelStem.OVERWORLD)?.generator()?.biomeSource as? GraveyardHolder ?: return
        val tombs = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).get(pazResource("graveyard_mausoleum"))?.placement() as? RandomSpreadStructurePlacement
        source.`plantz$graveyard` = Placement(server.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(GRAVEYARD), server.worldData.worldGenOptions().seed(), tombs)
    }

    /** Mycelium over dirt, put before whatever surface rules the world already has. Only touches our own biome. */
    private val GROUND: SurfaceRules.RuleSource by lazy {
        SurfaceRules.ifTrue(SurfaceRules.abovePreliminarySurface(), SurfaceRules.ifTrue(SurfaceRules.isBiome(GRAVEYARD), SurfaceRules.sequence(
            SurfaceRules.ifTrue(SurfaceRules.ON_FLOOR, SurfaceRules.ifTrue(SurfaceRules.waterBlockCheck(-1, 0), SurfaceRules.state(Blocks.MYCELIUM.defaultBlockState()))),
            SurfaceRules.ifTrue(SurfaceRules.UNDER_FLOOR, SurfaceRules.state(Blocks.DIRT.defaultBlockState())))))
    }
    @JvmStatic fun withGround(rules: SurfaceRules.RuleSource): SurfaceRules.RuleSource = SurfaceRules.sequence(GROUND, rules)

    fun register() {
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.server.ServerAboutToStartEvent::class.java) { place(it.server) }
        // 26.x pots can hold a loot table; the Mausoleum's keep theirs in the block entity's Forge data and spill it when broken
        FORGE_BUS.addListener(EventPriority.LOWEST, false, BlockEvent.BreakEvent::class.java) {
            val level = it.level as? ServerLevel ?: return@addListener
            val pot = level.getBlockEntity(it.pos) as? DecoratedPotBlockEntity ?: return@addListener
            val table = pot.persistentData.getString("plantz:LootTable").takeIf { t -> t.isNotEmpty() } ?: return@addListener
            pot.persistentData.remove("plantz:LootTable")
            val params = LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(it.pos)).withOptionalParameter(LootContextParams.THIS_ENTITY, it.player).create(LootContextParamSets.CHEST)
            level.server.lootData.getLootTable(net.minecraft.resources.ResourceLocation(table)).getRandomItems(params) { s -> Block.popResource(level, it.pos, s) }
        }
    }
}

/** Added to MultiNoiseBiomeSource by a mixin; null everywhere but in the overworld. */
interface GraveyardHolder { var `plantz$graveyard`: PazWorldGen.Placement? }
