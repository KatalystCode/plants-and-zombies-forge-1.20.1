package joshxviii.plantz.client

import joshxviii.plantz.animation.HumanoidModelAnimation
import joshxviii.plantz.compat.KeyframeAnimation
import joshxviii.plantz.forge.EffectLook
import joshxviii.plantz.forge.EffectLookHolder
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.RailGrinding
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.model.geom.PartPose
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity

/** Upstream HumanoidModelMixin: skating and rail grinding poses, and the head held still inside a worn coffin. One per humanoid model. */
class HumanoidPoses(private val model: HumanoidModel<*>) {
    private val parts = with(model) { listOf(head, body, rightArm, leftArm, rightLeg, leftLeg) }
    private val root by lazy { with(model) { ModelPart(emptyList(), mapOf("head" to head, "body" to body, "right_arm" to rightArm, "left_arm" to leftArm, "right_leg" to rightLeg, "left_leg" to leftLeg)) } }
    private val skate by lazy { KeyframeAnimation.bake(HumanoidModelAnimation.roller_skate, root) }
    private val grind by lazy { KeyframeAnimation.bake(HumanoidModelAnimation.rail_grind, root) }
    private var before: List<PartPose>? = null

    /** 1.20.1 doesn't put every part back each frame, so what [apply] changed is undone first */
    fun undo() { before?.let { b -> parts.forEachIndexed { i, p -> p.loadPose(b[i]) }; before = null } }

    fun apply(entity: LivingEntity, walkPos: Float, walkSpeed: Float) {
        val grinding = RailGrinding.isGrinding(entity)
        val skating = grinding || RailGrinding.isSkating(entity)
        val coffin = entity.getItemBySlot(EquipmentSlot.CHEST).`is`(PazItems.COFFIN.get())
        if (!skating && !coffin) return
        before = parts.map { it.storePose() }
        if (skating) {
            val f = 1f - walkSpeed
            with(model) { for (p in listOf(leftArm, rightArm, leftLeg, rightLeg)) { p.xRot *= f; p.yRot *= f; p.zRot *= f } }
            if (grinding) grind.applyWalk(0f, walkSpeed, 2f, 1f) else skate.applyWalk(walkPos, walkSpeed, 2f, 1f)
        }
        if (coffin) with(model) { head.x = 0f; head.z = 0f; head.xRot = body.xRot; head.yRot = body.yRot; head.zRot = body.zRot }
        model.hat.copyFrom(model.head)
    }
}

/** Upstream LivingEntityRendererMixin: a frozen mob keeps the pose it was frozen in. */
object FrozenPose {
    @JvmStatic fun hold(holder: EffectLookHolder, slot: Int, value: Float): Float {
        val pose = holder.`plantz$frozenPose` ?: FloatArray(8) { Float.NaN }.also { holder.`plantz$frozenPose` = it }
        if (holder.`plantz$effectLook` and EffectLook.FROZEN != 0 && !pose[slot].isNaN()) return pose[slot]
        pose[slot] = value
        return value
    }
}
