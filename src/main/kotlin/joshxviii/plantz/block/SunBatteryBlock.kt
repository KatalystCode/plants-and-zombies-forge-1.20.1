package joshxviii.plantz.block

import joshxviii.plantz.PazSounds
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SunStorage
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.BaseEntityBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.HorizontalDirectionalBlock
import net.minecraft.world.level.block.Mirror
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.SimpleWaterloggedBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.AttachFace
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.level.pathfinder.PathComputationType
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.VoxelShape

/** Upstream block/SunBatteryBlock.kt: the placed Solar Battery. Attaches to any side, glows and gives a comparator signal by its charge. */
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
class SunBatteryBlock(properties: Properties) : BaseEntityBlock(properties), SimpleWaterloggedBlock {
    companion object {
        val FACE = BlockStateProperties.ATTACH_FACE
        val FACING = HorizontalDirectionalBlock.FACING
        val WATERLOGGED = BlockStateProperties.WATERLOGGED
        val LEVEL = BlockStateProperties.LEVEL
        private val SHAPES: Map<Direction, VoxelShape> = mapOf(
            Direction.UP to box(4.0, 0.0, 4.0, 12.0, 11.0, 12.0), Direction.DOWN to box(4.0, 5.0, 4.0, 12.0, 16.0, 12.0),
            Direction.NORTH to box(4.0, 4.0, 5.0, 12.0, 12.0, 16.0), Direction.SOUTH to box(4.0, 4.0, 0.0, 12.0, 12.0, 11.0),
            Direction.WEST to box(5.0, 4.0, 4.0, 16.0, 12.0, 12.0), Direction.EAST to box(0.0, 4.0, 4.0, 11.0, 12.0, 12.0))
        /** the way it points, away from the block it hangs on */
        fun connectedDirection(state: BlockState): Direction = when (state.getValue(FACE)) {
            AttachFace.CEILING -> Direction.DOWN
            AttachFace.FLOOR -> Direction.UP
            else -> state.getValue(FACING)
        }
    }
    init {
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FACE, AttachFace.FLOOR).setValue(WATERLOGGED, false).setValue(LEVEL, 0))
    }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, FACE, WATERLOGGED, LEVEL) }
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape = SHAPES.getValue(connectedDirection(state))
    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    override fun mirror(state: BlockState, mirror: Mirror): BlockState = state.rotate(mirror.getRotation(state.getValue(FACING)))
    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun isPathfindable(state: BlockState, level: BlockGetter, pos: BlockPos, type: PathComputationType): Boolean = false

    override fun use(state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hit: BlockHitResult): InteractionResult {
        val stack = player.getItemInHand(hand)
        if (!stack.`is`(PazItems.SUN.get())) return InteractionResult.PASS
        if (level.isClientSide) return InteractionResult.SUCCESS
        val battery = level.getBlockEntity(pos) as? SunBatteryBlockEntity ?: return InteractionResult.PASS
        if (battery.isFull()) return InteractionResult.FAIL
        battery.addSun(1)
        if (!player.abilities.instabuild) stack.shrink(1)
        return InteractionResult.CONSUME
    }

    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        val level = context.level; val pos = context.clickedPos
        for (dir in context.nearestLookingDirections) {
            val state = (if (dir.axis === Direction.Axis.Y) defaultBlockState()
                    .setValue(FACE, if (dir == Direction.UP) AttachFace.CEILING else AttachFace.FLOOR).setValue(FACING, context.horizontalDirection.opposite)
                else defaultBlockState().setValue(FACE, AttachFace.WALL).setValue(FACING, dir.opposite))
                .setValue(WATERLOGGED, level.getFluidState(pos).`is`(Fluids.WATER))
                .setValue(LEVEL, SunStorage.level(context.itemInHand))
            if (state.canSurvive(level, pos)) return state
        }
        return null
    }
    override fun setPlacedBy(level: Level, pos: BlockPos, state: BlockState, placer: LivingEntity?, stack: ItemStack) {
        (level.getBlockEntity(pos) as? SunBatteryBlockEntity)?.batteryItem = stack.copyWithCount(1)
    }
    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean {
        val out = connectedDirection(state)
        val support = pos.relative(out.opposite)
        return canSupportCenter(level, support, out)
    }
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return if (connectedDirection(state).opposite == dir && !state.canSurvive(level, pos)) Blocks.AIR.defaultBlockState()
        else super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    }

    // drops itself with its charge, but nothing for creative players
    override fun playerWillDestroy(level: Level, pos: BlockPos, state: BlockState, player: Player) {
        if (player.abilities.instabuild) (level.getBlockEntity(pos) as? SunBatteryBlockEntity)?.batteryItem = ItemStack.EMPTY
        super.playerWillDestroy(level, pos, state, player)
    }
    override fun onRemove(state: BlockState, level: Level, pos: BlockPos, newState: BlockState, moved: Boolean) {
        if (!state.`is`(newState.block)) (level.getBlockEntity(pos) as? SunBatteryBlockEntity)?.batteryItem?.let { if (!it.isEmpty) popResource(level, pos, it) }
        super.onRemove(state, level, pos, newState, moved)
    }
    override fun getCloneItemStack(level: BlockGetter, pos: BlockPos, state: BlockState): ItemStack =
        (level.getBlockEntity(pos) as? SunBatteryBlockEntity)?.batteryItem?.takeIf { !it.isEmpty }?.copy() ?: super.getCloneItemStack(level, pos, state)

    override fun hasAnalogOutputSignal(state: BlockState): Boolean = state.getValue(LEVEL) > 0
    override fun getAnalogOutputSignal(state: BlockState, level: Level, pos: BlockPos): Int = state.getValue(LEVEL)
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = SunBatteryBlockEntity(pos, state)
}

/** Upstream block/entity/SunBatteryBlockEntity.kt: keeps the battery item, and the sun in it. */
class SunBatteryBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(PazItems.SUN_BATTERY_BLOCK_ENTITY.get(), pos, state) {
    companion object {
        /** the battery that hangs on the block at [target] and holds at least [sun] */
        fun findAttached(level: Level, target: BlockPos, sun: Int = 0): SunBatteryBlockEntity? = Direction.values().firstNotNullOfOrNull { dir ->
            val pos = target.relative(dir)
            (level.getBlockEntity(pos) as? SunBatteryBlockEntity)?.takeIf { pos.relative(SunBatteryBlock.connectedDirection(it.blockState).opposite) == target && it.hasSun(sun) }
        }
    }
    var batteryItem: ItemStack = ItemStack(PazItems.SUN_BATTERY.get())
        set(value) { field = value; setChanged() }

    val storedSun: Int get() = SunStorage.stored(batteryItem)
    fun hasSun(amount: Int): Boolean = storedSun >= amount
    fun isFull(): Boolean = SunStorage.room(batteryItem) <= 0
    fun addSun(amount: Int) {
        SunStorage.set(batteryItem, storedSun + amount)
        level?.playSound(null, blockPos, PazSounds.SUN_PICKUP, SoundSource.BLOCKS, 0.1f, SunStorage.fraction(batteryItem) + 1.3f + (level!!.random.nextFloat() * 0.3f))
        updateLevel()
    }
    fun removeSun(amount: Int) { SunStorage.set(batteryItem, storedSun - amount); updateLevel() }
    private fun updateLevel() {
        setChanged()
        level?.setBlock(blockPos, blockState.setValue(SunBatteryBlock.LEVEL, SunStorage.level(batteryItem)), 3)
    }
    override fun saveAdditional(tag: CompoundTag) {
        super.saveAdditional(tag)
        if (!batteryItem.isEmpty) tag.put("BatteryItem", batteryItem.save(CompoundTag()))
    }
    override fun load(tag: CompoundTag) {
        super.load(tag)
        if (tag.contains("BatteryItem")) batteryItem = ItemStack.of(tag.getCompound("BatteryItem"))
    }
}
