package joshxviii.plantz.block

import joshxviii.plantz.item.PazItems
import joshxviii.plantz.mail.MailCollectionBoxData
import joshxviii.plantz.mail.MailCollectionBoxMenu
import joshxviii.plantz.mail.MailNetwork
import joshxviii.plantz.mail.MailResult
import joshxviii.plantz.mail.MailboxManager
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.StringRepresentable
import net.minecraft.world.Containers
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.*
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.BooleanProperty
import net.minecraft.world.level.block.state.properties.DirectionProperty
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.VoxelShape

enum class CollectionBoxState(private val id: String) : StringRepresentable {
    OPEN("open"), CLOSED("closed");
    override fun getSerializedName(): String = id
}

/** Port of upstream block/MailCollectionBoxBlock.kt: sends its first stack to the chosen mailbox on every redstone pulse. */
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class MailCollectionBoxBlock(properties: Properties) : BaseEntityBlock(properties) {
    companion object {
        val STATE: EnumProperty<CollectionBoxState> = EnumProperty.create("state", CollectionBoxState::class.java)
        val FACING: DirectionProperty = BlockStateProperties.HORIZONTAL_FACING
        val WATERLOGGED: BooleanProperty = BlockStateProperties.WATERLOGGED
        private val SHAPE = box(1.0, 0.0, 1.0, 15.0, 16.0, 15.0)
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false).setValue(STATE, CollectionBoxState.CLOSED)) }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, STATE, WATERLOGGED) }
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = MailCollectionBoxEntity(pos, state)
    private fun box(level: BlockGetter, pos: BlockPos) = level.getBlockEntity(pos) as? MailCollectionBoxEntity

    override fun use(state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hit: BlockHitResult): InteractionResult {
        if (level is ServerLevel && player is ServerPlayer) box(level, pos)?.let { MailNetwork.openCollectionBox(level, player, it) }
        return InteractionResult.sidedSuccess(level.isClientSide)
    }
    override fun setPlacedBy(level: Level, pos: BlockPos, state: BlockState, placer: LivingEntity?, stack: ItemStack) {
        if (stack.hasCustomHoverName()) box(level, pos)?.customName = stack.hoverName
    }
    override fun onRemove(state: BlockState, level: Level, pos: BlockPos, newState: BlockState, moved: Boolean) {
        if (!state.`is`(newState.block)) { box(level, pos)?.let { Containers.dropContents(level, pos, it) }; level.updateNeighbourForOutputSignal(pos, this) }
        super.onRemove(state, level, pos, newState, moved)
    }
    override fun neighborChanged(state: BlockState, level: Level, pos: BlockPos, block: Block, from: BlockPos, moved: Boolean) {
        if (level.isClientSide) return
        val powered = level.hasNeighborSignal(pos)
        box(level, pos)?.let { if (powered && !it.wasPowered) it.trySendMail(); it.wasPowered = powered }
    }
    override fun hasAnalogOutputSignal(state: BlockState): Boolean = true
    override fun getAnalogOutputSignal(state: BlockState, level: Level, pos: BlockPos): Int = AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos))

    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    override fun mirror(state: BlockState, mirror: Mirror): BlockState = state.rotate(mirror.getRotation(state.getValue(FACING)))
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState = defaultBlockState().setValue(FACING, context.horizontalDirection.opposite)
        .setValue(WATERLOGGED, context.level.getFluidState(context.clickedPos).`is`(Fluids.WATER))
    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape = SHAPE
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    }
}

/** Port of upstream block/entity/MailCollectionBoxEntity.kt. */
class MailCollectionBoxEntity(pos: BlockPos, state: BlockState) : SimpleBoxEntity(PazItems.MAIL_COLLECTION_BOX_BLOCK_ENTITY.get(), pos, state, 10) {
    var selectedMailbox: BlockPos? = null
    var wasPowered = false
    override val openers = counter({ it is MailCollectionBoxMenu && it.container === this },
        { sound(SoundEvents.IRON_TRAPDOOR_OPEN, 0.3f, 1.2f); setState(CollectionBoxState.OPEN) },
        { sound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.3f, 1.2f); setState(CollectionBoxState.CLOSED) })
    fun openingData() = MailCollectionBoxData(blockPos, displayName, selectedMailbox)
    override fun getDefaultName(): Component = blockState.block.name
    override fun createMenu(id: Int, inventory: Inventory): AbstractContainerMenu = MailCollectionBoxMenu(id, inventory, openingData(), this)

    fun trySendMail() {
        val level = level as? ServerLevel ?: return
        val target = selectedMailbox ?: return
        val slot = items.indexOfFirst { !it.isEmpty }
        if (slot < 0) return
        when (MailboxManager.send(level, items[slot], target)) {
            MailResult.SUCCESS -> { setItem(slot, ItemStack.EMPTY); sound(SoundEvents.UI_LOOM_TAKE_RESULT, 0.05f, 1.2f); return }
            MailResult.DISCARDED -> { selectedMailbox = null; setChanged() }
            else -> {}
        }
        sound(SoundEvents.BARREL_CLOSE, 0.3f, 1.2f)
    }
    private fun setState(s: CollectionBoxState) { level?.let { l -> l.getBlockState(blockPos).let { if (it.block is MailCollectionBoxBlock) l.setBlock(blockPos, it.setValue(MailCollectionBoxBlock.STATE, s), 3) } } }
    private fun sound(event: SoundEvent, volume: Float, pitch: Float) { level?.let { it.playSound(null, blockPos, event, SoundSource.BLOCKS, volume, it.random.nextFloat() * 0.1f + pitch) } }
    override fun saveAdditional(tag: CompoundTag) {
        super.saveAdditional(tag)
        selectedMailbox?.let { tag.put("SelectedMailbox", NbtUtils.writeBlockPos(it)) }
        tag.putBoolean("WasPowered", wasPowered) // upstream forgets it, so a lever left on sends again after a reload
    }
    override fun load(tag: CompoundTag) {
        super.load(tag)
        selectedMailbox = if (tag.contains("SelectedMailbox")) NbtUtils.readBlockPos(tag.getCompound("SelectedMailbox")) else null
        wasPowered = tag.getBoolean("WasPowered")
    }
}
