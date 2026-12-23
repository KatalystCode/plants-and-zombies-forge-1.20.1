package joshxviii.plantz.block

import joshxviii.plantz.item.PazItems
import joshxviii.plantz.mail.MailNetwork
import joshxviii.plantz.mail.MailboxManager
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.util.StringRepresentable
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.*
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.VoxelShape

enum class MailboxState(private val id: String) : StringRepresentable {
    INACTIVE("inactive"), HAS_MAIL("has_mail"), EJECTING("ejecting");
    override fun getSerializedName(): String = id
}

/** Port of upstream block/MailboxBlock.kt. */
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class MailboxBlock(properties: Properties, val color: net.minecraft.world.item.DyeColor = net.minecraft.world.item.DyeColor.WHITE) : BaseEntityBlock(properties) {
    companion object {
        val STATE: EnumProperty<MailboxState> = EnumProperty.create("mailbox_state", MailboxState::class.java)
        val FACING: DirectionProperty = BlockStateProperties.HORIZONTAL_FACING
        val FACE: EnumProperty<AttachFace> = BlockStateProperties.ATTACH_FACE
        val WATERLOGGED: BooleanProperty = BlockStateProperties.WATERLOGGED
        // 8 wide, 12 long, 8 high; on a wall 4 higher and 2 towards the wall
        private val FLOOR_Z = box(4.0, 0.0, 2.0, 12.0, 8.0, 14.0)
        private val FLOOR_X = box(2.0, 0.0, 4.0, 14.0, 8.0, 12.0)
        private val WALL = mapOf(Direction.NORTH to box(4.0, 4.0, 4.0, 12.0, 12.0, 16.0), Direction.SOUTH to box(4.0, 4.0, 0.0, 12.0, 12.0, 12.0),
            Direction.WEST to box(4.0, 4.0, 4.0, 16.0, 12.0, 12.0), Direction.EAST to box(0.0, 4.0, 4.0, 12.0, 12.0, 12.0))
    }
    init {
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FACE, AttachFace.FLOOR).setValue(WATERLOGGED, false).setValue(STATE, MailboxState.INACTIVE))
    }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, FACE, STATE, WATERLOGGED) }
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = MailboxBlockEntity(pos, state)
    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        createTickerHelper(type, PazItems.MAILBOX_BLOCK_ENTITY.get()) { l, p, s, be -> if (l is ServerLevel) be.serverTick(l) else be.clientTick(l, p) }

    override fun use(state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hit: BlockHitResult): InteractionResult {
        if (level is ServerLevel && player is ServerPlayer) (level.getBlockEntity(pos) as? MailboxBlockEntity)?.let { box ->
            if (!box.tryToGetMail(player)) MailNetwork.openMailbox(level, player, box)
        }
        return InteractionResult.sidedSuccess(level.isClientSide)
    }
    override fun setPlacedBy(level: Level, pos: BlockPos, state: BlockState, placer: net.minecraft.world.entity.LivingEntity?, stack: ItemStack) {
        if (stack.hasCustomHoverName()) (level.getBlockEntity(pos) as? MailboxBlockEntity)?.customName = stack.hoverName
    }
    override fun onRemove(state: BlockState, level: Level, pos: BlockPos, newState: BlockState, moved: Boolean) {
        if (!state.`is`(newState.block)) {
            (level.getBlockEntity(pos) as? MailboxBlockEntity)?.let { net.minecraft.world.Containers.dropContents(level, pos, it) }
            MailboxManager.unregister(level, pos)
        }
        super.onRemove(state, level, pos, newState, moved)
    }
    override fun hasAnalogOutputSignal(state: BlockState): Boolean = true
    override fun getAnalogOutputSignal(state: BlockState, level: Level, pos: BlockPos): Int =
        if (state.getValue(STATE) == MailboxState.HAS_MAIL) net.minecraft.world.inventory.AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos)) else 0

    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    override fun mirror(state: BlockState, mirror: Mirror): BlockState = state.rotate(mirror.getRotation(state.getValue(FACING)))
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState? {
        for (dir in context.nearestLookingDirections) {
            val state = if (dir.axis === Direction.Axis.Y) defaultBlockState().setValue(FACE, AttachFace.FLOOR).setValue(FACING, context.horizontalDirection.opposite)
                else defaultBlockState().setValue(FACE, AttachFace.WALL).setValue(FACING, dir.opposite)
            if (state.canSurvive(context.level, context.clickedPos)) return state.setValue(WATERLOGGED, context.level.getFluidState(context.clickedPos).`is`(Fluids.WATER))
        }
        return null
    }
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape {
        val facing = state.getValue(FACING)
        return if (state.getValue(FACE) == AttachFace.WALL) WALL.getValue(facing) else if (facing.axis == Direction.Axis.Z) FLOOR_Z else FLOOR_X
    }
    private fun outward(state: BlockState): Direction = if (state.getValue(FACE) == AttachFace.WALL) state.getValue(FACING) else Direction.UP
    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean {
        val out = outward(state); val behind = pos.relative(out.opposite)
        return if (out == Direction.UP) canSupportCenter(level, behind, Direction.UP) else level.getBlockState(behind).isFaceSturdy(level, behind, out)
    }
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return if (outward(state).opposite == dir && !state.canSurvive(level, pos)) Blocks.AIR.defaultBlockState() else super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    }
}

