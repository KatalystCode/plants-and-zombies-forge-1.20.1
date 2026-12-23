package joshxviii.plantz.block

import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.nbt.Tag
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.TagKey
import net.minecraft.util.Mth
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LightLayer
import net.minecraft.world.level.block.BaseEntityBlock
import net.minecraft.world.level.block.Block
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
import net.minecraft.world.level.material.FluidState
import net.minecraft.world.level.material.Fluids
import net.minecraft.world.level.pathfinder.PathComputationType
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import java.util.UUID

/** Port of upstream block/GravestoneBlock.kt: in the dark, with a player near, it keeps raising zombies. */
@Suppress("OVERRIDE_DEPRECATION")
class GravestoneBlock(properties: Properties) : BaseEntityBlock(properties), SimpleWaterloggedBlock {
    companion object {
        val FACING = HorizontalDirectionalBlock.FACING
        val WATERLOGGED = BlockStateProperties.WATERLOGGED
        private val ALONG_X: VoxelShape = Shapes.or(box(0.0, 0.0, 5.0, 16.0, 2.0, 11.0), box(2.0, 2.0, 6.0, 14.0, 16.0, 10.0))
        private val ALONG_Z: VoxelShape = Shapes.or(box(5.0, 0.0, 0.0, 11.0, 2.0, 16.0), box(6.0, 2.0, 2.0, 10.0, 16.0, 14.0))
    }
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false)) }

    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, WATERLOGGED) }
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape =
        if (state.getValue(FACING).axis == Direction.Axis.Z) ALONG_X else ALONG_Z
    override fun isPathfindable(state: BlockState, level: BlockGetter, pos: BlockPos, type: PathComputationType): Boolean =
        type == PathComputationType.WATER && state.getValue(WATERLOGGED)
    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(FACING, rotation.rotate(state.getValue(FACING)))
    override fun getFluidState(state: BlockState): FluidState = if (state.getValue(WATERLOGGED)) Fluids.WATER.getSource(false) else super.getFluidState(state)
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState = defaultBlockState()
        .setValue(FACING, context.horizontalDirection.opposite)
        .setValue(WATERLOGGED, context.level.getFluidState(context.clickedPos).`is`(Fluids.WATER))
    override fun updateShape(state: BlockState, dir: Direction, other: BlockState, level: LevelAccessor, pos: BlockPos, otherPos: BlockPos): BlockState {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        return super.updateShape(state, dir, other, level, pos, otherPos)
    }
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = GravestoneBlockEntity(pos, state)
    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        if (level.isClientSide || type != PazItems.GRAVESTONE_BLOCK_ENTITY.get()) null
        else BlockEntityTicker { l, p, _, be -> (be as GravestoneBlockEntity).serverTick(l as ServerLevel, p) }
}

/** Port of upstream block/entity/GravestoneBlockEntity.kt. */
class GravestoneBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(PazItems.GRAVESTONE_BLOCK_ENTITY.get(), pos, state) {
    companion object {
        private const val SPAWN_DELAY_MIN = 400
        private const val SPAWN_DELAY_MAX = 600
        private const val ZOMBIE_DETECTION_RADIUS = 32.0
        private const val MAX_TRACKED_ZOMBIES = 2
        private const val MAX_NEARBY_ZOMBIES = 3
        private val ACTIVATION_RANGE get() = joshxviii.plantz.PazConfig.GRAVESTONE_ACTIVATION_RANGE
        private val IGNORE_BRIGHTNESS = TagKey.create(Registries.BIOME, pazResource("gravestone_ignore_brightness"))
    }
    private var spawnDelay = SPAWN_DELAY_MIN
    private var ticksSinceLastSpawn = 0
    private val tracked = mutableSetOf<UUID>()

    override fun saveAdditional(tag: CompoundTag) {
        super.saveAdditional(tag)
        tag.put("tracked_zombies", ListTag().also { l -> tracked.forEach { l.add(NbtUtils.createUUID(it)) } })
    }
    override fun load(tag: CompoundTag) {
        super.load(tag)
        tracked.clear()
        tag.getList("tracked_zombies", Tag.TAG_INT_ARRAY.toInt()).forEach { tracked.add(NbtUtils.loadUUID(it)) }
    }

    fun serverTick(level: ServerLevel, pos: BlockPos) {
        if (ticksSinceLastSpawn++ < spawnDelay) return
        if (level.gameTime % 10 != 0L) return // once ready, look around twice a second instead of every tick
        // upstream only forgets zombies it can see are dead; one that despawned or was removed would block the grave for good
        if (tracked.removeIf { level.getEntity(it)?.isAlive != true }) setChanged()
        if (canSpawn(level, pos)) spawnZombie(level, pos)
    }

    private fun canSpawn(level: ServerLevel, pos: BlockPos): Boolean {
        val bright = level.isDay && level.getBrightness(LightLayer.SKY, pos) >= 7
        if (bright && !level.getBiome(pos).`is`(IGNORE_BRIGHTNESS)) return false
        if (level.difficulty == net.minecraft.world.Difficulty.PEACEFUL) return false
        val c = Vec3.atCenterOf(pos)
        level.getNearestPlayer(c.x, c.y, c.z, ACTIVATION_RANGE, true) ?: return false
        val near = level.getEntitiesOfClass(Zombie::class.java, AABB.ofSize(c, ZOMBIE_DETECTION_RADIUS, 16.0, ZOMBIE_DETECTION_RADIUS)) { it.isAlive }
        return tracked.size < MAX_TRACKED_ZOMBIES && near.size < MAX_NEARBY_ZOMBIES
    }

    private fun spawnZombie(level: ServerLevel, pos: BlockPos) {
        val at = PazZombie.findSpawnPosition(level, pos) ?: return
        val zombie = PazZombie.rollZombieType(level.random).create(level) ?: return
        zombie.moveTo(at.x + 0.5, at.y.toDouble(), at.z + 0.5, level.random.nextFloat() * 360f, 0f)
        zombie.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.REINFORCEMENT, null, null)
        if (!level.addFreshEntity(zombie)) return
        tracked.add(zombie.uuid)
        spawnDelay = Mth.randomBetweenInclusive(level.random, SPAWN_DELAY_MIN, SPAWN_DELAY_MAX)
        ticksSinceLastSpawn = 0
        setChanged()
        val c = Vec3.atCenterOf(pos)
        level.sendParticles(ParticleTypes.SOUL, c.x, c.y, c.z, 4, 0.25, 0.125, 0.25, 0.0)
        level.sendParticles(ParticleTypes.SOUL, at.x + 0.5, at.y + 0.5, at.z + 0.5, 3, 0.15, 0.0, 0.15, 0.0)
        level.playSound(null, pos, PazSounds.get("event.mob_effect.zombie_omen"), SoundSource.BLOCKS, 0.75f, 2.0f)
    }
}
