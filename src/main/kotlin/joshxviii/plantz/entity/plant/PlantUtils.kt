package joshxviii.plantz.entity.plant

import joshxviii.plantz.PazConfig
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazSounds
import joshxviii.plantz.item.GardeningGloveItem
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.item.SunStorage
import joshxviii.plantz.item.WateringCanItem
import joshxviii.plantz.overlayData
import joshxviii.plantz.pazResource
import net.minecraft.ChatFormatting
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.DamageTypeTags
import net.minecraft.tags.ItemTags
import net.minecraft.tags.TagKey
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResult
import net.minecraft.world.damagesource.CombatRules
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemUtils
import net.minecraft.world.item.Items
import net.minecraft.world.item.alchemy.PotionUtils
import net.minecraft.world.item.alchemy.Potions
import net.minecraft.world.level.Level

/** From upstream entity/plant/PlantUtils.kt. */
enum class PlantGrowNeeds { CANNOT_GROW, SOIL, SUN, WATER, TIME }
enum class PacketInteractionResult { SUCCESS, FAIL, CANT_AFFORD, NO_INTERACTION }

private val CANNOT_PUMPKIN: TagKey<EntityType<*>> = TagKey.create(Registries.ENTITY_TYPE, pazResource("cannot_pumpkin"))
private fun Player.say(key: String, vararg args: Any) = displayClientMessage(Component.translatable(key, *args).withStyle(ChatFormatting.RED), true)
private val Player.creative get() = abilities.instabuild

/** Upstream entity/plant/PumpkinArmor.kt: a Pumpkin worn by another plant. */
data class PumpkinArmor(val health: Float, val customName: Component? = null) {
    fun damaged(amount: Float): PumpkinArmor? = copy(health = health - amount).takeIf { it.health > 0f }
    fun toEntity(level: Level): Pumpkin? = newPumpkin(level)?.also { it.health = health.coerceAtMost(it.maxHealth); it.customName = customName }
    fun toSeedPacket(): ItemStack = SeedPacketItem.stackFor(PazEntities.PUMPKIN.get())
        .also { stack -> customName?.let { stack.hoverName = it } }
    fun save(): CompoundTag = CompoundTag().also {
        it.putFloat("health", health)
        customName?.let { n -> it.putString("name", Component.Serializer.toJson(n)) }
    }
    companion object {
        fun load(tag: CompoundTag) = PumpkinArmor(tag.getFloat("health"),
            if (tag.contains("name")) Component.Serializer.fromJson(tag.getString("name")) else null)
        private fun newPumpkin(level: Level): Pumpkin? = PazEntities.PUMPKIN.get().create(level)
        private fun create(level: Level, health: Float?, name: Component?): PumpkinArmor? {
            val p = newPumpkin(level) ?: return null
            return PumpkinArmor((health ?: p.maxHealth).coerceAtMost(p.maxHealth), name)
        }
        fun fromSeedPacket(level: Level, stack: ItemStack) = create(level, null, if (stack.hasCustomHoverName()) stack.hoverName else null)
        fun fromEntity(level: Level, pumpkin: Pumpkin) = create(level, pumpkin.health, pumpkin.customName)
    }
}

/** Upstream Plant.mobInteract. Runs on the server; the client only predicts "handled" for items that do something. Null = vanilla behaviour. */
fun Plant.plantInteract(player: Player, hand: InteractionHand): InteractionResult? {
    if (isAttached()) return null
    val stack = player.getItemInHand(hand)
    val level = level()
    val needs = testGrowConditions()
    if (level !is ServerLevel) {
        val handled = stack.`is`(ItemTags.SHOVELS) || (stack.`is`(Items.SHEARS) && hasPumpkinArmor()) || stack.`is`(PazItems.GARDENING_GLOVE.get()) ||
            ((stack.`is`(PazItems.SUN.get()) || SunStorage.stored(stack) > 0) && (!isTame || health < maxHealth || needs == PlantGrowNeeds.SUN)) ||
            (needs == PlantGrowNeeds.WATER && waterIn(stack) > 0)
        return if (handled || wantsToWear(player, hand, stack)) InteractionResult.SUCCESS else null
    }
    if (stack.`is`(ItemTags.SHOVELS)) {
        if (!verifyOwner(player)) return InteractionResult.FAIL
        val ground = getBlockBelow()
        if (dropAsSeedPacketItem(force = !player.creative)) {
            stack.hurtAndBreak(4, player) { it.broadcastBreakEvent(hand) }
            playSound(if (isInWater) SoundEvents.BUCKET_FILL else SoundEvents.ROOTED_DIRT_BREAK)
            if (!ground.isAir) level.sendParticles(BlockParticleOption(ParticleTypes.BLOCK, ground), x, y + 0.05, z, 16, 0.25, 0.0, 0.25, 0.4)
            joshxviii.plantz.PazCriteria.RELOCATION.trigger(player)
        }
        return InteractionResult.SUCCESS
    }
    if (stack.`is`(Items.SHEARS) && hasPumpkinArmor()) {
        restorePumpkinFromArmor(asItem = true)
        playSound(SoundEvents.PUMPKIN_CARVE, 0.5f, 1f)
        return InteractionResult.SUCCESS
    }
    if (wantsToWear(player, hand, stack)) {
        if (!verifyOwner(player)) return InteractionResult.FAIL
        if (!attachToEntity(player)) return InteractionResult.CONSUME
        playSound(SoundEvents.ARMOR_EQUIP_TURTLE)
        return InteractionResult.SUCCESS
    }
    if (processSunItem(player, stack, needs)) return InteractionResult.SUCCESS
    if (processWateringItem(player, stack, hand, needs)) return InteractionResult.SUCCESS
    when (processSeedPacketInteraction(player, stack)) {
        PacketInteractionResult.SUCCESS -> {
            if (stack.`is`(PazItems.GARDENING_GLOVE.get())) GardeningGloveItem.removePlant(stack, player, hand)
            else if (!player.creative) stack.shrink(1)
            return InteractionResult.SUCCESS
        }
        PacketInteractionResult.FAIL -> if (processGloveItem(player, stack)) return InteractionResult.SUCCESS
        else -> {}
    }
    return null
}

/** sneak-click with an empty hand while wearing a Plant Pot Helmet: put the plant on your head */
private fun wantsToWear(player: Player, hand: InteractionHand, stack: ItemStack): Boolean =
    hand == InteractionHand.MAIN_HAND && stack.isEmpty && player.isSecondaryUseActive && joshxviii.plantz.WornPlants.canWear(player)

/** Sun heals your plants, tames wild ones and feeds plants that are growing seeds. */
fun Plant.processSunItem(player: Player, item: ItemStack, needs: PlantGrowNeeds): Boolean {
    val fromBattery = SunStorage.stored(item) > 0
    if (!fromBattery && !item.`is`(PazItems.SUN.get())) return false
    val level = level() as? ServerLevel ?: return false
    when {
        isTame && health < maxHealth -> sunHeal(1)
        !isTame -> if (random.nextFloat() < PazConfig.getTameChance(type)) {
            tame(player)
            level.broadcastEntityEvent(this, 7.toByte())
        } else level.broadcastEntityEvent(this, 6.toByte())
        needs == PlantGrowNeeds.SUN && verifyOwner(player) -> {
            playSound(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 1.0f, receivedSun.toFloat() / sunRequiredForSeeds() + 0.9f)
            if (receivedSun++ >= sunRequiredForSeeds()) awardSeedPacket(player)
            funnyBounce()
        }
        else -> return false
    }
    if (fromBattery) SunStorage.set(item, SunStorage.stored(item) - 1) else if (!player.creative) item.shrink(1)
    return true
}

private fun waterIn(item: ItemStack): Int = when {
    item.`is`(Items.POTION) && PotionUtils.getPotion(item) == Potions.WATER -> 1
    item.`is`(Items.WATER_BUCKET) -> 8
    item.`is`(PazItems.WATERING_CAN.get()) && WateringCanItem.water(item) > 0 -> 2
    else -> 0
}

fun Plant.processWateringItem(player: Player, item: ItemStack, hand: InteractionHand, needs: PlantGrowNeeds): Boolean {
    if (needs != PlantGrowNeeds.WATER) return false
    val amount = waterIn(item)
    if (amount == 0) return false
    val free = player.creative
    when (amount) {
        1 -> { if (!free) player.setItemInHand(hand, ItemUtils.createFilledResult(item, player, ItemStack(Items.GLASS_BOTTLE))); playSound(SoundEvents.BOTTLE_EMPTY) }
        8 -> { if (!free) player.setItemInHand(hand, ItemStack(Items.BUCKET)); playSound(SoundEvents.BUCKET_EMPTY, 1.0f, 1.0f) }
        else -> { if (!free) WateringCanItem.setWater(item, WateringCanItem.water(item) - 2); playSound(PazSounds.get("item.watering_can")) }
    }
    receivedWater += amount
    addParticlesAroundSelf(ParticleTypes.SPLASH, amount = 8..9)
    funnyBounce()
    return true
}

/** Glove: sneak-click picks the plant up, a click stops a rolling nut or pets the plant. */
fun Plant.processGloveItem(player: Player, item: ItemStack): Boolean {
    if (!item.`is`(PazItems.GARDENING_GLOVE.get())) return false
    val holding = SeedPacketItem.typeFromStack(item) != null
    when {
        !verifyOwner(player) -> return false
        rolling -> deltaMovement = net.minecraft.world.phys.Vec3.ZERO
        player.isSecondaryUseActive -> {
            if (holding) { player.say("message.plantz.glove_full"); return true }
            GardeningGloveItem.setPlant(item, this)
            playSound(SoundEvents.ARMOR_EQUIP_LEATHER)
            addParticlesAroundSelf(ParticleTypes.POOF, amount = 8..9, verticalSpreadScale = 0.5, height = 0f)
            restorePumpkinFromArmor()
            discard()
        }
        holding -> return false
        else -> { // pet :)
            if (!onValidGround()) return false
            funnyBounce()
            addParticlesAroundSelf(ParticleTypes.HEART, amount = 0..0, height = eyeHeight)
        }
    }
    return true
}

fun Plant.processSeedPacketInteraction(player: Player, stack: ItemStack): PacketInteractionResult {
    val type = SeedPacketItem.typeFromStack(stack) ?: return PacketInteractionResult.FAIL
    if (player.cooldowns.isOnCooldown(stack.item)) return PacketInteractionResult.FAIL
    if (!verifyOwner(player)) return PacketInteractionResult.FAIL
    val isPacket = stack.`is`(PazItems.SEED_PACKET.get())
    val cost = if (isPacket) SeedPacketItem.sunCost(type) else 0
    val available = SeedPacketItem.totalSun(player)
    val cantAfford = cost > available && !player.creative
    var result = when (type) {
        PazEntities.COFFEE_BEAN.get() -> when {
            !isAsleep -> PacketInteractionResult.NO_INTERACTION
            isGrowingSeeds -> { player.say("message.plantz.growing", name); PacketInteractionResult.FAIL }
            cantAfford -> PacketInteractionResult.CANT_AFFORD
            coffeeBuff > 0 -> PacketInteractionResult.FAIL
            else -> { applyCoffeeBuff(); PacketInteractionResult.SUCCESS }
        }
        PazEntities.PUMPKIN.get() -> pumpkinSeedInteraction(stack, type, cantAfford, player)
        else -> PacketInteractionResult.NO_INTERACTION
    }
    if (result == PacketInteractionResult.NO_INTERACTION && this is Pumpkin && !isGrowingSeeds) result = pumpkinSeedInteraction(stack, type, cantAfford, player)
    if (result == PacketInteractionResult.CANT_AFFORD) player.say("message.plantz.not_enough_item", PazItems.SUN.get().description, available, cost)
    if (result == PacketInteractionResult.SUCCESS && !player.creative) {
        SeedPacketItem.removeSun(player, cost)
        if (!isPacket) SeedPacketItem.applyCooldown(stack, type, player)
    }
    return result
}

/** A pumpkin packet on a plant puts the pumpkin on it; a plant packet on a Pumpkin plants it inside. */
private fun Plant.pumpkinSeedInteraction(stack: ItemStack, seedType: EntityType<*>, cantAfford: Boolean, player: Player): PacketInteractionResult {
    if (hasPumpkinArmor()) return PacketInteractionResult.NO_INTERACTION
    val level = level() as? ServerLevel ?: return PacketInteractionResult.SUCCESS
    if (this !is Pumpkin) {
        if (type.`is`(CANNOT_PUMPKIN)) return PacketInteractionResult.NO_INTERACTION
        applyPumpkinArmor(PumpkinArmor.fromSeedPacket(level, stack) ?: return PacketInteractionResult.FAIL)
        return PacketInteractionResult.SUCCESS
    }
    if (seedType.`is`(CANNOT_PUMPKIN)) return PacketInteractionResult.NO_INTERACTION
    if (cantAfford) return PacketInteractionResult.CANT_AFFORD
    val armor = PumpkinArmor.fromEntity(level, this) ?: return PacketInteractionResult.FAIL
    val plant = seedType.create(level, null, null, blockPosition(), MobSpawnType.SPAWN_EGG, true, true) as? Plant ?: return PacketInteractionResult.FAIL
    val data = SeedPacketItem.dataOf(stack)
    plant.overlayData(data)
    if (!data.contains("Health")) plant.health = plant.maxHealth
    plant.moveTo(x, y, z, yRot, xRot)
    plant.yHeadRot = yHeadRot
    plant.yBodyRot = yBodyRot
    copyOwnerTo(plant)
    plant.applyPumpkinArmor(armor)
    discard()
    return if (level.addFreshEntity(plant)) PacketInteractionResult.SUCCESS else PacketInteractionResult.FAIL
}
