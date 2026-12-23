package joshxviii.plantz.block

import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.WateringCanItem
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.HorizontalDirectionalBlock
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.SimpleWaterloggedBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.BooleanProperty
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.level.pathfinder.PathComputationType
import net.minecraft.world.level.storage.loot.LootParams
import net.minecraft.world.phys.shapes.BooleanOp
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape

/** 26.x Block.column(width, minY, maxY) */
private fun column(size: Double, minY: Double, maxY: Double): VoxelShape =
    Block.box(8 - size / 2, minY, 8 - size / 2, 8 + size / 2, maxY, 8 + size / 2)

/** What upstream's PlantPotBlock, ZenPlantPotBlock and WateringCanBlock have in common: they face the player and can be waterlogged. */
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
abstract class FacingWaterloggedBlock(properties: Properties, private val shape: VoxelShape) : HorizontalDirectionalBlock(properties), SimpleWaterloggedBlock {
    companion object {
        val FACING = HorizontalDirectionalBlock.FACING
        val WATERLOGGED: BooleanProperty = BlockStateProperties.WATERLOGGED
    }
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape = shape
    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, WATERLOGGED) }
    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? = defaultBlockState()
        .setValue(FACING, context.horizontalDirection.opposite)
        .setValue(WATERLOGGED, context.level.getFluidState(context.clickedPos).`is`(Fluids.WATER))
    override fun isPathfindable(state: BlockState, level: BlockGetter, pos: BlockPos, type: PathComputationType): Boolean = false
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    }
}

@Suppress("OVERRIDE_DEPRECATION")
class PlantPotBlock(properties: Properties) : FacingWaterloggedBlock(properties, SHAPE) {
    companion object {
        val SHAPE_INSIDE: VoxelShape = column(12.0, 6.0, 8.0)
        val SHAPE: VoxelShape = Shapes.or(column(12.0, 0.0, 6.0), Shapes.join(column(14.0, 6.0, 8.0), column(10.0, 6.0, 8.0), BooleanOp.ONLY_FIRST))
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false)) }
    override fun getInteractionShape(state: BlockState, level: BlockGetter, pos: BlockPos): VoxelShape = SHAPE_INSIDE
}

@Suppress("OVERRIDE_DEPRECATION")
class ZenPlantPotBlock(properties: Properties) : FacingWaterloggedBlock(properties, SHAPE) {
    companion object {
        val SHAPE_INSIDE: VoxelShape = column(12.0, 7.0, 9.0)
        val SHAPE: VoxelShape = Shapes.or(column(16.0, 0.0, 3.0), column(12.0, 3.0, 8.0),
            Shapes.join(column(14.0, 7.0, 9.0), column(10.0, 7.0, 9.0), BooleanOp.ONLY_FIRST))
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false)) }
    override fun getInteractionShape(state: BlockState, level: BlockGetter, pos: BlockPos): VoxelShape = SHAPE_INSIDE
}

@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
class WateringCanBlock(properties: Properties) : FacingWaterloggedBlock(properties, column(6.0, 0.0, 6.0)) {
    companion object {
        val HAS_WATER: BooleanProperty = BooleanProperty.create("has_water")
        val STORED_WATER: IntegerProperty = IntegerProperty.create("stored_water", 0, WateringCanItem.CAPACITY)
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false).setValue(HAS_WATER, false).setValue(STORED_WATER, 0)) }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, WATERLOGGED, HAS_WATER, STORED_WATER) }
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        val water = WateringCanItem.water(context.itemInHand)
        return super.getStateForPlacement(context)?.setValue(HAS_WATER, water > 0)?.setValue(STORED_WATER, water)
    }
    private fun asItem(state: BlockState) = ItemStack(PazItems.WATERING_CAN.get()).also { WateringCanItem.setWater(it, state.getValue(STORED_WATER)) }
    override fun getDrops(state: BlockState, params: LootParams.Builder): List<ItemStack> = listOf(asItem(state))
    override fun getCloneItemStack(level: BlockGetter, pos: BlockPos, state: BlockState): ItemStack = asItem(state)
    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean = canSupportCenter(level, pos.below(), Direction.UP)
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        val next = super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
        return if (state.canSurvive(level, pos)) next else Blocks.AIR.defaultBlockState()
    }
}
