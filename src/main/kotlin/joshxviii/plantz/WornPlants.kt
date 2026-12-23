package joshxviii.plantz

import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.plant.Pumpkin
import joshxviii.plantz.item.PazItems
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.TagKey
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.level.Level
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import net.minecraftforge.event.TickEvent
import net.minecraftforge.event.entity.living.LivingAttackEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.event.entity.player.PlayerInteractEvent
import net.minecraftforge.eventbus.api.EventPriority
import thedarkcolour.kotlinforforge.forge.FORGE_BUS
import java.util.UUID

/** Added to every living entity by LivingEntityMixin (upstream's PlantHeadAttachment fields). */
interface WornPlantHolder {
    /** the plant on the head right now (server: set when attached; client: set by the plant itself) */
    var `plantz$wornPlant`: Plant?
    /** a worn plant that is packed away until the wearer is back in a world (saved with the wearer) */
    var `plantz$pendingPlant`: CompoundTag?
}

/**
 * Upstream PlantHeadAttachment.kt: a plant worn in a Plant Pot Helmet. It stays a real entity that follows its wearer; it is saved with
 * the wearer, never with the chunk, and packed away while the wearer changes dimension or logs out.
 */
object WornPlants {
    private val BYPASSES_PUMPKIN = TagKey.create(Registries.DAMAGE_TYPE, pazResource("bypasses_pumpkin_armor"))
    private const val TAG = "plantz:AttachedPlant"
    private val LivingEntity.holder get() = this as WornPlantHolder

    fun canWear(e: LivingEntity): Boolean = e.getItemBySlot(EquipmentSlot.HEAD).`is`(PazItems.PLANT_POT_HELMET.get()) && e.isAlive && !e.isDeadOrDying && !e.isRemoved && !e.isSpectator

    fun wornPlant(wearer: LivingEntity): Plant? {
        val plant = wearer.holder.`plantz$wornPlant` ?: return null
        if (!plant.isRemoved && plant.isAttachedTo(wearer)) return plant
        wearer.holder.`plantz$wornPlant` = null
        return null
    }
    fun hasWornPlant(wearer: LivingEntity): Boolean = wornPlant(wearer) != null || wearer.holder.`plantz$pendingPlant` != null
    fun link(wearer: LivingEntity, plant: Plant?) { wearer.holder.`plantz$wornPlant` = plant }

    private fun pack(plant: Plant): CompoundTag = plant.saveWithoutId(CompoundTag()).also { it.putString("id", EntityType.getKey(plant.type).toString()) }

    @JvmStatic fun save(wearer: LivingEntity, tag: CompoundTag) {
        val data = wornPlant(wearer)?.takeIf { it.isAlive }?.let { pack(it) } ?: wearer.holder.`plantz$pendingPlant` ?: return
        tag.put(TAG, data)
    }
    @JvmStatic fun load(wearer: LivingEntity, tag: CompoundTag) {
        wearer.holder.`plantz$pendingPlant` = if (tag.contains(TAG)) tag.getCompound(TAG).copy() else null // unpacked by the next tick
    }

    fun stash(wearer: LivingEntity) {
        val plant = wornPlant(wearer) ?: return
        val data = pack(plant)
        link(wearer, null)
        plant.remove(Entity.RemovalReason.UNLOADED_WITH_PLAYER)
        wearer.holder.`plantz$pendingPlant` = data
    }

    /** Alive = logging out, changing dimension or coming back from the End: keep the plant. Dead = it drops as seeds. */
    @JvmStatic fun onWearerRemoved(wearer: LivingEntity) {
        if (wearer.level().isClientSide) return
        val plant = wornPlant(wearer) ?: return
        if (wearer.isAlive) stash(wearer) else plant.dropFromHead()
    }

    fun tick(wearer: LivingEntity) {
        val level = wearer.level() as? ServerLevel ?: return
        if (wornPlant(wearer)?.let { it.level() !== level } == true) stash(wearer)
        wearer.holder.`plantz$pendingPlant`?.let {
            wearer.holder.`plantz$pendingPlant` = null
            if (wornPlant(wearer) == null) unpack(wearer, level, it)
        }
        wornPlant(wearer)?.let { position(wearer, it) }
    }

    private fun unpack(wearer: LivingEntity, level: ServerLevel, tag: CompoundTag) {
        val plant = EntityType.loadEntityRecursive(tag, level) { it } as? Plant ?: return
        if (level.getEntity(plant.uuid) != null) plant.uuid = UUID.randomUUID()
        plant.restoreAttachment(wearer)
        position(wearer, plant)
        plant.setOldPosAndRot()
        if (!level.addFreshEntity(plant)) link(wearer, null)
    }

    /** upstream Utils.positionPlant: just above the eyes, tilting with the head; without a target it looks where the wearer looks */
    fun position(wearer: LivingEntity, plant: Plant) {
        val rotated = Vec3(0.0, 0.55, 0.0).xRot(-wearer.xRot * DEG).yRot(-wearer.yRot * DEG)
        plant.setPos(wearer.x + rotated.x, wearer.y + wearer.eyeHeight + rotated.y - 0.25, wearer.z + rotated.z)
        if (plant.level() is ServerLevel && plant.target == null) { plant.yRot = wearer.yRot; plant.yHeadRot = wearer.yRot; plant.xRot = 0f }
    }
    private const val DEG = net.minecraft.util.Mth.DEG_TO_RAD

    /** Sneak-click the top of a block with an empty hand (or an empty gardening glove): the worn plant goes there. */
    fun place(player: Player, level: Level, clicked: BlockPos, face: Direction): InteractionResult {
        if (!player.isSecondaryUseActive || player.isSpectator || face != Direction.UP) return InteractionResult.PASS
        val plant = wornPlant(player) ?: return InteractionResult.PASS
        if (!plant.canPlaceOn(level.getBlockState(clicked))) return InteractionResult.PASS
        val at = clicked.above()
        if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty) return InteractionResult.FAIL
        if (level.getEntitiesOfClass(Plant::class.java, AABB(at)).any { it !== plant }) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.plantz.already_planted").withStyle(ChatFormatting.RED), true)
            return InteractionResult.FAIL
        }
        if (level.isClientSide) return InteractionResult.SUCCESS
        plant.detachFromEntity()
        plant.deltaMovement = Vec3.ZERO
        plant.moveTo(at.x + 0.5, at.y.toDouble(), at.z + 0.5, plant.yRot, 0f)
        plant.playSound(SoundEvents.HORSE_SADDLE) // 26.x harness unequip
        return InteractionResult.SUCCESS
    }

    fun register() {
        FORGE_BUS.addListener(EventPriority.NORMAL, false, TickEvent.PlayerTickEvent::class.java) { if (it.phase == TickEvent.Phase.END) tick(it.player) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.RightClickBlock::class.java) {
            if (it.hand != InteractionHand.MAIN_HAND || !it.entity.mainHandItem.isEmpty) return@addListener
            val result = place(it.entity, it.level, it.pos, it.face ?: return@addListener)
            if (result != InteractionResult.PASS) { it.isCanceled = true; it.cancellationResult = result }
        }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, PlayerEvent.Clone::class.java) { // back from the End: same life, new player object
            val old = (it.original as WornPlantHolder)
            if (!it.isWasDeath) { (it.entity as WornPlantHolder).`plantz$pendingPlant` = old.`plantz$pendingPlant`; old.`plantz$pendingPlant` = null }
        }
        // a worn Pumpkin takes the hits for its wearer
        FORGE_BUS.addListener(EventPriority.NORMAL, false, LivingAttackEvent::class.java) {
            if (it.entity.level().isClientSide || it.source.`is`(BYPASSES_PUMPKIN)) return@addListener
            val pumpkin = wornPlant(it.entity) as? Pumpkin ?: return@addListener
            it.isCanceled = true
            it.entity.playSound(SoundEvents.WOOD_HIT, 0.5f, 1.0f)
            pumpkin.hurt(it.source, it.amount)
        }
    }
}
