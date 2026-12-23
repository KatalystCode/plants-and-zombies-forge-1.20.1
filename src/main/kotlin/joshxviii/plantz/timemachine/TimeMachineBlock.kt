package joshxviii.plantz.timemachine

import joshxviii.plantz.item.PazItems
import joshxviii.plantz.mail.PazMenus
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.StringRepresentable
import net.minecraft.world.Container
import net.minecraft.world.Containers
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.MenuProvider
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.BaseEntityBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.HorizontalDirectionalBlock
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.Rotation
import net.minecraft.world.level.block.SimpleWaterloggedBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.level.pathfinder.PathComputationType
import net.minecraft.world.level.storage.loot.LootParams
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import net.minecraftforge.network.NetworkHooks

// Ports of upstream block/{TimeMachineBlock, TimeMachineState}.kt, block/entity/TimeMachineBlockEntity.kt and inventory/TimeMachineMenu.kt.

enum class TimeMachineState : StringRepresentable {
    INACTIVE, BATTERY, ACTIVE;
    override fun getSerializedName(): String = name.lowercase()
}

/** With a charged Solar Battery in it and a redstone signal it opens a portal above, using up the Sun. Creative tab only with experimental features on, as upstream. */
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
class TimeMachineBlock(properties: Properties) : BaseEntityBlock(properties), SimpleWaterloggedBlock {
    companion object {
        val FACING = HorizontalDirectionalBlock.FACING
        val WATERLOGGED = BlockStateProperties.WATERLOGGED
        val LEVEL = BlockStateProperties.LEVEL
        val STATE: EnumProperty<TimeMachineState> = EnumProperty.create("time_machine_state", TimeMachineState::class.java)
        private val BASE: VoxelShape = box(0.0, 0.0, 0.0, 16.0, 6.0, 16.0)
        private val WITH_BATTERY: Map<Direction, VoxelShape> = Direction.Plane.HORIZONTAL.associateWith { d ->
            Shapes.or(BASE, box(4.0, 2.0, 4.0, 12.0, 13.0, 12.0).move(d.stepX * 0.25, 0.0, d.stepZ * 0.25)) }
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false).setValue(STATE, TimeMachineState.INACTIVE).setValue(LEVEL, 0)) }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, WATERLOGGED, STATE, LEVEL) }
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape =
        if (state.getValue(STATE) == TimeMachineState.INACTIVE) BASE else WITH_BATTERY.getValue(state.getValue(FACING))
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = TimeMachineBlockEntity(pos, state)
    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        if (type == PazItems.TIME_MACHINE_BLOCK_ENTITY.get()) BlockEntityTicker { l, _, _, be -> (be as TimeMachineBlockEntity).tick(l) } else null
    override fun use(state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hit: BlockHitResult): InteractionResult {
        if (!level.isClientSide) (level.getBlockEntity(pos) as? TimeMachineBlockEntity)?.let { NetworkHooks.openScreen(player as ServerPlayer, it, pos) }
        return InteractionResult.sidedSuccess(level.isClientSide)
    }
    /** The one on the other side can't be broken: you would never get home. */
    override fun getDestroyProgress(state: BlockState, player: Player, level: BlockGetter, pos: BlockPos): Float =
        if (TimeTravel.isTimeDimension(player.level().dimension())) 0f else super.getDestroyProgress(state, player, level, pos)
    override fun getDrops(state: BlockState, params: LootParams.Builder): List<ItemStack> =
        if (TimeTravel.isTimeDimension(params.level.dimension())) emptyList() else super.getDrops(state, params)
    override fun onRemove(state: BlockState, level: Level, pos: BlockPos, newState: BlockState, moved: Boolean) {
        if (!state.`is`(newState.block) && level is ServerLevel) (level.getBlockEntity(pos) as? TimeMachineBlockEntity)?.let { machine ->
            val battery = level.timeMachines().remove(machine)
            if (!battery.isEmpty) Containers.dropItemStack(level, pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble(), battery)
        }
        super.onRemove(state, level, pos, newState, moved)
    }
    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState = defaultBlockState().setValue(FACING, context.horizontalDirection)
        .setValue(WATERLOGGED, context.level.getFluidState(context.clickedPos).`is`(Fluids.WATER))
    override fun isPathfindable(state: BlockState, level: BlockGetter, pos: BlockPos, type: PathComputationType): Boolean = false
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    }
    override fun hasAnalogOutputSignal(state: BlockState): Boolean = state.getValue(LEVEL) > 0
    override fun getAnalogOutputSignal(state: BlockState, level: Level, pos: BlockPos): Int = if (state.getValue(STATE) == TimeMachineState.ACTIVE) state.getValue(LEVEL) else 0
}

/** Its one slot, for a Solar Battery, is shared with the machine on the other side (kept in TimeMachineManager). */
class TimeMachineBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(PazItems.TIME_MACHINE_BLOCK_ENTITY.get(), pos, state), MenuProvider, Container {
    fun tick(level: Level) { if (level is ServerLevel) level.timeMachines().register(this) }
    override fun getDisplayName(): Component = Component.translatable("block.plantz.time_machine")
    override fun createMenu(id: Int, inventory: Inventory, player: Player): AbstractContainerMenu = TimeMachineMenu(id, inventory, this)

    private val link: TimeMachineManager.Link? get() = (level as? ServerLevel)?.takeUnless { isRemoved }?.timeMachines()?.register(this)
    override fun getContainerSize(): Int = 1
    override fun getMaxStackSize(): Int = 1
    override fun isEmpty(): Boolean = getItem(0).isEmpty
    override fun getItem(slot: Int): ItemStack = link?.battery ?: ItemStack.EMPTY
    override fun removeItem(slot: Int, count: Int): ItemStack = getItem(0).split(count).also { setChanged() }
    override fun removeItemNoUpdate(slot: Int): ItemStack = getItem(0).also { link?.battery = ItemStack.EMPTY }
    override fun setItem(slot: Int, stack: ItemStack) {
        if (!stack.isEmpty && !canPlaceItem(slot, stack)) return
        link?.battery = stack
        setChanged()
    }
    override fun canPlaceItem(slot: Int, stack: ItemStack): Boolean = stack.`is`(PazItems.SUN_BATTERY.get())
    override fun stillValid(player: Player): Boolean = Container.stillValidBlockEntity(this, player)
    override fun clearContent() = setItem(0, ItemStack.EMPTY)
    override fun setChanged() { super.setChanged(); (level as? ServerLevel)?.timeMachines()?.setDirty() }

    internal fun applySharedState(newState: TimeMachineState, charge: Int, facing: Direction) {
        val level = level as? ServerLevel ?: return
        val old = blockState
        val new = old.setValue(TimeMachineBlock.STATE, newState).setValue(TimeMachineBlock.LEVEL, charge).setValue(TimeMachineBlock.FACING, facing)
        if (old != new) {
            val had = old.getValue(TimeMachineBlock.STATE) != TimeMachineState.INACTIVE; val has = newState != TimeMachineState.INACTIVE
            if (!had && has) playSound(SoundEvents.COPPER_PLACE, 1f) // 26.x copper bulb and crafter sounds
            else if (had && !has) playSound(SoundEvents.DISPENSER_DISPENSE, 1.2f)
            level.setBlock(blockPos, new, 3)
        }
        updatePortal(newState, facing)
    }
    private fun updatePortal(state: TimeMachineState, facing: Direction) {
        val level = level as? ServerLevel ?: return
        val portalPos = blockPos.above(2)
        val portal = level.getBlockState(portalPos)
        val isPortal = portal.block is TimePortalBlock
        if (state == TimeMachineState.ACTIVE) {
            if (isPortal) {
                if (portal.getValue(TimePortalBlock.FACING) != facing) level.setBlockAndUpdate(portalPos, portal.setValue(TimePortalBlock.FACING, facing))
                return
            }
            if (!portal.canBeReplaced()) return
            playSound(SoundEvents.BEACON_ACTIVATE, 1.9f)
            level.setBlockAndUpdate(portalPos, PazItems.TIME_PORTAL.get().defaultBlockState().setValue(TimePortalBlock.FACING, facing))
        } else if (isPortal) {
            playSound(SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1.7f)
            level.setBlockAndUpdate(portalPos, Blocks.AIR.defaultBlockState())
        }
    }
    private fun playSound(event: SoundEvent, pitch: Float) { level?.playSound(null, blockPos, event, SoundSource.BLOCKS, 1.0f, pitch) }
}

class TimeMachineMenu(id: Int, inventory: Inventory, private val machine: Container = SimpleContainer(1)) : AbstractContainerMenu(PazMenus.TIME_MACHINE.get(), id) {
    val batterySlot: Slot = addSlot(object : Slot(machine, 0, 42, 42) {
        override fun mayPlace(stack: ItemStack): Boolean = stack.`is`(PazItems.SUN_BATTERY.get())
        override fun getMaxStackSize(): Int = 1
    })
    init { PazMenus.standardSlots(inventory, 24, 101) { i, x, y -> addSlot(Slot(inventory, i, x, y)) } }
    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        val slot = slots[index]
        if (!slot.hasItem()) return ItemStack.EMPTY
        val stack = slot.item; val before = stack.copy()
        if (!(if (index == 0) moveItemStackTo(stack, 1, slots.size, true) else moveItemStackTo(stack, 0, 1, false))) return ItemStack.EMPTY
        if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY) else slot.setChanged()
        return before
    }
    override fun stillValid(player: Player): Boolean = machine.stillValid(player)
}
