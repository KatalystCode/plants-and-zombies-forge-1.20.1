package joshxviii.plantz.ai.pathfinding

import net.minecraft.core.BlockPos
import net.minecraft.world.entity.Mob
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.pathfinder.BlockPathTypes
import net.minecraft.world.level.pathfinder.FlyNodeEvaluator
import net.minecraft.world.level.pathfinder.Path
import net.minecraft.world.level.pathfinder.PathFinder
import net.minecraft.world.phys.Vec3
import kotlin.math.abs

// Port of upstream ai/pathfinding/{PazPathNavigation, GhostNodeEvaluator}.kt

/**
 * Advances the path once the mob is horizontally on top of the next node, ignoring the vertical distance.
 * Vanilla only advances within 1 block vertically, so mobs that can't control their height (floating in water,
 * hanging from balloons) would get stuck.
 */
fun Path.advanceIfHorizontallyReached(mob: Mob) {
    if (isDone) return
    val max = if (mob.bbWidth > 0.75f) mob.bbWidth / 2.0f else 0.75f - mob.bbWidth / 2.0f
    val node = nextNodePos
    if (abs(mob.x - (node.x + 0.5)) < max && abs(mob.z - (node.z + 0.5)) < max) advance()
}

/**
 * Port fix: Forge 1.20.1 measures "node reached" from node + (width + 1) / 2 instead of the block's centre (0.3 blocks off for a zombie),
 * while mobs walk to the centre. Together with PazMoveControl (no walking within 0.25 of the wanted spot) a zombie could stand still
 * for good, never close enough to go on. Measured from the centre here, as in 26.x.
 */
private fun Path.advanceIfReached(mob: Mob) {
    if (!isDone && abs(mob.y - nextNodePos.y) < 1.0) advanceIfHorizontallyReached(mob)
}

open class PazGroundPathNavigation(mob: Mob, level: Level) : GroundPathNavigation(mob, level) {
    override fun followThePath() {
        val path = path ?: return
        if (mob.isInWater) path.advanceIfHorizontallyReached(mob) else path.advanceIfReached(mob)
        if (path.isDone) return
        super.followThePath()
    }
}

open class PazWallClimberNavigation(mob: Mob, level: Level) : net.minecraft.world.entity.ai.navigation.WallClimberNavigation(mob, level) {
    override fun followThePath() {
        val path = path ?: return
        path.advanceIfReached(mob)
        if (path.isDone) return
        super.followThePath()
    }
}

open class PazFlyingPathNavigation(mob: Mob, level: Level) : FlyingPathNavigation(mob, level) {
    var passThroughBlocks: Boolean = false
        set(value) {
            field = value
            (nodeEvaluator as? GhostNodeEvaluator)?.passThroughBlocks = value
        }

    override fun createPathFinder(maxVisitedNodes: Int): PathFinder {
        // called from the superclass constructor: passThroughBlocks is still false here, its setter updates the evaluator
        this.nodeEvaluator = GhostNodeEvaluator()
        return PathFinder(this.nodeEvaluator, maxVisitedNodes)
    }

    override fun canMoveDirectly(startPos: Vec3, stopPos: Vec3): Boolean = passThroughBlocks || super.canMoveDirectly(startPos, stopPos)

    override fun followThePath() {
        val path = path ?: return
        path.advanceIfHorizontallyReached(mob)
        if (path.isDone) return
        super.followThePath()
    }
}

/** Treats solid blocks as open air while passThroughBlocks is set (Pirate Captain's ghost). */
class GhostNodeEvaluator : FlyNodeEvaluator() {
    var passThroughBlocks: Boolean = false
    override fun getBlockPathType(level: BlockGetter, x: Int, y: Int, z: Int): BlockPathTypes {
        val pos = BlockPos(x, y, z)
        if (passThroughBlocks && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty) return BlockPathTypes.OPEN
        return super.getBlockPathType(level, x, y, z)
    }
}
