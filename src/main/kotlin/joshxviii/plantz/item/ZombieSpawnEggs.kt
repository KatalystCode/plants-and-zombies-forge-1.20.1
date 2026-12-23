package joshxviii.plantz.item

import joshxviii.plantz.PazEntities
import joshxviii.plantz.entity.ZombieEquipment
import joshxviii.plantz.entity.zombie.AllStarVariant
import joshxviii.plantz.entity.zombie.BrownCoatVariant
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.FloatTag
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.Mob
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraftforge.common.ForgeSpawnEggItem
import net.minecraftforge.registries.RegistryObject

/**
 * Port of upstream item/ZombieSpawnEggs.kt + the zombie spawn-egg items. 26.x ENTITY_DATA / ITEM_NAME / CUSTOM_MODEL_DATA
 * become the 1.20.1 "EntityTag" NBT, a hover name and an item property (plantz:variant) that picks the variant texture.
 */
object ZombieSpawnEggs {
    private fun egg(name: String, type: () -> EntityType<out Mob>): RegistryObject<Item> =
        PazItems.ITEMS.register("${name}_spawn_egg") { ForgeSpawnEggItem(type, 0xFFFFFF, 0xFFFFFF, Item.Properties()) } // white = untinted custom texture

    val NEWSPAPER_ZOMBIE = egg("newspaper_zombie") { PazEntities.NEWSPAPER_ZOMBIE.get() }
    val ZOMBIE_YETI = egg("zombie_yeti") { PazEntities.ZOMBIE_YETI.get() }
    val DISCO_ZOMBIE = egg("disco_zombie") { PazEntities.DISCO_ZOMBIE.get() }
    val BACKUP_DANCER = egg("backup_dancer") { PazEntities.BACKUP_DANCER.get() }
    val ALL_STAR = egg("all_star") { PazEntities.ALL_STAR.get() }
    val DIGGER_ZOMBIE = egg("digger_zombie") { PazEntities.DIGGER_ZOMBIE.get() }
    val GRAVE_DIGGER = egg("grave_digger") { PazEntities.GRAVE_DIGGER.get() }
    val SOLDIER_ZOMBIE = egg("soldier_zombie") { PazEntities.SOLDIER_ZOMBIE.get() }
    val PIRATE_CAPTAIN = egg("pirate_captain") { PazEntities.PIRATE_CAPTAIN.get() }
    val PIRATE_CAPTAIN_GHOST = egg("pirate_captain_ghost") { PazEntities.PIRATE_CAPTAIN_GHOST.get() }
    val IMP = egg("imp") { PazEntities.IMP.get() }
    val ZOMBAT = egg("zombat") { PazEntities.ZOMBAT.get() }
    val ENGINEER_ZOMBIE = egg("engineer_zombie") { PazEntities.ENGINEER_ZOMBIE.get() }
    val RA_ZOMBIE = egg("ra_zombie") { PazEntities.RA_ZOMBIE.get() }
    val ROBO_ZOMBIE = egg("robo_zombie") { PazEntities.ROBO_ZOMBIE.get() }
    val SUPER_BRAINZ = egg("super_brainz") { PazEntities.SUPER_BRAINZ.get() }
    val GARGANTUAR = egg("gargantuar") { PazEntities.GARGANTUAR.get() }
    val BARON_VON_BATS = egg("baron_von_bats") { PazEntities.BARON_VON_BATS.get() }
    val ELECTRIC_SLIDE = egg("electric_slide") { PazEntities.ELECTRIC_SLIDE.get() }
    val ZOMBIE_GOAT = egg("zombie_goat") { PazEntities.ZOMBIE_GOAT.get() }
    val ZOMBIE_TURRET = egg("zombie_turret") { PazEntities.ZOMBIE_TURRET.get() }
    val ZOMBIE_DRONE = egg("zombie_drone") { PazEntities.ZOMBIE_DRONE.get() }
    /** upstream keeps it on the item tab, with experimental features on */
    val GNOME = egg("gnome") { PazEntities.GNOME.get() }
    val ELECTRO_TURRET = egg("electro_turret") { PazEntities.ELECTRO_TURRET.get() }

    /** Variant names per egg, in texture/override order (index + 1 = plantz:variant value). */
    val VARIANTS: Map<String, List<String>> = mapOf(
        "browncoat" to BrownCoatVariant.entries.drop(1).map { it.serializedName },
        "all_star" to AllStarVariant.entries.drop(1).map { it.serializedName },
        "imp" to joshxviii.plantz.entity.zombie.ImpVariant.entries.drop(1).map { it.serializedName },
        "digger_zombie" to joshxviii.plantz.entity.zombie.DiggerVariant.entries.drop(1).map { it.serializedName },
        "robo_zombie" to joshxviii.plantz.entity.zombie.RoboZombieVariant.entries.drop(1).map { it.serializedName },
        "super_brainz" to joshxviii.plantz.entity.zombie.SuperBrainzVariant.entries.drop(1).map { it.serializedName },
        "electric_slide" to joshxviii.plantz.entity.zombie.ElectricSlideVariant.entries.drop(1).map { it.serializedName },
        "gargantuar" to joshxviii.plantz.entity.zombie.GargantuarVariant.entries.drop(1).map { it.serializedName },
    )

    class Loadout(val id: String, val items: Map<EquipmentSlot, () -> ItemStack>)
    private val BROWN_COAT_LOADOUTS = listOf(
        Loadout("cone", mapOf(EquipmentSlot.HEAD to ZombieEquipment.CONE)),
        Loadout("bucket", mapOf(EquipmentSlot.HEAD to ZombieEquipment.BUCKET)),
        Loadout("door", mapOf(EquipmentSlot.OFFHAND to ZombieEquipment.DOOR)),
        Loadout("coffin", mapOf(EquipmentSlot.CHEST to ZombieEquipment.COFFIN)),
        Loadout("full", mapOf(EquipmentSlot.HEAD to ZombieEquipment.CONE, EquipmentSlot.OFFHAND to ZombieEquipment.DOOR, EquipmentSlot.CHEST to ZombieEquipment.COFFIN)),
    )

    private fun typeKey(type: EntityType<*>) = EntityType.getKey(type).path

    private fun variantEgg(item: Item, type: EntityType<*>, variant: String): ItemStack = ItemStack(item).also {
        it.orCreateTag.put("EntityTag", CompoundTag().apply { putString("variant", variant) })
        it.setHoverName(Component.translatable("entity.plantz.${typeKey(type)}.variant.$variant").withStyle { s -> s.withItalic(false) })
    }

    /** Mob NBT: ArmorItems = feet, legs, chest, head; HandItems = main, off. Drop chances 0 like the 26.x eggs' equipment. */
    private fun loadoutEgg(item: Item, type: EntityType<*>, loadout: Loadout): ItemStack = ItemStack(item).also { egg ->
        val armor = ListTag(); val hands = ListTag()
        val armorSlots = listOf(EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD)
        val handSlots = listOf(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND)
        armorSlots.forEach { s -> armor.add(loadout.items[s]?.invoke()?.save(CompoundTag()) ?: CompoundTag()) }
        handSlots.forEach { s -> hands.add(loadout.items[s]?.invoke()?.save(CompoundTag()) ?: CompoundTag()) }
        val zeros = { n: Int -> ListTag().also { l -> repeat(n) { l.add(FloatTag.valueOf(0f)) } } }
        egg.orCreateTag.put("EntityTag", CompoundTag().apply {
            put("ArmorItems", armor); put("HandItems", hands)
            put("ArmorDropChances", zeros(4)); put("HandDropChances", zeros(2))
        })
        egg.setHoverName(Component.translatable("entity.plantz.${typeKey(type)}.loadout.${loadout.id}").withStyle { s -> s.withItalic(false) })
    }

    /** Upstream creative-tab egg list (zombies ported so far). */
    fun tabEggs(split: Boolean): List<ItemStack> {
        val brownCoatEgg = joshxviii.plantz.item.PazItems.BROWN_COAT_SPAWN_EGG.get()
        val bc = PazEntities.BROWN_COAT.get()
        return buildList {
            add(ItemStack(brownCoatEgg))
            if (split) BROWN_COAT_LOADOUTS.forEach { add(loadoutEgg(brownCoatEgg, bc, it)) }
            if (split) VARIANTS["browncoat"]!!.forEach { add(variantEgg(brownCoatEgg, bc, it)) }
            val experimental = joshxviii.plantz.PazConfig.EXPERIMENTAL_FEATURES_ENABLED
            fun egg(e: RegistryObject<Item>) { add(ItemStack(e.get())) }
            fun eggs(e: RegistryObject<Item>, type: EntityType<*>) { egg(e); if (split) VARIANTS[typeKey(type)]!!.forEach { add(variantEgg(e.get(), type, it)) } }
            egg(NEWSPAPER_ZOMBIE)
            eggs(DIGGER_ZOMBIE, PazEntities.DIGGER_ZOMBIE.get())
            egg(ENGINEER_ZOMBIE); egg(BACKUP_DANCER); egg(DISCO_ZOMBIE)
            eggs(ALL_STAR, PazEntities.ALL_STAR.get())
            egg(GRAVE_DIGGER); egg(ZOMBIE_YETI)
            eggs(IMP, PazEntities.IMP.get()) // barrel + disco-ball imps start primed (entity default)
            if (experimental) egg(RA_ZOMBIE)
            egg(SOLDIER_ZOMBIE)
            eggs(ROBO_ZOMBIE, PazEntities.ROBO_ZOMBIE.get())
            egg(PIRATE_CAPTAIN); if (split) egg(PIRATE_CAPTAIN_GHOST)
            eggs(SUPER_BRAINZ, PazEntities.SUPER_BRAINZ.get())
            egg(BARON_VON_BATS)
            eggs(ELECTRIC_SLIDE, PazEntities.ELECTRIC_SLIDE.get())
            eggs(GARGANTUAR, PazEntities.GARGANTUAR.get())
            egg(ZOMBAT)
            if (split) { if (experimental) egg(ZOMBIE_GOAT); egg(ZOMBIE_TURRET); egg(ZOMBIE_DRONE); egg(ELECTRO_TURRET) }
        }
    }

    /** plantz:variant item property: which variant texture an egg shows. */
    fun variantIndex(stack: ItemStack, eggName: String): Float {
        val v = stack.tag?.getCompound("EntityTag")?.getString("variant") ?: return 0f
        val i = VARIANTS[eggName]?.indexOf(v) ?: -1
        return if (i < 0) 0f else (i + 1).toFloat()
    }
}
