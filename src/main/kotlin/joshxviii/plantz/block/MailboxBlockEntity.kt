package joshxviii.plantz.block

import joshxviii.plantz.PazCriteria
import joshxviii.plantz.PazEffects
import joshxviii.plantz.PazSounds
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.RewardLetterItem
import joshxviii.plantz.mail.MailboxData
import joshxviii.plantz.mail.MailboxManager
import joshxviii.plantz.mail.MailboxMenu
import joshxviii.plantz.mail.mailboxColor
import joshxviii.plantz.particles.PazParticleTypes
import joshxviii.plantz.raid.CompletedWave
import joshxviii.plantz.raid.GardenHeroRewards
import joshxviii.plantz.raid.RaidLoot
import joshxviii.plantz.raid.WaveType
import net.minecraft.core.BlockPos
import net.minecraft.core.NonNullList
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Container
import net.minecraft.world.ContainerHelper
import net.minecraft.world.entity.item.ItemEntity
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.item.DyeColor
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity
import net.minecraft.world.level.block.entity.BlockEntityType
import net.minecraft.world.level.block.entity.ContainerOpenersCounter
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.Vec3

/** BaseContainerBlockEntity with a plain item list (26.x: getItems/setItems on the base class). */
abstract class SimpleBoxEntity(type: BlockEntityType<*>, pos: BlockPos, state: BlockState, size: Int) : BaseContainerBlockEntity(type, pos, state) {
    protected val items: NonNullList<ItemStack> = NonNullList.withSize(size, ItemStack.EMPTY)
    protected abstract val openers: ContainerOpenersCounter
    override fun getContainerSize(): Int = items.size
    override fun isEmpty(): Boolean = items.all { it.isEmpty }
    override fun getItem(slot: Int): ItemStack = items[slot]
    override fun removeItem(slot: Int, amount: Int): ItemStack = ContainerHelper.removeItem(items, slot, amount).also { if (!it.isEmpty) setChanged() }
    override fun removeItemNoUpdate(slot: Int): ItemStack = ContainerHelper.takeItem(items, slot)
    override fun setItem(slot: Int, stack: ItemStack) { items[slot] = stack; if (stack.count > maxStackSize) stack.count = maxStackSize; setChanged() }
    override fun stillValid(player: Player): Boolean = Container.stillValidBlockEntity(this, player)
    override fun clearContent() { items.clear() }
    override fun startOpen(player: Player) { if (!remove && !player.isSpectator) openers.incrementOpeners(player, level!!, blockPos, blockState) }
    override fun stopOpen(player: Player) { if (!remove && !player.isSpectator) openers.decrementOpeners(player, level!!, blockPos, blockState) }
    override fun saveAdditional(tag: CompoundTag) { super.saveAdditional(tag); ContainerHelper.saveAllItems(tag, items) }
    override fun load(tag: CompoundTag) { super.load(tag); items.clear(); ContainerHelper.loadAllItems(tag, items) }
    protected fun counter(isOurs: (AbstractContainerMenu) -> Boolean, open: () -> Unit, close: () -> Unit) = object : ContainerOpenersCounter() {
        override fun onOpen(level: Level, pos: BlockPos, state: BlockState) = open()
        override fun onClose(level: Level, pos: BlockPos, state: BlockState) = close()
        override fun openerCountChanged(level: Level, pos: BlockPos, state: BlockState, before: Int, now: Int) {}
        override fun isOwnContainer(player: Player): Boolean = isOurs(player.containerMenu)
    }
}

/** Port of upstream block/entity/MailboxBlockEntity.kt: holds received mail and throws it out when clicked; pays out raid rewards. */
class MailboxBlockEntity(pos: BlockPos, state: BlockState) : SimpleBoxEntity(PazItems.MAILBOX_BLOCK_ENTITY.get(), pos, state, 5) {
    companion object { const val HERO_MAIL_EJECT_DELAY = 50; const val MAIL_EJECT_DELAY = 25 }
    private var ejectTimer = 0
    private var index = 0
    private val buffer = mutableListOf<CompletedWave>()
    override val openers = counter({ it is MailboxMenu && it.container === this },
        { sound(SoundEvents.IRON_TRAPDOOR_OPEN, 0.3f, 1.5f); updateState(MailboxState.EJECTING) },
        { sound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.3f, 1.5f); updateState(MailboxState.INACTIVE) })

    val color: DyeColor get() = (blockState.block as? MailboxBlock)?.color ?: DyeColor.WHITE
    fun asData() = MailboxData(blockPos, color.mailboxColor(), displayName)
    override fun getDefaultName(): Component = blockState.block.name
    override fun createMenu(id: Int, inventory: Inventory): AbstractContainerMenu = MailboxMenu(id, inventory, asData(), this)
    override fun onLoad() { super.onLoad(); level?.let { MailboxManager.register(it, blockPos) } }

    /** Clicking the box: raid rewards for a Hero of the Garden, else whatever mail is waiting. False = nothing to hand out, open the screen. */
    fun tryToGetMail(player: ServerPlayer): Boolean {
        if (player.hasEffect(PazEffects.GARDEN_HERO.get())) {
            buffer.addAll(GardenHeroRewards.collectRewards(player)) // two heroes can use the same box one right after the other
            ejectTimer = HERO_MAIL_EJECT_DELAY + buffer.size
            player.removeEffect(PazEffects.GARDEN_HERO.get())
            updateState(MailboxState.EJECTING)
            sound(SoundEvents.IRON_TRAPDOOR_OPEN, 0.3f, 1.5f)
            PazCriteria.RECEIVE_HERO_MAIL.trigger(player)
            setChanged()
            return true
        }
        val level = level as? ServerLevel ?: return false
        if (blockState.getValue(MailboxBlock.STATE) != MailboxState.HAS_MAIL) return false
        for (i in items.indices) { drop(level, items[i]); items[i] = ItemStack.EMPTY }
        sound(SoundEvents.DISPENSER_DISPENSE, .5f, 0.9f)
        updateState(MailboxState.EJECTING)
        ejectTimer = MAIL_EJECT_DELAY
        setChanged()
        return true
    }

    fun serverTick(level: ServerLevel) {
        if (ejectTimer <= 0) return
        if (index < buffer.size && ejectTimer % ((HERO_MAIL_EJECT_DELAY + buffer.size) / buffer.size).coerceAtLeast(1) == 0) eject(level)
        if (--ejectTimer == 0) {
            while (index < buffer.size) eject(level) // nothing gets lost to rounding
            buffer.clear(); index = 0
            updateState(MailboxState.INACTIVE)
            sound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.6f, 0.9f)
        }
        super.setChanged()
    }
    private fun eject(level: ServerLevel) {
        val reward = buffer[index]
        if (reward.type == WaveType.DEFAULT) RewardLetterItem.rollLoot(level, Vec3.atCenterOf(blockPos), reward.type.lootTableFn(index), 0).forEach { drop(level, it) }
        else drop(level, RewardLetterItem.create(reward.type, index))
        if (reward.boss != null) { RewardLetterItem.rollLoot(level, Vec3.atCenterOf(blockPos), RaidLoot.MAIL_REWARDS_BONUS, 0).forEach { drop(level, it) }; confetti(level) }
        sound(SoundEvents.DISPENSER_DISPENSE, .5f, index / buffer.size.toFloat() * 0.2f + 1.0f)
        index++
    }

    private var clientTicks = 0
    fun clientTick(level: Level, pos: BlockPos) {
        val r = level.random
        if (++clientTicks % 25 == 0) {
            clientTicks += r.nextInt(3)
            if (blockState.getValue(MailboxBlock.STATE) == MailboxState.HAS_MAIL) level.addParticle(PazParticleTypes.NOTIFY.get(), pos.x + 0.5, pos.y + 0.8, pos.z + 0.5, 0.0, 0.0, 0.0)
        }
        // twinkles while the local player still has raid rewards waiting (upstream: MailboxRenderer)
        if (r.nextInt(8) != 0 || !joshxviii.plantz.client.ClientLook.isHero()) return
        val c = joshxviii.plantz.effect.GardenHeroEffect.EFFECT_COLOR
        val d = Vec3(r.nextDouble() - 0.5, r.nextDouble() - 0.5, r.nextDouble() - 0.5).normalize().scale(0.4)
        level.addParticle(ParticleTypes.ENTITY_EFFECT, pos.x + 0.5 + d.x, pos.y + 0.33 + d.y, pos.z + 0.5 + d.z, (c shr 16 and 255) / 255.0, (c shr 8 and 255) / 255.0, (c and 255) / 255.0)
    }

    // hoppers keep out while the lid is open
    private val busy get() = blockState.getValue(MailboxBlock.STATE) == MailboxState.EJECTING
    override fun canPlaceItem(slot: Int, stack: ItemStack): Boolean = !busy && super.canPlaceItem(slot, stack)
    override fun canTakeItem(into: Container, slot: Int, stack: ItemStack): Boolean = !busy && super.canTakeItem(into, slot, stack)
    override fun setChanged() {
        super.setChanged()
        if (level?.isClientSide != false || remove || busy) return
        updateState(if (isEmpty) MailboxState.INACTIVE else MailboxState.HAS_MAIL)
    }
    fun updateState(s: MailboxState) {
        if (s == MailboxState.INACTIVE && ejectTimer > 0) return
        val wanted = if (s == MailboxState.INACTIVE && !isEmpty) MailboxState.HAS_MAIL else s // mail that arrived while the lid was open
        val l = level ?: return
        val state = l.getBlockState(blockPos)
        if (state.block is MailboxBlock && state.getValue(MailboxBlock.STATE) != wanted) l.setBlock(blockPos, state.setValue(MailboxBlock.STATE, wanted), 3)
    }

    private val front get() = Vec3.atLowerCornerOf(blockState.getValue(MailboxBlock.FACING).normal)
    private val dropPos get() = Vec3.atCenterOf(blockPos).add(front.scale(0.6))
    private fun drop(level: ServerLevel, item: ItemStack) {
        val at = dropPos; val r = level.random; val v = front.scale(0.1)
        while (!item.isEmpty) {
            val e = ItemEntity(level, at.x, at.y, at.z, item.split(r.nextInt(21) + 10))
            e.setDeltaMovement(r.triangle(0.0, 0.115) + v.x, r.triangle(0.2, 0.115) + v.y, r.triangle(0.0, 0.115) + v.z)
            level.addFreshEntity(e)
        }
    }
    private fun confetti(level: ServerLevel) {
        sound(PazSounds.get("event.raid.taco_reward"), 0.65f, 0.9f)
        val at = dropPos; val v = front; val r = level.random
        fun spread() = (2.0 * r.nextDouble() - 1.0) * 0.2
        repeat(25) { level.sendParticles(PazParticleTypes.CONFETTI.get(), at.x + spread(), at.y + spread(), at.z + spread(), 0, v.x + r.nextGaussian() * 0.5, v.y + r.nextGaussian() * 0.5, v.z + r.nextGaussian() * 0.5, 0.2) }
    }
    private fun sound(event: SoundEvent, volume: Float, pitch: Float) { val at = dropPos; level?.let { it.playSound(null, at.x, at.y, at.z, event, SoundSource.BLOCKS, volume, it.random.nextFloat() * 0.1f + pitch) } }

    override fun saveAdditional(tag: CompoundTag) {
        super.saveAdditional(tag)
        tag.putInt("EjectTimer", ejectTimer); tag.put("HeroMail", ListTag().also { l -> buffer.drop(index).forEach { l.add(it.save()) } })
    }
    override fun load(tag: CompoundTag) {
        super.load(tag)
        ejectTimer = tag.getInt("EjectTimer"); index = 0; buffer.clear()
        tag.getList("HeroMail", 10).forEach { buffer.add(CompletedWave.load(it as CompoundTag)) }
    }
}
