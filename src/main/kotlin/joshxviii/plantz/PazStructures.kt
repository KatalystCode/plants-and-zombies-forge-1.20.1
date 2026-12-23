package joshxviii.plantz

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.RegistryObject

/** Port addition: leaves out every column that stands in water, for the graveyard fences (they follow the ground, and water counts as ground there). */
object DryLandProcessor : StructureProcessor() {
    val CODEC: Codec<DryLandProcessor> = Codec.unit { DryLandProcessor }
    override fun getType(): StructureProcessorType<*> = PazStructures.DRY_LAND.get()
    override fun processBlock(level: LevelReader, offset: BlockPos, pos: BlockPos, raw: StructureTemplate.StructureBlockInfo, info: StructureTemplate.StructureBlockInfo,
                              settings: StructurePlaceSettings): StructureTemplate.StructureBlockInfo? {
        val placed = level is ServerLevel // /place in a finished world: the worldgen height maps are gone
        val surface = level.getHeight(if (placed) Heightmap.Types.WORLD_SURFACE else Heightmap.Types.WORLD_SURFACE_WG, info.pos().x, info.pos().z)
        val floor = level.getHeight(if (placed) Heightmap.Types.OCEAN_FLOOR else Heightmap.Types.OCEAN_FLOOR_WG, info.pos().x, info.pos().z)
        return if (surface > floor && !level.getFluidState(BlockPos(info.pos().x, surface - 1, info.pos().z)).isEmpty) null else info
    }
}

/** Port addition: takes the ground water out of the room first; 1.20.1 would keep it in every slab, stair and gravestone, from where it floods the crypt. */
object DrainProcessor : StructureProcessor() {
    val CODEC: Codec<DrainProcessor> = Codec.unit { DrainProcessor }
    override fun getType(): StructureProcessorType<*> = PazStructures.DRAIN.get()
    override fun processBlock(level: LevelReader, offset: BlockPos, pos: BlockPos, raw: StructureTemplate.StructureBlockInfo, info: StructureTemplate.StructureBlockInfo,
                              settings: StructurePlaceSettings): StructureTemplate.StructureBlockInfo {
        if (level is LevelAccessor && settings.boundingBox?.isInside(info.pos()) != false && !level.getFluidState(info.pos()).isEmpty) level.setBlock(info.pos(), Blocks.AIR.defaultBlockState(), 2 or 16)
        return info
    }
}

/** 26.x vanilla's place_on_ground tree decorator (leaf litter around the dead trees). */
class PlaceOnGroundDecorator(val tries: Int, val radius: Int, val height: Int, val state: BlockStateProvider) : TreeDecorator() {
    companion object {
        val CODEC: Codec<PlaceOnGroundDecorator> = RecordCodecBuilder.create { i -> i.group(
            Codec.intRange(1, 4096).optionalFieldOf("tries", 128).forGetter(PlaceOnGroundDecorator::tries),
            Codec.intRange(0, 64).optionalFieldOf("radius", 2).forGetter(PlaceOnGroundDecorator::radius),
            Codec.intRange(0, 64).optionalFieldOf("height", 1).forGetter(PlaceOnGroundDecorator::height),
            BlockStateProvider.CODEC.fieldOf("block_state_provider").forGetter(PlaceOnGroundDecorator::state),
        ).apply(i, ::PlaceOnGroundDecorator) }
    }
    override fun type(): TreeDecoratorType<*> = PazStructures.PLACE_ON_GROUND.get()
    override fun place(context: Context) {
        val logs = context.logs()
        if (logs.isEmpty()) return
        val bottom = logs.minOf { it.y }
        val trunk = logs.filter { it.y == bottom }
        val r = context.random()
        val at = BlockPos.MutableBlockPos()
        repeat(tries) {
            at.set(r.nextIntBetweenInclusive(trunk.minOf { it.x } - radius, trunk.maxOf { it.x } + radius), r.nextIntBetweenInclusive(bottom - height, bottom + height),
                r.nextIntBetweenInclusive(trunk.minOf { it.z } - radius, trunk.maxOf { it.z } + radius))
            if (context.isAir(at) && context.level().isStateAtPosition(at.below()) { s -> s.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) })
                context.setBlock(at.immutable(), state.getState(r, at))
        }
    }
}

object PazStructures {
    val PROCESSORS: DeferredRegister<StructureProcessorType<*>> = DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, "plantz")
    val DECORATORS: DeferredRegister<TreeDecoratorType<*>> = DeferredRegister.create(Registries.TREE_DECORATOR_TYPE, "plantz")
    val DRY_LAND: RegistryObject<StructureProcessorType<DryLandProcessor>> = PROCESSORS.register("dry_land") { DryLandType }
    val DRAIN: RegistryObject<StructureProcessorType<DrainProcessor>> = PROCESSORS.register("drain") { DrainType }
    val PLACE_ON_GROUND: RegistryObject<TreeDecoratorType<PlaceOnGroundDecorator>> = DECORATORS.register("place_on_ground") {
        @Suppress("UNCHECKED_CAST") // the constructor is private in 1.20.1
        TreeDecoratorType::class.java.getDeclaredConstructor(Codec::class.java).also { it.isAccessible = true }.newInstance(PlaceOnGroundDecorator.CODEC) as TreeDecoratorType<PlaceOnGroundDecorator>
    }
    private object DrainType : StructureProcessorType<DrainProcessor> { override fun codec(): Codec<DrainProcessor> = DrainProcessor.CODEC }
    private object DryLandType : StructureProcessorType<DryLandProcessor> { override fun codec(): Codec<DryLandProcessor> = DryLandProcessor.CODEC }
}
