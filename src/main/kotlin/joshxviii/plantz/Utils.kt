package joshxviii.plantz

import net.minecraft.resources.ResourceLocation

// 26.x Identifier == 1.20.1 ResourceLocation
fun pazResource(path: String): ResourceLocation = ResourceLocation("plantz", path)

/** Upstream Utils.kt LivingEntity.attackRange (1.20.1: interaction range comes from PlantAttributes via Plant.ATTACK_RANGES). */
fun net.minecraft.world.entity.LivingEntity.attackRange(): Double {
    val default = kotlin.math.sqrt(2.04) - 0.6
    val interactionRange = joshxviii.plantz.entity.plant.Plant.ATTACK_RANGES[this.type] ?: 0.0
    val attackRange = net.minecraft.util.Mth.absMax(default, interactionRange)
    val hitboxWidth = (this.boundingBox.xsize + this.boundingBox.ysize) / 2.0
    return hitboxWidth + attackRange
}

/** Upstream Utils.kt Entity.applyImpulse (needsSync -> hurtMarked). */
fun net.minecraft.world.entity.Entity.applyImpulse(xd: Double = 0.0, yd: Double = 1.0, zd: Double = 0.0, pow: Float = 1f,
                                                  uncertainty: Float = 0f, ignoreResistance: Boolean = false) {
    val kbRes = if (!ignoreResistance && this is net.minecraft.world.entity.LivingEntity)
        this.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).toFloat() else 0f
    val impulse = net.minecraft.world.phys.Vec3(xd, yd, zd)
        .add(level().random.triangle(0.0, 0.0172275 * uncertainty), level().random.triangle(0.0, 0.0172275 * uncertainty), level().random.triangle(0.0, 0.0172275 * uncertainty))
        .scale(pow.toDouble() * (1f - kbRes))
    this.addDeltaMovement(impulse)
    this.hurtMarked = true
}

fun clampYRot(yaw: Float): Float = net.minecraft.core.Direction.fromYRot(yaw.toDouble()).toYRot()

/** upstream Vec3.toAngle: horizontal direction in degrees */
fun net.minecraft.world.phys.Vec3.toAngle(): Float = (kotlin.math.atan2(z, x) * net.minecraft.util.Mth.RAD_TO_DEG).toFloat()

/** upstream createFallingBlock, but NOT yet added to the world: set velocity first, then addFreshEntity (1.20.1 spawn packet order). */
fun newFallingBlock(level: net.minecraft.server.level.ServerLevel, pos: net.minecraft.world.phys.Vec3,
                    state: net.minecraft.world.level.block.state.BlockState): net.minecraft.world.entity.item.FallingBlockEntity? {
    val falling = net.minecraft.world.entity.EntityType.FALLING_BLOCK.create(level) ?: return null
    val tag = falling.saveWithoutId(net.minecraft.nbt.CompoundTag())
    tag.put("BlockState", net.minecraft.nbt.NbtUtils.writeBlockState(state))
    tag.putInt("Time", 1)
    falling.load(tag)
    falling.setPos(pos)
    return falling
}

fun net.minecraft.world.entity.Entity?.isHypnotized(): Boolean =
    this is net.minecraft.world.entity.LivingEntity && this.hasEffect(PazEffects.HYPNOTIZE.get())

/** 26.x TypedEntityData.loadInto: overlay saved data on a fresh entity, keeping its own UUID. */
fun net.minecraft.world.entity.Entity.overlayData(data: net.minecraft.nbt.CompoundTag) {
    val id = uuid
    val all = saveWithoutId(net.minecraft.nbt.CompoundTag())
    all.merge(data.copy().also { it.remove("id") })
    load(all)
    uuid = id
}

/** Upstream SeasonalEvents: within two weeks before / a day after the date. */
object SeasonalEvents {
    private fun isNear(day: java.time.MonthDay, daysBefore: Long = 14, daysAfter: Long = 1): Boolean {
        val today = java.time.LocalDate.now()
        return (-1..1).any { java.time.temporal.ChronoUnit.DAYS.between(today, day.atYear(today.year + it)) in -daysAfter..daysBefore }
    }
    fun isHalloween(): Boolean = isNear(java.time.MonthDay.of(10, 31))
}
fun Int.tickTimeFormat(): String = "%02d:%02d".format(this / 20 / 60 % 60, this / 20 % 60)
fun Int.tickSecondFormat(): String = "%2d".format(this / 20)
