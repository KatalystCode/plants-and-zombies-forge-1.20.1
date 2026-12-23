package joshxviii.plantz.item

import joshxviii.plantz.PazSounds
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundEvents
import net.minecraft.tags.ItemTags
import net.minecraft.tags.TagKey
import net.minecraft.world.InteractionHand
import net.minecraft.world.InteractionResultHolder
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.effect.MobEffects
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.food.FoodProperties
import net.minecraft.world.item.*
import net.minecraft.world.level.BlockGetter
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.DoorBlock
import net.minecraft.world.level.block.SoundType
import net.minecraft.world.level.block.state.BlockBehaviour
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.material.PushReaction
import net.minecraft.world.phys.shapes.CollisionContext
import net.minecraft.world.phys.shapes.Shapes
import net.minecraft.world.phys.shapes.VoxelShape
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject

/**
 * Port of the zombie-equipment part of upstream PazItems.kt / PazBlocks.kt. 26.x data components become:
 *  - EQUIPPABLE -> the vanilla Equipable interface (right-click to wear, armor-slot placement, dispensers)
 *  - ATTRIBUTE_MODIFIERS / PROTECTS_HEAD / BLOCKS_ATTACKS / BLOCK_BREAK_CHANCE -> tables in forge/PazGear.kt
 *  - item model "display_context"/"using_item" selects -> forge:separate_transforms models + item properties
 */
object PazItems {
    val ITEMS: DeferredRegister<Item> = DeferredRegister.create(ForgeRegistries.ITEMS, "plantz")
    val BLOCKS: DeferredRegister<Block> = DeferredRegister.create(ForgeRegistries.BLOCKS, "plantz")

    val BUCKET_WEARABLE: TagKey<Item> = TagKey.create(Registries.ITEM, pazResource("bucket_wearable"))
    val ZOMBIE_CAN_USE: TagKey<Item> = TagKey.create(Registries.ITEM, pazResource("zombie_can_use"))

    val SUN: RegistryObject<Item> = ITEMS.register("sun") { SunItem(Item.Properties().stacksTo(64)) }
    val SEED_PACKET: RegistryObject<Item> = ITEMS.register("seed_packet") { SeedPacketItem(Item.Properties().stacksTo(64)) }
    val BROWN_COAT_SPAWN_EGG: RegistryObject<Item> = ITEMS.register("browncoat_spawn_egg") {
        net.minecraftforge.common.ForgeSpawnEggItem({ joshxviii.plantz.PazEntities.BROWN_COAT.get() }, 0xFFFFFF, 0xFFFFFF, Item.Properties()) } // white = no tint

    val CONE_BLOCK: RegistryObject<Block> = BLOCKS.register("cone") {
        ConeBlock(BlockBehaviour.Properties.of().sound(SoundType.CANDLE).instabreak().noOcclusion().pushReaction(PushReaction.DESTROY))
    }
    val CONE: RegistryObject<Item> = ITEMS.register("cone") { WearableBlockItem(CONE_BLOCK.get(), EquipmentSlot.HEAD, SoundEvents.ARMOR_EQUIP_LEATHER, Item.Properties()) }

    private fun pot(sound: SoundType) = BlockBehaviour.Properties.of().sound(sound).strength(0.2f).noOcclusion()
    val PLANT_POT: RegistryObject<Block> = BLOCKS.register("plant_pot") { joshxviii.plantz.block.PlantPotBlock(pot(SoundType.STONE)) }
    val PLANT_POT_ITEM: RegistryObject<Item> = ITEMS.register("plant_pot") { BlockItem(PLANT_POT.get(), Item.Properties()) }
    val ZEN_PLANT_POT: RegistryObject<Block> = BLOCKS.register("zen_plant_pot") { joshxviii.plantz.block.ZenPlantPotBlock(pot(SoundType.WOOD)) }
    val ZEN_PLANT_POT_ITEM: RegistryObject<Item> = ITEMS.register("zen_plant_pot") { BlockItem(ZEN_PLANT_POT.get(), Item.Properties()) }
    val WATERING_CAN_BLOCK: RegistryObject<Block> = BLOCKS.register("watering_can") {
        joshxviii.plantz.block.WateringCanBlock(BlockBehaviour.Properties.of().sound(SoundType.LANTERN).strength(0.18f).noOcclusion().pushReaction(PushReaction.DESTROY))
    }
    val WATERING_CAN: RegistryObject<Item> = ITEMS.register("watering_can") { WateringCanItem(WATERING_CAN_BLOCK.get(), Item.Properties().stacksTo(1)) }
    val GARDENING_GLOVE: RegistryObject<Item> = ITEMS.register("gardening_glove") { GardeningGloveItem(Item.Properties().durability(325).rarity(Rarity.UNCOMMON)) }
    val ENCHANTMENTS: DeferredRegister<net.minecraft.world.item.enchantment.Enchantment> = DeferredRegister.create(ForgeRegistries.ENCHANTMENTS, "plantz")
    val LOBBING: RegistryObject<net.minecraft.world.item.enchantment.Enchantment> = ENCHANTMENTS.register("lobbing") { LobbingEnchantment() }

    val BRAIN: RegistryObject<Item> = ITEMS.register("brain") {
        Item(Item.Properties().food(FoodProperties.Builder().nutrition(5).saturationMod(0.1f).meat()
            .effect({ MobEffectInstance(MobEffects.HUNGER, 180, 3) }, 1f)
            .effect({ MobEffectInstance(MobEffects.CONFUSION, 200, 0) }, 1f).build()))
    }
    val NEWSPAPER: RegistryObject<Item> = ITEMS.register("newspaper") { NewspaperItem(Item.Properties()) }
    val DOOR_SHIELD: RegistryObject<Item> = ITEMS.register("door_shield") { DoorShieldItem(Item.Properties().durability(336)) }
    val DUCKY_TUBE: RegistryObject<Item> = ITEMS.register("ducky_tube") {
        WearableItem(EquipmentSlot.LEGS, SoundEvents.ARMOR_EQUIP_GENERIC, Item.Properties().durability(200), repair = { it.`is`(Items.PHANTOM_MEMBRANE) },
            description = "item.plantz.ducky_tube.description")
    }
    val COFFIN: RegistryObject<Item> = ITEMS.register("coffin") {
        WearableItem(EquipmentSlot.CHEST, SoundEvents.ARMOR_EQUIP_TURTLE, Item.Properties().durability(60), repair = { it.`is`(ItemTags.PLANKS) })
    }
    val ROLLER_SKATES: RegistryObject<Item> = ITEMS.register("roller_skates") {
        WearableItem(EquipmentSlot.FEET, SoundEvents.ARMOR_EQUIP_GENERIC, Item.Properties().durability(750).rarity(Rarity.RARE), repair = { it.`is`(BRAINZ_ALLOY.get()) },
            description = "item.plantz.roller_skates.description")
    }
    val FOOTBALL_HELMET: RegistryObject<Item> = ITEMS.register("football_helmet") {
        // upstream humanoidArmor(CHAINMAIL, HELMET): chainmail helmet durability 11 * 15
        WearableItem(EquipmentSlot.HEAD, SoundEvents.ARMOR_EQUIP_IRON, Item.Properties().durability(165), repair = { it.`is`(Items.IRON_INGOT) },
            description = "item.plantz.football_helmet.description")
    }

    val PLANT_POT_HELMET: RegistryObject<Item> = ITEMS.register("plant_pot_helmet") {
        WearableItem(EquipmentSlot.HEAD, SoundEvents.ARMOR_EQUIP_GENERIC, Item.Properties().durability(385).rarity(Rarity.UNCOMMON), repair = { it.`is`(Items.BRICK) },
            description = "item.plantz.plant_pot_helmet.description")
    }

    val BRAINZ_ALLOY: RegistryObject<Item> = ITEMS.register("brainz_alloy") { Item(Item.Properties()) }
    val BARON_STAFF: RegistryObject<Item> = ITEMS.register("baron_staff") { BaronStaffItem(Item.Properties().rarity(Rarity.EPIC).durability(560)) }
    val SUN_STAFF: RegistryObject<Item> = ITEMS.register("sun_staff") { SunStaffItem(Item.Properties().rarity(Rarity.RARE).durability(560)) }
    val BLUEPRINT: RegistryObject<Item> = ITEMS.register("blueprint") { BlueprintItem(Item.Properties().durability(20)) }
    private fun alloy(strength: Float, resistance: Float) = BlockBehaviour.Properties.of().sound(SoundType.COPPER).requiresCorrectToolForDrops().strength(strength, resistance)
    private fun alloyBlock(name: String, block: () -> Block): RegistryObject<Block> = BLOCKS.register(name, block).also { b -> ALLOY_ITEMS[name] = ITEMS.register(name) {
        if (b.get() is DoorBlock) DoubleHighBlockItem(b.get(), Item.Properties()) else BlockItem(b.get(), Item.Properties()) } }
    val ALLOY_ITEMS: MutableMap<String, RegistryObject<Item>> by lazy { linkedMapOf() }
    val BRAINZ_ALLOY_BLOCK: RegistryObject<Block> = alloyBlock("brainz_alloy_block") { Block(alloy(3f, 6f)) }
    val BRAINZ_ALLOY_STAIRS: RegistryObject<Block> = alloyBlock("brainz_alloy_stairs") { net.minecraft.world.level.block.StairBlock({ BRAINZ_ALLOY_BLOCK.get().defaultBlockState() }, alloy(3f, 6f)) }
    val BRAINZ_ALLOY_SLAB: RegistryObject<Block> = alloyBlock("brainz_alloy_slab") { net.minecraft.world.level.block.SlabBlock(alloy(3.25f, 6f)) }
    val SMOOTH_BRAINZ_ALLOY_BLOCK: RegistryObject<Block> = alloyBlock("smooth_brainz_alloy_block") { Block(alloy(3.25f, 6f)) }
    val TREADED_BRAINZ_ALLOY_BLOCK: RegistryObject<Block> = alloyBlock("treaded_brainz_alloy_block") { Block(alloy(3.25f, 6f)) }
    val REINFORCED_BRAINZ_ALLOY_BLOCK: RegistryObject<Block> = alloyBlock("reinforced_brainz_alloy_block") { Block(alloy(14f, 1200f)) }
    val BRAINZ_ALLOY_FENCE: RegistryObject<Block> = alloyBlock("brainz_alloy_fence") { object : net.minecraft.world.level.block.IronBarsBlock(alloy(3f, 6f).noOcclusion()) {} }
    /** 26.x BlockSetType.COPPER: opens by hand, copper sounds (1.20.1 has no copper doors, so no copper door sounds). */
    private val ALLOY_SET: net.minecraft.world.level.block.state.properties.BlockSetType by lazy {
        net.minecraft.world.level.block.state.properties.BlockSetType(
            "plantz:brainz_alloy", true, SoundType.COPPER, SoundEvents.IRON_DOOR_CLOSE, SoundEvents.IRON_DOOR_OPEN, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundEvents.IRON_TRAPDOOR_OPEN,
            SoundEvents.METAL_PRESSURE_PLATE_CLICK_OFF, SoundEvents.METAL_PRESSURE_PLATE_CLICK_ON, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundEvents.STONE_BUTTON_CLICK_ON)
    }
    val BRAINZ_ALLOY_DOOR: RegistryObject<Block> = alloyBlock("brainz_alloy_door") {
        object : DoorBlock(BlockBehaviour.Properties.of().strength(5f).noOcclusion().pushReaction(PushReaction.DESTROY), ALLOY_SET) {} }
    val BRAINZ_ALLOY_TRAPDOOR: RegistryObject<Block> = alloyBlock("brainz_alloy_trapdoor") {
        object : net.minecraft.world.level.block.TrapDoorBlock(BlockBehaviour.Properties.of().requiresCorrectToolForDrops().strength(5f).noOcclusion().isValidSpawn { _, _, _, _ -> false }, ALLOY_SET) {} }

    val DYE_BLASTER: RegistryObject<Item> = ITEMS.register("dye_blaster") { DyeBlasterItem(Item.Properties().durability(855)) }
    val BALLOONS: Map<DyeColor, RegistryObject<Item>> = DyeColor.entries.associateWith { color ->
        ITEMS.register("${color.serializedName}_balloon") { BalloonItem(Item.Properties(), color) }
    }

    val GRAVESTONE: RegistryObject<Block> = BLOCKS.register("gravestone") {
        joshxviii.plantz.block.GravestoneBlock(BlockBehaviour.Properties.of().sound(SoundType.DEEPSLATE_BRICKS).strength(23.5f)
            .pushReaction(PushReaction.BLOCK).requiresCorrectToolForDrops())
    }
    val GRAVESTONE_ITEM: RegistryObject<Item> = ITEMS.register("gravestone") { BlockItem(GRAVESTONE.get(), Item.Properties()) }
    val BLOCK_ENTITIES: DeferredRegister<net.minecraft.world.level.block.entity.BlockEntityType<*>> =
        DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, "plantz")
    val GRAVESTONE_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.block.GravestoneBlockEntity>> =
        BLOCK_ENTITIES.register("gravestone") {
            net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.block.GravestoneBlockEntity(p, s) }, GRAVESTONE.get()).build(null)
        }

    private fun flag() = joshxviii.plantz.block.FlagBlock(BlockBehaviour.Properties.of().sound(SoundType.WOOD).instabreak().noCollission().pushReaction(PushReaction.DESTROY))
    val BRAINZ_FLAG: RegistryObject<Block> = BLOCKS.register("brainz_flag") { flag() }
    val PLANTZ_FLAG: RegistryObject<Block> = BLOCKS.register("plantz_flag") { flag() }
    val BRAINZ_FLAG_ITEM: RegistryObject<Item> = ITEMS.register("brainz_flag") { joshxviii.plantz.block.FlagItem(BRAINZ_FLAG.get(), Item.Properties().stacksTo(16).rarity(Rarity.RARE)) }
    val PLANTZ_FLAG_ITEM: RegistryObject<Item> = ITEMS.register("plantz_flag") { joshxviii.plantz.block.FlagItem(PLANTZ_FLAG.get(), Item.Properties().stacksTo(16).rarity(Rarity.RARE)) }
    val FLAG_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.block.FlagBlockEntity>> = BLOCK_ENTITIES.register("flag_block") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.block.FlagBlockEntity(p, s) }, PLANTZ_FLAG.get(), BRAINZ_FLAG.get()).build(null) }
    val POI_TYPES: DeferredRegister<net.minecraft.world.entity.ai.village.poi.PoiType> = DeferredRegister.create(ForgeRegistries.POI_TYPES, "plantz")
    val PLANTZ_FLAG_POI: RegistryObject<net.minecraft.world.entity.ai.village.poi.PoiType> = POI_TYPES.register("plantz_flag") {
        net.minecraft.world.entity.ai.village.poi.PoiType(PLANTZ_FLAG.get().stateDefinition.possibleStates.toSet(), 1, 1) }

    private fun mailProps(c: DyeColor) = BlockBehaviour.Properties.of().mapColor(c).sound(SoundType.LANTERN).strength(1.3f).noOcclusion().pushReaction(PushReaction.BLOCK)
    val MAILBOXES: Map<DyeColor, RegistryObject<Block>> = DyeColor.entries.associateWith { c -> BLOCKS.register(if (c == DyeColor.WHITE) "mailbox" else "${c.serializedName}_mailbox") {
        joshxviii.plantz.block.MailboxBlock(mailProps(c), c) } }
    val MAILBOX_ITEMS: Map<DyeColor, RegistryObject<Item>> = MAILBOXES.mapValues { (_, b) -> ITEMS.register(b.id.path) { BlockItem(b.get(), Item.Properties()) } }
    val MAILBOX_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.block.MailboxBlockEntity>> = BLOCK_ENTITIES.register("mailbox") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.block.MailboxBlockEntity(p, s) }, *MAILBOXES.values.map { it.get() }.toTypedArray()).build(null) }
    val MAIL_COLLECTION_BOX: RegistryObject<Block> = BLOCKS.register("mail_collection_box") { joshxviii.plantz.block.MailCollectionBoxBlock(mailProps(DyeColor.BLUE)) }
    val MAIL_COLLECTION_BOX_ITEM: RegistryObject<Item> = ITEMS.register("mail_collection_box") { BlockItem(MAIL_COLLECTION_BOX.get(), Item.Properties()) }
    val MAIL_COLLECTION_BOX_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.block.MailCollectionBoxEntity>> = BLOCK_ENTITIES.register("mail_collection_box") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.block.MailCollectionBoxEntity(p, s) }, MAIL_COLLECTION_BOX.get()).build(null) }
    val LETTER: RegistryObject<Item> = ITEMS.register("letter") { joshxviii.plantz.mail.LetterItem(Item.Properties().stacksTo(1)) }
    val ALMANAC: RegistryObject<Item> = ITEMS.register("almanac") { joshxviii.plantz.almanac.AlmanacItem(Item.Properties().stacksTo(1)) }
    val SUN_BOTTLE: RegistryObject<Item> = ITEMS.register("sun_bottle") { SunBottleItem(Item.Properties().craftRemainder(Items.GLASS_BOTTLE)) }
    val SUN_BATTERY_BLOCK: RegistryObject<Block> = BLOCKS.register("sun_battery") {
        joshxviii.plantz.block.SunBatteryBlock(BlockBehaviour.Properties.of().sound(SoundType.COPPER).strength(0.25f).noOcclusion().noLootTable()
            .pushReaction(PushReaction.BLOCK).lightLevel { it.getValue(joshxviii.plantz.block.SunBatteryBlock.LEVEL) }) }
    val SUN_BATTERY: RegistryObject<Item> = ITEMS.register("sun_battery") { SunBatteryItem(SUN_BATTERY_BLOCK.get(), Item.Properties().stacksTo(1).rarity(Rarity.RARE)) }
    val SUN_BATTERY_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.block.SunBatteryBlockEntity>> = BLOCK_ENTITIES.register("sun_battery") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.block.SunBatteryBlockEntity(p, s) }, SUN_BATTERY_BLOCK.get()).build(null) }
    val SUN_BATTERY_POI: RegistryObject<net.minecraft.world.entity.ai.village.poi.PoiType> = POI_TYPES.register("sun_battery") {
        net.minecraft.world.entity.ai.village.poi.PoiType(SUN_BATTERY_BLOCK.get().stateDefinition.possibleStates.toSet(), 1, 1) }
    private fun gnomeProps(c: net.minecraft.world.level.material.MapColor) = BlockBehaviour.Properties.of().mapColor(c).sound(SoundType.DECORATED_POT).strength(1.8f).noOcclusion().pushReaction(PushReaction.DESTROY)
    /** creative tab order */
    val GARDEN_GNOMES: Map<joshxviii.plantz.block.GardenGnomeColor, RegistryObject<Block>> = with(net.minecraft.world.level.material.MapColor.COLOR_YELLOW) {
        listOf(joshxviii.plantz.block.GardenGnomeColor.BLUE to net.minecraft.world.level.material.MapColor.COLOR_BLUE, joshxviii.plantz.block.GardenGnomeColor.GREEN to net.minecraft.world.level.material.MapColor.COLOR_GREEN,
            joshxviii.plantz.block.GardenGnomeColor.RED to net.minecraft.world.level.material.MapColor.COLOR_RED, joshxviii.plantz.block.GardenGnomeColor.YELLOW to this, joshxviii.plantz.block.GardenGnomeColor.GOLDEN to this)
    }.associate { (c, map) -> c to BLOCKS.register("${c.serializedName}_garden_gnome") { joshxviii.plantz.block.GardenGnomeBlock(gnomeProps(map), c) } }
    val GARDEN_GNOME_ITEMS: List<RegistryObject<Item>> = GARDEN_GNOMES.values.map { b -> ITEMS.register(b.id.path) { BlockItem(b.get(), Item.Properties()) } }
    val GARDEN_GNOME_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.block.GardenGnomeBlockEntity>> = BLOCK_ENTITIES.register("garden_gnome") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.block.GardenGnomeBlockEntity(p, s) }, *GARDEN_GNOMES.values.map { it.get() }.toTypedArray()).build(null) }
    val LAWN_FLAMINGO: RegistryObject<Block> = BLOCKS.register("lawn_flamingo") { joshxviii.plantz.block.LawnFlamingoBlock(gnomeProps(net.minecraft.world.level.material.MapColor.COLOR_PINK)) }
    val LAWN_FLAMINGO_ITEM: RegistryObject<Item> = ITEMS.register("lawn_flamingo") { LawnFlamingoItem(LAWN_FLAMINGO.get(), Item.Properties()) }
    val BRAINZIUM: RegistryObject<Item> = ITEMS.register("brainzium") { object : Item(Item.Properties()) { override fun isFoil(stack: ItemStack): Boolean = true } }
    val TIME_MACHINE: RegistryObject<Block> = BLOCKS.register("time_machine") {
        joshxviii.plantz.timemachine.TimeMachineBlock(BlockBehaviour.Properties.of().sound(SoundType.COPPER).strength(0.8f).noOcclusion().pushReaction(PushReaction.BLOCK)
            .lightLevel { if (it.getValue(joshxviii.plantz.timemachine.TimeMachineBlock.STATE) == joshxviii.plantz.timemachine.TimeMachineState.ACTIVE) 1 else 0 }) }
    val TIME_MACHINE_ITEM: RegistryObject<Item> = ITEMS.register("time_machine") { BlockItem(TIME_MACHINE.get(), Item.Properties().rarity(Rarity.EPIC)) }
    val TIME_MACHINE_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.timemachine.TimeMachineBlockEntity>> = BLOCK_ENTITIES.register("time_machine") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.timemachine.TimeMachineBlockEntity(p, s) }, TIME_MACHINE.get()).build(null) }
    val TIME_PORTAL: RegistryObject<Block> = BLOCKS.register("time_portal") { joshxviii.plantz.timemachine.TimePortalBlock(BlockBehaviour.Properties.of().noCollission().noOcclusion().isValidSpawn { _, _, _, _ -> false }.noParticlesOnBreak()
        .mapColor(net.minecraft.world.level.material.MapColor.COLOR_CYAN).strength(-1f).noLootTable().sound(SoundType.GLASS).lightLevel { 15 }.pushReaction(PushReaction.BLOCK).randomTicks()) }
    val TIME_PORTAL_BLOCK_ENTITY: RegistryObject<net.minecraft.world.level.block.entity.BlockEntityType<joshxviii.plantz.timemachine.TimePortalBlockEntity>> = BLOCK_ENTITIES.register("time_portal") {
        net.minecraft.world.level.block.entity.BlockEntityType.Builder.of({ p, s -> joshxviii.plantz.timemachine.TimePortalBlockEntity(p, s) }, TIME_PORTAL.get()).build(null) }
    val PLANT_POT_MINECART: RegistryObject<Item> = ITEMS.register("plant_pot_minecart") { joshxviii.plantz.entity.PlantPotMinecartItem(Item.Properties().stacksTo(1)) }
    val REWARD_LETTER: RegistryObject<Item> = ITEMS.register("reward_letter") { RewardLetterItem(Item.Properties()) }
    val TACO: RegistryObject<Item> = ITEMS.register("taco") { Item(Item.Properties().food(FoodProperties.Builder().nutrition(10).saturationMod(1.1f).build())) }
    val PARTY_HAT: RegistryObject<Item> = ITEMS.register("party_hat") {
        WearableItem(EquipmentSlot.HEAD, SoundEvents.ARMOR_EQUIP_LEATHER, Item.Properties().durability(85)) }

    val RECIPE_SERIALIZERS: DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<*>> =
        DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, "plantz")
    val DOOR_SHIELD_RECIPE: RegistryObject<net.minecraft.world.item.crafting.RecipeSerializer<DoorShieldRecipe>> =
        RECIPE_SERIALIZERS.register("door_shield") { net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer(::DoorShieldRecipe) }

    val MUSIC_DISC_GRASSY_GROOVE: RegistryObject<Item> = ITEMS.register("music_disc_grassy_groove") {
        net.minecraft.world.item.RecordItem(0, { joshxviii.plantz.PazSounds.get("music_disc.grassy_groove") }, Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON), 117 * 20) }

    /** upstream PazCreativeTabs.miscItems; [split] = with three tabs there is room for every door shield and reward letter */
    fun gearTab(split: Boolean): List<ItemStack> = buildList {
        val experimental = joshxviii.plantz.PazConfig.EXPERIMENTAL_FEATURES_ENABLED
        fun put(vararg items: RegistryObject<Item>) = items.forEach { add(ItemStack(it.get())) }
        put(BRAIN, SUN_BOTTLE, WATERING_CAN, GARDENING_GLOVE, PLANT_POT_ITEM, ZEN_PLANT_POT_ITEM, PLANT_POT_MINECART, PLANT_POT_HELMET, DUCKY_TUBE, COFFIN, CONE, NEWSPAPER, FOOTBALL_HELMET, PARTY_HAT, DYE_BLASTER, ROLLER_SKATES)
        if (experimental) put(SUN_STAFF)
        put(BARON_STAFF)
        if (split) ForgeRegistries.BLOCKS.values.filter { it is DoorBlock && it.defaultBlockState().`is`(net.minecraft.tags.BlockTags.DOORS) }.forEach { add(DoorShieldItem.stackFor(it)) } else put(DOOR_SHIELD)
        put(BRAINZ_FLAG_ITEM, PLANTZ_FLAG_ITEM, TACO, ALMANAC, LETTER)
        if (split) with(joshxviii.plantz.raid.WaveType) { listOf("bucket_brigade", "halftime_showdown", "disco_party", "winter_wonderland", "pirate_invasion", "robo_army", "league_of_awesome", "zomboween").mapNotNull { byName(it) } }.forEach { add(RewardLetterItem.create(it)) }
        put(MUSIC_DISC_GRASSY_GROOVE)
        put(*BALLOONS.values.toTypedArray()); put(*MAILBOX_ITEMS.values.toTypedArray()); put(MAIL_COLLECTION_BOX_ITEM); if (experimental) put(BRAINZIUM); put(BRAINZ_ALLOY)
        put(*ALLOY_ITEMS.filterKeys { it != "smooth_brainz_alloy_block" }.values.toTypedArray()) // upstream leaves the smooth one out of the tab
        put(SUN_BATTERY); if (experimental) put(TIME_MACHINE_ITEM)
        put(GRAVESTONE_ITEM); put(*GARDEN_GNOME_ITEMS.toTypedArray()); put(LAWN_FLAMINGO_ITEM)
        if (split) put(ZombieSpawnEggs.GNOME)
        if (split && experimental) with(joshxviii.plantz.PazEntities) { listOf(ZOMBIE_TURRET.get(), ELECTRO_TURRET.get(), ZOMBIE_DRONE.get(), LAWN_MOWER.get()) }.forEach { add(BlueprintItem.stackFor(it)) }
    }
}

/** Upstream block/ConeBlock.kt. */
class ConeBlock(properties: Properties) : Block(properties) {
    companion object {
        val SHAPE: VoxelShape = Shapes.or(
            box(2.0, 0.0, 2.0, 14.0, 2.0, 14.0),
            box(5.0, 2.0, 5.0, 11.0, 8.0, 11.0),
            box(6.0, 7.0, 6.0, 10.0, 13.0, 10.0),
        )
    }
    @Deprecated("vanilla API")
    override fun getShape(state: BlockState, level: BlockGetter, pos: BlockPos, context: CollisionContext): VoxelShape = SHAPE
}

/** An item worn in one equipment slot (26.x Equippable component). */
open class WearableItem(
    private val slot: EquipmentSlot,
    private val equipSound: SoundEvent,
    properties: Properties,
    private val repair: (ItemStack) -> Boolean = { false },
    private val description: String? = null,
) : Item(properties), Equipable {
    override fun getEquipmentSlot(): EquipmentSlot = slot
    override fun getEquipSound(): SoundEvent = equipSound
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> =
        swapWithEquipmentSlot(this, level, player, hand)
    override fun isValidRepairItem(stack: ItemStack, repairCandidate: ItemStack): Boolean = repair(repairCandidate)
    override fun getEnchantmentValue(): Int = 1
    override fun appendHoverText(stack: ItemStack, level: Level?, tooltip: MutableList<Component>, flag: TooltipFlag) {
        description?.let { tooltip.add(Component.translatable(it).withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC)) }
        if (this === PazItems.FOOTBALL_HELMET.get() || this === PazItems.CONE.get())
            tooltip.add(Component.translatable("component.plantz.protects_head").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC))
    }
}

/** A placeable block that is also worn (the traffic cone). */
class WearableBlockItem(block: Block, private val slot: EquipmentSlot, private val equipSound: SoundEvent, properties: Item.Properties) :
    BlockItem(block, properties), Equipable {
    override fun getEquipmentSlot(): EquipmentSlot = slot
    override fun getEquipSound(): SoundEvent = equipSound
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> =
        swapWithEquipmentSlot(this, level, player, hand)
    override fun getEnchantmentValue(): Int = 10
    override fun appendHoverText(stack: ItemStack, level: Level?, tooltip: MutableList<Component>, flag: TooltipFlag) {
        tooltip.add(Component.translatable("component.plantz.protects_head").withStyle(net.minecraft.ChatFormatting.DARK_GRAY, net.minecraft.ChatFormatting.ITALIC))
    }
}

/** Upstream item/NewspaperItem.kt: held up to read (and to block half of frontal damage, see PazGear). */
class NewspaperItem(properties: Properties) : Item(properties) {
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        player.startUsingItem(hand)
        player.playSound(SoundEvents.BOOK_PAGE_TURN, 0.8f, 1.2f)
        return InteractionResultHolder.consume(player.getItemInHand(hand))
    }
    override fun getUseDuration(stack: ItemStack): Int = 72000
    override fun getUseAnimation(stack: ItemStack): UseAnim = UseAnim.TOOT_HORN
    override fun getBurnTime(stack: ItemStack, recipeType: net.minecraft.world.item.crafting.RecipeType<*>?): Int = 1 // upstream: one tick
    override fun initializeClient(consumer: java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions>) = consumer.accept(object : joshxviii.plantz.client.HeldInHand {})
}

/** Upstream item/DoorShieldItem.kt; the door type is NBT "plantz:door" (26.x DOOR_SHIELD component). */
class DoorShieldItem(properties: Properties) : Item(properties) {
    companion object {
        const val DOOR_TAG = "plantz:door"
        fun doorOf(stack: ItemStack): Block {
            val id = stack.tag?.getString(DOOR_TAG)?.takeIf { it.isNotEmpty() } ?: return Blocks.OAK_DOOR
            val block = ForgeRegistries.BLOCKS.getValue(net.minecraft.resources.ResourceLocation(id)) ?: return Blocks.OAK_DOOR
            return if (block is DoorBlock) block else Blocks.OAK_DOOR
        }
        fun stackFor(door: Block): ItemStack = ItemStack(PazItems.DOOR_SHIELD.get()).also {
            it.orCreateTag.putString(DOOR_TAG, ForgeRegistries.BLOCKS.getKey(door).toString())
        }
    }
    override fun getName(stack: ItemStack): Component =
        if (stack.tag?.contains(DOOR_TAG) == true) Component.translatable("item.plantz.door_shield.type", doorOf(stack).name) else super.getName(stack)
    override fun use(level: Level, player: Player, hand: InteractionHand): InteractionResultHolder<ItemStack> {
        player.startUsingItem(hand)
        return InteractionResultHolder.consume(player.getItemInHand(hand))
    }
    override fun getUseDuration(stack: ItemStack): Int = 72000
    override fun getUseAnimation(stack: ItemStack): UseAnim = UseAnim.TOOT_HORN
    override fun isValidRepairItem(stack: ItemStack, repairCandidate: ItemStack): Boolean = repairCandidate.`is`(ItemTags.WOODEN_DOORS)
    override fun initializeClient(consumer: java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions>) {
        consumer.accept(object : joshxviii.plantz.client.HeldInHand {
            override fun getCustomRenderer(): net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer =
                joshxviii.plantz.client.renderer.DoorShieldRenderer.INSTANCE
        })
    }
}

/** Upstream recipe/DoorShieldRecipe.kt: a shield + any door = that door as a shield. */
class DoorShieldRecipe(id: net.minecraft.resources.ResourceLocation, category: net.minecraft.world.item.crafting.CraftingBookCategory) :
    net.minecraft.world.item.crafting.CustomRecipe(id, category) {
    private fun door(input: net.minecraft.world.inventory.CraftingContainer): Block? {
        val items = input.items.filter { !it.isEmpty }
        if (items.size != 2 || items.count { it.`is`(Items.SHIELD) } != 1) return null
        return ((items.first { !it.`is`(Items.SHIELD) }.item as? BlockItem)?.block as? DoorBlock)
    }
    override fun matches(input: net.minecraft.world.inventory.CraftingContainer, level: Level): Boolean = door(input) != null
    override fun assemble(input: net.minecraft.world.inventory.CraftingContainer, access: net.minecraft.core.RegistryAccess): ItemStack =
        door(input)?.let { DoorShieldItem.stackFor(it) } ?: ItemStack.EMPTY
    override fun canCraftInDimensions(width: Int, height: Int): Boolean = width * height >= 2
    override fun getSerializer(): net.minecraft.world.item.crafting.RecipeSerializer<*> = PazItems.DOOR_SHIELD_RECIPE.get()
}
