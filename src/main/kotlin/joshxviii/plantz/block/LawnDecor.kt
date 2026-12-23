package joshxviii.plantz.block

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.util.StringRepresentable
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.LevelReader
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.EntityBlock
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.StateDefinition
import net.minecraft.world.level.block.state.properties.EnumProperty
import net.minecraft.world.level.gameevent.GameEvent
import net.minecraft.world.phys.BlockHitResult

/** Stands on the block below it and pops off without one. */
@Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
abstract class StandingDecorBlock(properties: Properties, height: Double) : FacingWaterloggedBlock(properties, box(5.0, 0.0, 5.0, 11.0, height, 11.0)) {
    override fun canSurvive(state: BlockState, level: LevelReader, pos: BlockPos): Boolean = canSupportCenter(level, pos.below(), Direction.UP)
    override fun updateShape(state: BlockState, dir: Direction, neighbour: BlockState, level: LevelAccessor, pos: BlockPos, neighbourPos: BlockPos): BlockState {
        val next = super.updateShape(state, dir, neighbour, level, pos, neighbourPos)
        return if (state.canSurvive(level, pos)) next else Blocks.AIR.defaultBlockState()
    }
}

/** Upstream block/LawnFlamingoBlock.kt. */
class LawnFlamingoBlock(properties: Properties) : StandingDecorBlock(properties, 14.0) {
    init { registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false)) }
}

/** Upstream block/GardenGnomeBlock.kt: click it to change its pose. */
@Suppress("OVERRIDE_DEPRECATION")
class GardenGnomeBlock(properties: Properties, color: GardenGnomeColor) : StandingDecorBlock(properties, 12.0), EntityBlock {
    companion object {
        val POSE: EnumProperty<GardenGnomePose> = EnumProperty.create("pose", GardenGnomePose::class.java)
        val COLOR: EnumProperty<GardenGnomeColor> = EnumProperty.create("color", GardenGnomeColor::class.java)
    }
    init {
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false)
            .setValue(POSE, GardenGnomePose.NONE).setValue(COLOR, color))
    }
    override fun createBlockStateDefinition(builder: StateDefinition.Builder<Block, BlockState>) { builder.add(FACING, WATERLOGGED, POSE, COLOR) }
    override fun use(state: BlockState, level: Level, pos: BlockPos, player: Player, hand: InteractionHand, hit: BlockHitResult): InteractionResult {
        if (!level.isClientSide) {
            level.playSound(null, pos, joshxviii.plantz.PazSounds.newer("minecraft:entity.copper_golem_become_statue", SoundEvents.COPPER_PLACE), SoundSource.BLOCKS) // 26.x copper golem statue sound
            level.setBlock(pos, state.setValue(POSE, state.getValue(POSE).next()), 3)
            level.gameEvent(player, GameEvent.BLOCK_CHANGE, pos)
        }
        return InteractionResult.sidedSuccess(level.isClientSide)
    }
    override fun newBlockEntity(pos: BlockPos, state: BlockState): BlockEntity = GardenGnomeBlockEntity(pos, state)
}

/** Holds nothing; it is there so the gnome gets drawn with its posed model. */
class GardenGnomeBlockEntity(pos: BlockPos, state: BlockState) : BlockEntity(joshxviii.plantz.item.PazItems.GARDEN_GNOME_BLOCK_ENTITY.get(), pos, state)

enum class GardenGnomeColor : StringRepresentable {
    RED, GREEN, BLUE, YELLOW, GOLDEN;
    override fun getSerializedName(): String = name.lowercase()
}

enum class GardenGnomePose : StringRepresentable {
    NONE, WAVE, RELAX, SIT, THINK;
    override fun getSerializedName(): String = name.lowercase()
    fun next(): GardenGnomePose = entries[(ordinal + 1) % entries.size]
}
