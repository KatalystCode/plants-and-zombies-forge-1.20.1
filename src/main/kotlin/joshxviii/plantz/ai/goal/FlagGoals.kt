package joshxviii.plantz.ai.goal

import joshxviii.plantz.PazEffects
import joshxviii.plantz.attackRange
import joshxviii.plantz.block.FlagBlockEntity
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.raid.ZombieRaid
import joshxviii.plantz.raid.ZombieRaids
import joshxviii.plantz.raid.getZombieRaids
import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.PathfinderMob
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.ai.goal.Goal
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.pathfinder.Path
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import java.util.EnumSet
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// Ports of upstream ai/goal/{PathfindToFlagGoal, DestroyFlagGoal}.kt.

private fun PathfinderMob.near(target: LivingEntity, plus: Double = 0.0): Boolean = (attackRange() + plus).let { target.distanceToSqr(this) <= it * it }
private fun PathfinderMob.isPlantzFlag(pos: BlockPos) = level().getBlockState(pos).`is`(PazItems.PLANTZ_FLAG.get())
private val PathfinderMob.hypnotized get() = hasEffect(PazEffects.HYPNOTIZE.get())

/** During a raid: walk to the flag, in legs, so far-away zombies don't search for a full path. */
class PathfindToFlagGoal(private val mob: PathfinderMob, private var flag: BlockPos? = null, private val minimumDistance: Double = 4.0) : Goal() {
    private var searchCooldown = 40
    private var repathCooldown = 0
    init { flags = EnumSet.of(Flag.MOVE) }

    private fun farEnough(pos: BlockPos) = pos.distSqr(mob.blockPosition()) > minimumDistance * minimumDistance
    override fun canUse(): Boolean {
        mob.target?.let { if (it.isAlive && mob.near(it, 4.0) || (mob.lastHurtByMob == it && mob.lastHurtByMobTimestamp < mob.tickCount + 40)) return false }
        if (mob.isAggressive || mob.hypnotized) return false
        if (searchCooldown-- <= 0) {
            searchCooldown = 40
            flag = (mob.level() as? ServerLevel ?: return false).getZombieRaids().getNearbyRaid(mob.blockPosition(), ZombieRaid.RAID_DISTANCE)?.center
        }
        val pos = flag ?: return false
        return mob.isPlantzFlag(pos) && farEnough(pos)
    }
    override fun canContinueToUse(): Boolean {
        mob.target?.let { if (it.isAlive && mob.near(it, 4.0)) return false }
        val pos = flag ?: return false
        return mob.isPlantzFlag(pos) && !mob.isAggressive && !mob.hypnotized && farEnough(pos) && !mob.navigation.isDone
    }
    private fun moveTowards(pos: BlockPos) {
        val from = mob.blockPosition(); val d2 = pos.distSqr(from)
        val leg = if (d2 > 1024.0) 16.0 else if (d2 > 256.0) 24.0 else 48.0
        val t = if (d2 <= leg * leg) 1.0 else leg / sqrt(d2)
        val target = if (t == 1.0) pos else BlockPos.containing(from.x + (pos.x - from.x) * t, from.y + (pos.y - from.y) * t, from.z + (pos.z - from.z) * t)
        mob.navigation.createPath(target, 1)?.let { mob.navigation.moveTo(it, 1.0) }
    }
    private fun repathDelay() = 20 + (mob.id and 15) // spread out, so 40 zombies don't look for a path on the same tick
    override fun start() { moveTowards(flag ?: return); repathCooldown = repathDelay() }
    override fun stop() = mob.navigation.stop()
    override fun tick() {
        val pos = flag ?: return
        if (repathCooldown-- > 0) return
        val d2 = pos.distSqr(mob.blockPosition())
        repathCooldown = repathDelay() + if (d2 > 1024.0) 30 else if (d2 > 256.0) 15 else 0
        if (mob.navigation.isDone) moveTowards(pos)
    }
    override fun requiresUpdateEveryTick(): Boolean = true
}

/** Zombies that see a Plantz Flag beat it down, raid or not. */
class DestroyFlagGoal(private val mob: PathfinderMob, private val searchRange: Int = 64) : Goal() {
    private var path: Path? = null
    private var recalc = 0
    private var searchCooldown = 40
    private var flag: BlockPos? = null
    init { flags = EnumSet.of(Flag.MOVE, Flag.LOOK) }

    override fun canUse(): Boolean {
        mob.target?.let { if (it.isAlive && mob.near(it)) return false }
        if (--searchCooldown <= 0) {
            searchCooldown = 40
            flag = ZombieRaids.findFlag(mob.level() as? ServerLevel ?: return false, mob.blockPosition(), min(searchRange, mob.getAttributeValue(Attributes.FOLLOW_RANGE).toInt()))
            path = mob.navigation.createPath(flag ?: return false, 0)
        }
        return flag != null && !mob.hypnotized && mob.isPlantzFlag(flag!!) && canSeeFlag()
    }
    override fun canContinueToUse(): Boolean {
        mob.target?.let { if (it.isAlive && mob.near(it)) return false }
        val pos = flag ?: return false
        return mob.isPlantzFlag(pos) && !mob.hypnotized && canSeeFlag()
    }
    private fun walkStraight(pos: BlockPos) = Vec3.atCenterOf(pos).let { mob.moveControl.setWantedPosition(it.x, it.y, it.z, 1.0) }
    override fun start() { mob.isAggressive = true; walkStraight(flag ?: return); mob.navigation.moveTo(path, 1.0) }
    override fun stop() { mob.isAggressive = false; flag = null; mob.navigation.stop() }
    override fun tick() {
        val pos = flag ?: return
        val center = Vec3.atCenterOf(pos)
        mob.lookControl.setLookAt(center)
        val d2 = pos.distSqr(mob.blockPosition())
        recalc = max(recalc - 1, 0)
        if (recalc <= 0 && mob.random.nextFloat() < 0.05f) {
            recalc = 4 + mob.random.nextInt(7) + if (d2 > 1024.0) 10 else if (d2 > 256.0) 5 else 0
            if (!mob.navigation.moveTo(pos.x.toDouble(), pos.y.toDouble(), pos.z.toDouble(), 1.0)) recalc += 15
            recalc = adjustedTickDelay(recalc)
        }
        val reach = mob.attackRange()
        if (d2 > reach) walkStraight(pos)
        val end = mob.navigation.path?.endNode
        val canReach = end != null && pos.distSqr(BlockPos(end.x, end.y, end.z)) <= 2.25
        if (d2 < (if (canReach) reach else reach * reach) && !mob.swinging) {
            (mob.level().getBlockEntity(pos) as? FlagBlockEntity)?.hurt(mob.getAttributeValue(Attributes.ATTACK_DAMAGE).toFloat())
            mob.swing(mob.usedItemHand)
        }
    }
    private fun canSeeFlag(): Boolean {
        val pos = flag ?: return false
        return mob.level().clip(ClipContext(mob.eyePosition, Vec3.atCenterOf(pos.above()), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob)).type == HitResult.Type.MISS
    }
}
