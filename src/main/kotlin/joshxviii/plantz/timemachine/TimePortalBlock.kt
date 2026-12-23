package joshxviii.plantz.timemachine

import joshxviii.plantz.PazConfig
import joshxviii.plantz.item.PazItems
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.server.TickTask
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.block.BaseEntityBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.SimpleWaterloggedBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.entity.BlockEntityTicker
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.level.portal.PortalInfo
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.VoxelShape
import net.minecraftforge.common.util.ITeleporter
import java.util.WeakHashMap
import java.util.function.Function

/** The two dimensions of upstream PazWorldGen.kt, and going there. */
object TimeTravel {
    val TIME_SPACE: ResourceKey<Level> = ResourceKey.create(Registries.DIMENSION, joshxviii.plantz.pazResource("time_space"))
    val GNOME_SPACE: ResourceKey<Level> = ResourceKey.create(Registries.DIMENSION, joshxviii.plantz.pazResource("gnome_space"))
    @JvmStatic fun isTimeDimension(dimension: ResourceKey<Level>): Boolean = dimension == TIME_SPACE || dimension == GNOME_SPACE

    private class Stay(var lastTick: Long, var ticks: Int)
    private val inside = WeakHashMap<Entity, Stay>()

    /** 26.x has this in the Portal interface: wait like in a nether portal, then travel to the same place in the other dimension. */
    fun enter(entity: Entity, level: ServerLevel, pos: BlockPos) {
        if (!entity.canChangeDimensions() || entity.isPassenger || entity.isVehicle || !entity.isAlive) return
        if (entity.isOnPortalCooldown) { entity.setPortalCooldown(); return }
        val now = level.gameTime
        val stay = inside.getOrPut(entity) { Stay(now, 0) }
        if (stay.lastTick == now && stay.ticks > 0) return
        stay.ticks = if (now - stay.lastTick <= 1) stay.ticks + 1 else 1
        stay.lastTick = now
        val wait = if (entity is Player) (if (entity.abilities.instabuild) 0 else 80) else 0
        if (stay.ticks <= wait) return
        inside.remove(entity)
        entity.setPortalCooldown()
        val at = pos.immutable() // the caller reuses its position object
        // after this tick: the entity is in the middle of moving
        level.server.tell(TickTask(level.server.tickCount) { if (!entity.isRemoved && entity.level() === level) travel(entity, level, at) })
    }

    private fun travel(entity: Entity, level: ServerLevel, portalPos: BlockPos) {
        if (!PazConfig.EXPERIMENTAL_FEATURES_ENABLED) return
        val source = level.getBlockEntity(portalPos.below(2)) as? TimeMachineBlockEntity ?: return
        if (source.blockState.getValue(TimeMachineBlock.STATE) != TimeMachineState.ACTIVE) return
        val target = level.server.getLevel(if (isTimeDimension(level.dimension())) Level.OVERWORLD else TIME_SPACE) ?: return
        if (!level.timeMachines().createDestination(source, target)) return
        val moved = entity.changeDimension(target, object : ITeleporter {
            override fun getPortalInfo(e: Entity, to: ServerLevel, vanilla: Function<ServerLevel, PortalInfo>): PortalInfo = PortalInfo(e.position(), e.deltaMovement, e.yRot, e.xRot)
            override fun placeEntity(e: Entity, from: ServerLevel, to: ServerLevel, yaw: Float, reposition: Function<Boolean, Entity>): Entity = reposition.apply(false)
            override fun playTeleportSound(player: net.minecraft.server.level.ServerPlayer, from: ServerLevel, to: ServerLevel): Boolean = false
        })
        (moved ?: entity).setPortalCooldown()
    }
}

/** Port of upstream block/TimePortalBlock.kt: vanishes as soon as the machine below it stops. */
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
class TimePortalBlock(properties: Properties) : BaseEntityBlock(properties), SimpleWaterloggedBlock {
    companion object {
        val FACING = BlockStateProperties.FACING
        val WATERLOGGED = BlockStateProperties.WATERLOGGED
        private val ACROSS_X = box(0.0, 0.0, 7.0, 16.0, 16.0, 9.0)
        private val ACROSS_Z = box(7.0, 0.0, 0.0, 9.0, 16.0, 16.0)
        private val FLAT = box(0.0, 7.0, 0.0, 16.0, 9.0, 16.0)
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false)) }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, WATERLOGGED) }
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = TimePortalBlockEntity(pos, state)
    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        if (type == PazItems.TIME_PORTAL_BLOCK_ENTITY.get()) BlockEntityTicker { _, _, _, be -> (be as TimePortalBlockEntity).tickCount++ } else null
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState = defaultBlockState().setValue(FACING, context.horizontalDirection)
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape = when (state.getValue(FACING).axis) {
        Direction.Axis.Z -> ACROSS_X
        Direction.Axis.X -> ACROSS_Z
        else -> FLAT
    }
    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.INVISIBLE
    override fun entityInside(state: BlockState, level: Level, pos: BlockPos, entity: Entity) {
        // 26.x only counts the portal's own shape as inside
        if (level is ServerLevel && entity.boundingBox.intersects(getShape(state, level, pos, CollisionContext.empty()).bounds().move(pos))) TimeTravel.enter(entity, level, pos)
    }
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        val machine = level.getBlockState(pos.below(2))
        return if (machine.block !is TimeMachineBlock || machine.getValue(TimeMachineBlock.STATE) != TimeMachineState.ACTIVE) Blocks.AIR.defaultBlockState()
        else super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    }
}

class TimePortalBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(PazItems.TIME_PORTAL_BLOCK_ENTITY.get(), pos, state) {
    var tickCount = 0
    /** three blocks wide, so it must still be drawn when its own block is out of view */
    override fun getRenderBoundingBox(): net.minecraft.world.phys.AABB = net.minecraft.world.phys.AABB(blockPos).inflate(1.0)
}
