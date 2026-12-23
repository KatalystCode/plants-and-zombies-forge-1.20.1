package joshxviii.plantz.item

import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.projectile.PaintBall
import net.minecraft.ChatFormatting
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.DyeItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ProjectileWeaponItem
import net.minecraft.world.item.TooltipFlag
import net.minecraft.world.item.UseAnim
import net.minecraft.world.level.Level
import net.minecraft.world.phys.Vec2
import net.minecraftforge.common.Tags
import java.util.function.Predicate

/** Port of upstream item/DyeBlasterItem.kt. Loaded dye = NBT "plantz:dye" (26.x CHARGED_PROJECTILES + DYED_COLOR). */
class DyeBlasterItem(properties: Properties) : ProjectileWeaponItem(properties) {
    override fun isValidRepairItem(stack: ItemStack, repairCandidate: ItemStack): Boolean = repairCandidate.`is`(PazItems.BRAINZ_ALLOY.get())

    companion object {
        const val AMMO_CHANCE = 0.4f
        private const val DYE_TAG = "plantz:dye"
        fun loadedColor(stack: ItemStack): DyeColor? = stack.tag?.getString(DYE_TAG)?.takeIf { it.isNotEmpty() }?.let { DyeColor.byName(it, null) }
        fun setColor(stack: ItemStack, color: DyeColor?) { if (color == null) stack.removeTagKey(DYE_TAG) else stack.orCreateTag.putString(DYE_TAG, color.serializedName) }
    }

    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        player.startUsingItem(hand)
        return InteractionResultHolder.consume(player.getItemInHand(hand))
    }

    override fun onUseTick(level: Level, user: LivingEntity, stack: ItemStack, ticksRemaining: Int) {
        if (level !is ServerLevel) return
        val color = loadedColor(stack) ?: run { reload(level, user, stack); return }
        if (ticksRemaining % 4 != 0) return
        level.playSound(null, user.blockPosition(), PazSounds.get("item.dye_blaster"), SoundSource.NEUTRAL, 0.3f, 0.7f)
        val ball = PaintBall(level, user, Vec2(0.5f, 0f), color)
        ball.shootFromRotation(user, user.xRot, user.yRot, 0f, 1.2f, 8.0f)
        level.addFreshEntity(ball)
        stack.hurtAndBreak(1, user) { it.broadcastBreakEvent(it.usedItemHand) }
        if (level.random.nextFloat() < AMMO_CHANCE) { setColor(stack, null); reload(level, user, stack) }
    }

    private fun reload(level: ServerLevel, user: LivingEntity, stack: ItemStack) {
        val creative = (user as? Player)?.abilities?.instabuild == true
        val ammo = user.getProjectile(stack).takeIf { it.`is`(Tags.Items.DYES) }
        val color = (ammo?.item as? DyeItem)?.dyeColor ?: if (creative) DyeColor.entries.filter { it != DyeColor.BLACK }.random() else return
        if (!creative) ammo?.shrink(1)
        setColor(stack, color)
        level.playSound(null, user.blockPosition(), SoundEvents.CROSSBOW_LOADING_END, SoundSource.NEUTRAL, 0.3f, 1.4f)
    }

    /** upstream AvatarRendererMixin: aimed like a loaded crossbow */
    override fun initializeClient(consumer: java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions>) = consumer.accept(object : joshxviii.plantz.client.HeldInHand {
        override fun getArmPose(entity: LivingEntity, hand: InteractionHand, stack: ItemStack): net.minecraft.client.model.HumanoidModel.ArmPose? =
            if (entity.isUsingItem && !entity.swinging) net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD else null
    })
    override fun getUseDuration(stack: ItemStack): Int = 72000
    override fun getUseAnimation(stack: ItemStack): UseAnim = UseAnim.CROSSBOW
    override fun getAllSupportedProjectiles(): Predicate<ItemStack> = Predicate { it.`is`(Tags.Items.DYES) }
    override fun getDefaultProjectileRange(): Int = 12
    override fun getEnchantmentValue(): Int = 1
    override fun shouldCauseReequipAnimation(oldStack: ItemStack, newStack: ItemStack, slotChanged: Boolean): Boolean = slotChanged
    override fun appendHoverText(stack: ItemStack, level: Level?, tooltip: MutableList<Component>, flag: TooltipFlag) {
        tooltip.add(Component.translatable("item.plantz.dye_blaster.description", "40").withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC))
    }
}
