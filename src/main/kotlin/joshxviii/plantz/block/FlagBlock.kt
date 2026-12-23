package joshxviii.plantz.block

import joshxviii.plantz.PazEffects
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.raid.ZombieRaid
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Difficulty
import net.minecraft.world.InteractionResult
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.BlockItem
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.item.context.UseOnContext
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import net.minecraft.world.level.block.state.properties.IntegerProperty
import net.minecraft.world.level.block.state.properties.RotationSegment
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.VoxelShape

/** Port of upstream block/FlagBlock.kt: the Brainz Flag and the Plantz Flag (raid centre, powers up plants around it). */
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class FlagBlock(properties: Properties) : BaseEntityBlock(properties) {
    companion object {
        val SHAPE: VoxelShape = box(4.0, 0.0, 4.0, 12.0, 16.0, 12.0)
        val ROTATION: IntegerProperty = BlockStateProperties.ROTATION_16
    }
    init { registerDefaultState(stateDefinition.any().setValue(ROTATION, 0)) }

    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape = SHAPE
    override fun getRenderShape(state: BlockState): RenderShape = RenderShape.MODEL
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = FlagBlockEntity(pos, state)
    override fun <T : BlockEntity> getTicker(level: Level, state: BlockState, type: BlockEntityType<T>): BlockEntityTicker<T>? =
        if (level.isClientSide) null else createTickerHelper(type, PazItems.FLAG_BLOCK_ENTITY.get()) { l, p, s, be -> be.tick(l as ServerLevel, p, s) }
    override fun rotate(state: BlockState, rotation: Rotation): BlockState = state.setValue(ROTATION, rotation.rotate(state.getValue(ROTATION), 16))
    override fun mirror(state: BlockState, mirror: Mirror): BlockState = state.setValue(ROTATION, mirror.mirror(state.getValue(ROTATION), 16))
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(ROTATION) }
    override fun getStateForPlacement(context: BlockPlaceContext): BlockState = defaultBlockState().setValue(ROTATION, RotationSegment.convertToSegment(context.rotation + 180.0f))
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState =
        if (dir == Direction.DOWN && !state.canSurvive(level, pos)) Blocks.AIR.defaultBlockState() else super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean = canSupportCenter(level, pos.below(), Direction.UP)
}

/** Flags are only placed while sneaking (upstream FlagItem). */
class FlagItem(block: Block, properties: Properties) : BlockItem(block, properties) {
    override fun useOn(context: UseOnContext): InteractionResult = if (context.player?.isShiftKeyDown == true) super.useOn(context) else InteractionResult.PASS
}

/** Port of upstream block/entity/FlagBlockEntity.kt. */
class FlagBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(PazItems.FLAG_BLOCK_ENTITY.get(), pos, state) {
    companion object {
        const val MAX_HEALTH = 40f
        const val HEAL_COOLDOWN_TIME = 360
        const val HEAL_TIME = 60
        const val MAX_FLAG_OMEN_DISTANCE = 24.0
        const val FLAG_POWER_RANGE = 5.0
    }
    var maxHealth: Float = MAX_HEALTH; private set
    var health: Float = MAX_HEALTH; private set(value) { field = value.coerceIn(0f, maxHealth) }
    private var tickCount = 0
    private var resetTime = 0
    private val isPlantz get() = blockState.`is`(PazItems.PLANTZ_FLAG.get())
    /** Upstream uses 0, which collides with other crack effects. */
    private val crackId get() = -1 - (blockPos.hashCode() and 0xFFFFFF)

    fun tick(level: ServerLevel, pos: BlockPos, state: BlockState) {
        if (tickCount++ == 0 && isPlantz)
            level.getEntitiesOfClass(Plant::class.java, AABB(pos).inflate(FLAG_POWER_RANGE)).forEach { it.updatePlantPower(true) }
        if (resetTime > 0 && --resetTime == 0) {
            health += maxHealth * 0.01f
            if (health >= maxHealth) level.destroyBlockProgress(crackId, pos, -1) else { level.destroyBlockProgress(crackId, pos, progress()); resetTime = HEAL_TIME }
            sync()
        }
        if (health <= 0) {
            if (isPlantz) level.addFreshEntity(ItemEntity(level, pos.x + 0.5, pos.y + 0.5, pos.z + 0.5, PazItems.BRAINZ_FLAG_ITEM.get().defaultInstance))
            level.destroyBlockProgress(crackId, pos, -1)
            level.destroyBlock(pos, false)
            return
        }
        if (health < maxHealth && tickCount % 20 == 0) level.destroyBlockProgress(crackId, pos, progress())
        if (isPlantz && tickCount % 10 == 0 && level.difficulty != Difficulty.PEACEFUL) replaceBadOmenEffect(level)
    }

    /** Bad Omen near a Plantz Flag becomes Zombie Omen; the raid starts when that runs out (30 s). */
    private fun replaceBadOmenEffect(level: ServerLevel) {
        for (player in level.getEntitiesOfClass(Player::class.java, AABB(blockPos).inflate(MAX_FLAG_OMEN_DISTANCE)) { it.hasEffect(MobEffects.BAD_OMEN) }) {
            val amplifier = player.getEffect(MobEffects.BAD_OMEN)?.amplifier ?: 0
            player.removeEffect(MobEffects.BAD_OMEN)
            player.addEffect(MobEffectInstance(PazEffects.ZOMBIE_OMEN.get(), 600, amplifier))
        }
    }

    fun hurt(amount: Float) {
        health -= amount
        resetTime = HEAL_COOLDOWN_TIME
        sync()
        val l = level as? ServerLevel ?: return
        l.destroyBlockProgress(crackId, blockPos, progress())
        l.playSound(null, blockPos, blockState.soundType.hitSound, SoundSource.BLOCKS, 1.0f, l.random.nextFloat() * 0.2f + 0.6f)
    }
    fun destroy() = hurt(maxHealth)

    fun setMaxHealth(isRaid: Boolean = false, refill: Boolean = false) {
        val newMax = if (isRaid) ZombieRaid.FLAG_MAX_HEALTH.toFloat() else MAX_HEALTH
        if (maxHealth == newMax && !refill) return
        maxHealth = newMax
        health = if (refill) newMax else health
        sync()
    }
    fun healthProgress(): Float = (health / maxHealth).coerceIn(0f, 1f)
    private fun progress(): Int = ((1f - healthProgress()) * 10f).toInt().coerceAtMost(9)
    private fun sync() { setChanged(); level?.sendBlockUpdated(blockPos, blockState, blockState, 3) }

    override fun saveAdditional(tag: CompoundTag) {
        super.saveAdditional(tag)
        tag.putFloat("health", health); tag.putFloat("max_health", maxHealth); tag.putInt("heal_reset_time", resetTime)
    }
    override fun load(tag: CompoundTag) {
        super.load(tag)
        maxHealth = if (tag.contains("max_health")) tag.getFloat("max_health") else MAX_HEALTH
        health = if (tag.contains("health")) tag.getFloat("health") else maxHealth
        resetTime = tag.getInt("heal_reset_time")
    }
    override fun getUpdatePacket(): ClientboundBlockEntityDataPacket = ClientboundBlockEntityDataPacket.create(this)
    override fun getUpdateTag(): CompoundTag = saveWithoutMetadata()
    /** the raid beam is as tall as the sky and visible from far away */
    override fun getRenderBoundingBox(): AABB = AABB(blockPos).expandTowards(0.0, 1024.0, 0.0).inflate(1.0)
}
