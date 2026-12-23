package joshxviii.plantz

import joshxviii.plantz.entity.plant.PeaShooter
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.plant.Sunflower
import joshxviii.plantz.entity.Sun
import joshxviii.plantz.entity.Balloon
import joshxviii.plantz.entity.projectile.*
import joshxviii.plantz.entity.plant.*
import joshxviii.plantz.entity.zombie.*
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.entity.blueprint_machines.*
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.MobCategory
import net.minecraft.world.entity.TamableAnimal
import net.minecraft.world.entity.ai.attributes.AttributeSupplier
import net.minecraft.world.entity.ai.attributes.Attributes
import joshxviii.plantz.entity.gnome.Gnome
import net.minecraftforge.event.entity.EntityAttributeCreationEvent
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject

/** Port of upstream PazEntities.kt (registration via DeferredRegister). Only the slice's entities so far. */
object PazEntities {
    val ENTITY_TYPES: DeferredRegister<EntityType<*>> = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, "plantz")
    // NOTE: everything registerPlant/registerProjectile touch must be declared ABOVE the first registration
    // (Kotlin object properties initialise top to bottom). tools/check_init_order.py enforces this.
    private val attributes = mutableListOf<Pair<RegistryObject<out EntityType<out LivingEntity>>, () -> AttributeSupplier>>()
    private val eyeHeights = mutableListOf<Pair<RegistryObject<out EntityType<*>>, Float>>()
    private val attackRanges = mutableListOf<Pair<RegistryObject<out EntityType<*>>, Double>>()

    // region Plants
    val SUNFLOWER: RegistryObject<EntityType<Sunflower>> = registerPlant("sunflower", ::Sunflower,
        height = 1.1f,
        attributes = Plant.Companion.PlantAttributes())
    val PEA_SHOOTER: RegistryObject<EntityType<PeaShooter>> = registerPlant("peashooter", ::PeaShooter,
        attributes = Plant.Companion.PlantAttributes())
    val WALL_NUT: RegistryObject<EntityType<WallNut>> = registerPlant("wallnut", ::WallNut, width = 1.0f, height = 1.125f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 50.0, armor = 8.0, armorToughness = 5.0))
    val CHERRY_BOMB: RegistryObject<EntityType<CherryBomb>> = registerPlant("cherrybomb", ::CherryBomb, width = 0.68f, height = 0.78f, eyeHeight = 0.35f,
        attributes = Plant.Companion.PlantAttributes(followRange = 3.75))
    val POTATO_MINE: RegistryObject<EntityType<PotatoMine>> = registerPlant("potatomine", ::PotatoMine, width = 0.65f, height = 0.35f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 8.0, followRange = 3.75))
    val REPEATER: RegistryObject<EntityType<Repeater>> = registerPlant("repeater", ::Repeater,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 1.0))
    val ICE_PEA_SHOOTER: RegistryObject<EntityType<IcePeaShooter>> = registerPlant("ice_peashooter", ::IcePeaShooter,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 1.0))
    val FIRE_PEA_SHOOTER: RegistryObject<EntityType<FirePeaShooter>> = registerPlant("fire_peashooter", ::FirePeaShooter,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 1.25))
    val ELECTRIC_PEA_SHOOTER: RegistryObject<EntityType<ElectricPeaShooter>> = registerPlant("electric_peashooter", ::ElectricPeaShooter,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 1.0))
    val CACTUS: RegistryObject<EntityType<Cactus>> = registerPlant("cactus", ::Cactus, width = 0.8f, height = 1.25f, eyeHeight = 0.85f,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 1.5, followRange = 34.0))
    val CABBAGE_PULT: RegistryObject<EntityType<CabbagePult>> = registerPlant("cabbagepult", ::CabbagePult, width = 0.9f, height = 0.8f,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 2.0, attackKnockback = 0.5, followRange = 22.0))
    val KERNEL_PULT: RegistryObject<EntityType<KernelPult>> = registerPlant("kernelpult", ::KernelPult, width = 0.9f, height = 0.8f,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 1.5, attackKnockback = 0.5, followRange = 26.0))
    val MELON_PULT: RegistryObject<EntityType<MelonPult>> = registerPlant("melonpult", ::MelonPult, width = 0.9f, height = 0.8f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 35.0, attackDamage = 3.0, followRange = 38.0))
    val WINTER_MELON: RegistryObject<EntityType<WinterMelon>> = registerPlant("winter_melon", ::WinterMelon, width = 0.9f, height = 0.8f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 35.0, attackDamage = 2.25, followRange = 38.0))
    val EXPLODE_O_NUT: RegistryObject<EntityType<ExplodeONut>> = registerPlant("explode_o_nut", ::ExplodeONut, width = 1.0f, height = 1.125f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 50.0, armor = 8.0, armorToughness = 5.0))
    val CHOMPER: RegistryObject<EntityType<Chomper>> = registerPlant("chomper", ::Chomper, height = 1.5f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 25.0, attackDamage = 10.0, attackKnockback = 0.15, attackRange = 2.25, followRange = 4.75))
    val LIGHTNING_REED: RegistryObject<EntityType<LightningReed>> = registerPlant("lightning_reed", ::LightningReed, width = 0.4f, height = 1.0f, eyeHeight = 0.7f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 18.0, attackDamage = 1.5, attackRange = 7.25, followRange = 6.5))
    val BONK_CHOY: RegistryObject<EntityType<BonkChoy>> = registerPlant("bonkchoy", ::BonkChoy, height = 0.8f, eyeHeight = 0.5f,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 4.0, attackKnockback = 0.45, attackRange = 2.5, followRange = 4.0))
    val PUFF_SHROOM: RegistryObject<EntityType<PuffShroom>> = registerPlant("puffshroom", ::PuffShroom, width = 0.5f, height = 0.65f, eyeHeight = 0.3f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 12.0, attackDamage = 0.5, followRange = 10.0))
    val SCAREDY_SHROOM: RegistryObject<EntityType<ScaredyShroom>> = registerPlant("scaredyshroom", ::ScaredyShroom, width = 0.5f, height = 0.9f, eyeHeight = 0.5f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 18.0, followRange = 22.0, attackDamage = 1.0))
    val FUME_SHROOM: RegistryObject<EntityType<FumeShroom>> = registerPlant("fumeshroom", ::FumeShroom, width = 0.8f, height = 0.8f,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 2.0))
    val SUN_SHROOM: RegistryObject<EntityType<SunShroom>> = registerPlant("sunshroom", ::SunShroom, height = 0.85f,
        attributes = Plant.Companion.PlantAttributes())
    val ICE_SHROOM: RegistryObject<EntityType<IceShroom>> = registerPlant("iceshroom", ::IceShroom, width = 0.6f, height = 1.0f, eyeHeight = 0.6f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 15.0, followRange = 5.0, attackDamage = 2.0))
    val DOOM_SHROOM: RegistryObject<EntityType<DoomShroom>> = registerPlant("doomshroom", ::DoomShroom, eyeHeight = 0.6f, height = 0.8f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 28.0, followRange = 5.0))
    val COFFEE_BEAN: RegistryObject<EntityType<CoffeeBean>> = registerPlant("coffeebean", ::CoffeeBean, width = 0.4f, height = 0.5f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 4.0, followRange = 1.0))
    val SQUASH: RegistryObject<EntityType<Squash>> = registerPlant("squash", ::Squash, width = 0.98f, height = 1.1f, eyeHeight = 0.68f,
        attributes = Plant.Companion.PlantAttributes(attackDamage = 10.0, maxHealth = 35.0, attackRange = 7.25))
    val TANGLE_KELP: RegistryObject<EntityType<TangleKelp>> = registerPlant("tanglekelp", ::TangleKelp,
        // 26.x: sized(1.0, 0.4) with SCALE 1.25 -> real hitbox 1.25 x 0.5; the renderer scales the model
        width = 1.0f * TangleKelp.SCALE, height = 0.4f * TangleKelp.SCALE, eyeHeight = 0.5f * TangleKelp.SCALE,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 25.0, attackDamage = 0.75, attackKnockback = 0.0, attackRange = 4.5, followRange = 5.75))
    val HYPNOSHROOM: RegistryObject<EntityType<HypnoShroom>> = registerPlant("hypnoshroom", ::HypnoShroom, width = 0.6f, height = 1.3f, eyeHeight = 0.6f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 4.0, followRange = 20.0))
    val SEA_SHROOM: RegistryObject<EntityType<SeaShroom>> = registerPlant("seashroom", ::SeaShroom, width = 0.5f, height = 0.5f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 12.0, attackDamage = 0.5, followRange = 10.0))
    val GRAVE_BUSTER: RegistryObject<EntityType<GraveBuster>> = registerPlant("grave_buster", ::GraveBuster, width = 1.0f, height = 1.0f, eyeHeight = 0.6f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 6.0, followRange = 1.0))
    val PUMPKIN: RegistryObject<EntityType<Pumpkin>> = registerPlant("pumpkin", ::Pumpkin, width = 0.85f, height = 0.5f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = joshxviii.plantz.PazConfig.PUMPKIN_ARMOR_AMOUNT.toDouble()))
    val MARIGOLD: RegistryObject<EntityType<Marigold>> = registerPlant("marigold", ::Marigold, height = 0.94f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 16.0))
    // endregion

    // region Zombies
    val BROWN_COAT: RegistryObject<EntityType<BrownCoat>> = registerZombie("browncoat", ::BrownCoat,
        PazZombie.Companion.PazZombieAttributes(spawnReinforcementsChance = 10.0))
    val NEWSPAPER_ZOMBIE: RegistryObject<EntityType<NewspaperZombie>> = registerZombie("newspaper_zombie", ::NewspaperZombie,
        PazZombie.Companion.PazZombieAttributes(movementSpeed = 0.22, maxHealth = 25.0))
    val ZOMBIE_YETI: RegistryObject<EntityType<ZombieYeti>> = registerZombie("zombie_yeti", ::ZombieYeti,
        // 26.x: sized(1.25, 2.6) with SCALE 1.25 -> the real hitbox is 1.5625 x 3.25; the renderer scales the model
        PazZombie.Companion.PazZombieAttributes(attackDamage = 13.0, maxHealth = 120.0, movementSpeed = 0.27, knockbackResistance = 0.5,
            scale = 1.25, stepHeight = 1.0, spawnReinforcementsChance = 0.0),
        width = 1.25f * ZombieYeti.SCALE, height = 2.6f * ZombieYeti.SCALE)
    val DISCO_ZOMBIE: RegistryObject<EntityType<DiscoZombie>> = registerZombie("disco_zombie", ::DiscoZombie,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 6.0, maxHealth = 60.0, movementSpeed = 0.235, spawnReinforcementsChance = 0.1),
        width = 0.64f, height = 1.96f)
    val BACKUP_DANCER: RegistryObject<EntityType<BackupDancer>> = registerZombie("backup_dancer", ::BackupDancer,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 3.5, maxHealth = 12.0, movementSpeed = 0.285, followRange = 24.0, spawnReinforcementsChance = 0.0),
        width = 0.64f, height = 1.96f)
    val ALL_STAR: RegistryObject<EntityType<AllStar>> = registerZombie("all_star", ::AllStar,
        PazZombie.Companion.PazZombieAttributes(armor = 8.0, attackDamage = 7.0, maxHealth = 55.0, stepHeight = 1.0, movementSpeed = 0.23,
            spawnReinforcementsChance = 1.5))
    val DIGGER_ZOMBIE: RegistryObject<EntityType<DiggerZombie>> = registerZombie("digger_zombie", ::DiggerZombie,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 2.0, movementSpeed = 0.225, maxHealth = 35.0, followRange = 36.0), width = 0.63f)
    val GRAVE_DIGGER: RegistryObject<EntityType<GraveDigger>> = registerZombie("grave_digger", ::GraveDigger,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 2.5, movementSpeed = 0.22, maxHealth = 30.0, followRange = 32.0), width = 0.63f)
    val SOLDIER_ZOMBIE: RegistryObject<EntityType<SoldierZombie>> = registerZombie("soldier_zombie", ::SoldierZombie,
        PazZombie.Companion.PazZombieAttributes(armor = 6.0, attackDamage = 4.0, maxHealth = 35.0, movementSpeed = 0.237, spawnReinforcementsChance = 2.0))
    val PIRATE_CAPTAIN: RegistryObject<EntityType<PirateCaptain>> = registerZombie("pirate_captain", ::PirateCaptain,
        PazZombie.Companion.PazZombieAttributes(armor = 4.0, attackDamage = 6.0, maxHealth = 80.0, movementSpeed = 0.21, spawnReinforcementsChance = 0.0))
    val PIRATE_CAPTAIN_GHOST: RegistryObject<EntityType<PirateCaptainGhost>> = registerZombie("pirate_captain_ghost", ::PirateCaptainGhost,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 6.0, maxHealth = 50.0, movementSpeed = 0.25, followRange = 100.0, spawnReinforcementsChance = 0.0))
    val IMP: RegistryObject<EntityType<Imp>> = registerZombie("imp", ::Imp,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 1.5, maxHealth = 20.0, movementSpeed = 0.3, spawnReinforcementsChance = 0.3), width = 0.45f, height = 0.95f)
    val ENGINEER_ZOMBIE: RegistryObject<EntityType<EngineerZombie>> = registerZombie("engineer_zombie", ::EngineerZombie,
        PazZombie.Companion.PazZombieAttributes(movementSpeed = 0.24, maxHealth = 35.0, followRange = 32.0), width = 0.63f)
    val RA_ZOMBIE: RegistryObject<EntityType<RaZombie>> = registerZombie("ra_zombie", ::RaZombie, PazZombie.Companion.PazZombieAttributes())
    val ROBO_ZOMBIE: RegistryObject<EntityType<RoboZombie>> = registerZombie("robo_zombie", ::RoboZombie,
        PazZombie.Companion.PazZombieAttributes(armor = 22.0, armorToughness = 9.0, attackDamage = 11.0, maxHealth = 128.0, stepHeight = 1.0, movementSpeed = 0.215,
            knockbackResistance = 0.85, spawnReinforcementsChance = 0.0), width = 1.3964844f)
    val SUPER_BRAINZ: RegistryObject<EntityType<SuperBrainz>> = registerZombie("super_brainz", ::SuperBrainz,
        PazZombie.Companion.PazZombieAttributes(armor = 20.0, armorToughness = 6.0, attackDamage = 12.0, maxHealth = 160.0, stepHeight = 1.0, movementSpeed = 0.25,
            flyingSpeed = 0.29, knockbackResistance = 0.8, spawnReinforcementsChance = 0.0), width = 1.3f, height = 2.4f)
    val GARGANTUAR: RegistryObject<EntityType<Gargantuar>> = registerZombie("gargantuar", ::Gargantuar,
        PazZombie.Companion.PazZombieAttributes(armor = 10.0, armorToughness = 2.0, attackDamage = 7.0, maxHealth = 600.0, movementSpeed = 0.21, knockbackResistance = 1.4,
            scale = 1.33, stepHeight = 1.0, attackRange = 2.0, spawnReinforcementsChance = 0.0), width = 1.7f * Gargantuar.SCALE, height = 3.2f * Gargantuar.SCALE)
    val BARON_VON_BATS: RegistryObject<EntityType<BaronVonBats>> = registerZombie("baron_von_bats", ::BaronVonBats,
        PazZombie.Companion.PazZombieAttributes(armor = 10.0, attackDamage = 7.0, maxHealth = 450.0, movementSpeed = 0.21, knockbackResistance = 0.3, stepHeight = 1.0,
            attackRange = 2.0, spawnReinforcementsChance = 0.0))
    val ELECTRIC_SLIDE: RegistryObject<EntityType<ElectricSlide>> = registerZombie("electric_slide", ::ElectricSlide,
        PazZombie.Companion.PazZombieAttributes(armor = 8.0, attackDamage = 5.0, maxHealth = 120.0, movementSpeed = 0.31, knockbackResistance = 0.3, spawnReinforcementsChance = 0.0),
        width = 0.64f, height = 1.96f)
    val ZOMBIE_GOAT: RegistryObject<EntityType<ZombieGoat>> = registerZombie("zombie_goat", ::ZombieGoat,
        PazZombie.Companion.PazZombieAttributes(attackDamage = 1.0, maxHealth = 14.0), width = 0.68f, height = 0.84f, category = MobCategory.CREATURE)
    val ZOMBIE_TURRET: RegistryObject<EntityType<joshxviii.plantz.entity.blueprint_machines.ZombieTurret>> = registerZombie("zombie_turret", ::ZombieTurret,
        PazZombie.Companion.PazZombieAttributes(maxHealth = 8.0, armor = 7.0, followRange = 20.0, attackDamage = 2.0, spawnReinforcementsChance = 0.0), 0.8f, 1.0f, MobCategory.MISC)
    val ELECTRO_TURRET: RegistryObject<EntityType<joshxviii.plantz.entity.blueprint_machines.ElectroTurret>> = registerZombie("electro_turret", ::ElectroTurret,
        PazZombie.Companion.PazZombieAttributes(maxHealth = 8.0, armor = 7.0, attackRange = 7.75, followRange = 8.5, attackDamage = 2.0, spawnReinforcementsChance = 0.0), 0.8f, 1.0f, MobCategory.MISC)
    val ZOMBIE_DRONE: RegistryObject<EntityType<joshxviii.plantz.entity.blueprint_machines.ZombieDrone>> = registerZombie("zombie_drone", ::ZombieDrone,
        PazZombie.Companion.PazZombieAttributes(maxHealth = 8.0, armor = 7.0, followRange = 28.0, attackDamage = 3.0, flyingSpeed = 0.22, knockbackResistance = -3.0,
            spawnReinforcementsChance = 0.0), 0.8f, 1.0f, MobCategory.MISC)
    val ZOMBAT: RegistryObject<EntityType<Zombat>> = registerZombie("zombat", ::Zombat,
        PazZombie.Companion.PazZombieAttributes(followRange = 24.0, attackDamage = 2.0, maxHealth = 20.0, flyingSpeed = 0.39), width = 0.5f, height = 0.9f)
    // endregion

    // region Projectiles + misc
    val PEA: RegistryObject<EntityType<Pea>> = registerProjectile("pea", ::Pea)
    val PEA_ICE: RegistryObject<EntityType<PeaIce>> = registerProjectile("pea_ice", ::PeaIce)
    val PEA_FIRE: RegistryObject<EntityType<PeaFire>> = registerProjectile("pea_fire", ::PeaFire)
    val PEA_ELECTRIC: RegistryObject<EntityType<PeaElectric>> = registerProjectile("pea_electric", ::PeaElectric)
    val NEEDLE: RegistryObject<EntityType<Needle>> = registerProjectile("needle", ::Needle, 0.42f, 0.42f)
    val CABBAGE: RegistryObject<EntityType<Cabbage>> = registerProjectile("cabbage", ::Cabbage, 0.5f, 0.5f)
    val KERNEL: RegistryObject<EntityType<Kernel>> = registerProjectile("kernel", ::Kernel, 0.42f, 0.42f)
    val BUTTER: RegistryObject<EntityType<Butter>> = registerProjectile("butter", ::Butter, 0.75f, 0.5f)
    val MELON: RegistryObject<EntityType<Melon>> = registerProjectile("melon", ::Melon, 1.0f, 0.8f)
    val FROZEN_MELON: RegistryObject<EntityType<FrozenMelon>> = registerProjectile("frozen_melon", ::FrozenMelon, 1.0f, 0.8f)
    val ROYAL_SUNFLOWER: RegistryObject<EntityType<RoyalSunflower>> = registerPlant("royal_sunflower", ::RoyalSunflower, width = 2.25f, height = 4.3f, eyeHeight = 3.5f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 450.0, followRange = 48.0, movementSpeed = 0.17, attackDamage = 10.0, knockbackResistance = 0.9))
    val CITRON: RegistryObject<EntityType<Citron>> = registerPlant("citron", ::Citron, width = 0.85f, height = 0.76f, eyeHeight = 0.6f,
        attributes = Plant.Companion.PlantAttributes(maxHealth = 50.0, followRange = 32.0, movementSpeed = 0.22, attackDamage = 3.0, knockbackResistance = 0.1))
    val LAWN_MOWER: RegistryObject<EntityType<LawnMower>> = ENTITY_TYPES.register("lawn_mower") {
        EntityType.Builder.of(::LawnMower, MobCategory.MISC).sized(0.8f, 0.6f).updateInterval(1).build("plantz:lawn_mower")
    }.also { attributes += it to { LivingEntity.createLivingAttributes().build() } }
    val LAWN_MOWER_HANDLE: RegistryObject<EntityType<LawnMowerHandle>> = ENTITY_TYPES.register("lawn_mower_handle") {
        EntityType.Builder.of(::LawnMowerHandle, MobCategory.MISC).sized(0.7f, 0.5f).noSave().noSummon().fireImmune().updateInterval(1).build("plantz:lawn_mower_handle")
    }
    val GNOME: RegistryObject<EntityType<Gnome>> = ENTITY_TYPES.register("gnome") {
        EntityType.Builder.of(::Gnome, MobCategory.MONSTER).sized(0.4f, 0.78f).build("plantz:gnome")
    }.also { attributes += it to { net.minecraft.world.entity.Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 18.0).add(Attributes.MOVEMENT_SPEED, 0.5)
        .add(Attributes.KNOCKBACK_RESISTANCE, 0.3).add(Attributes.ATTACK_DAMAGE, 2.5).build() } }
    val PAINT_BALL: RegistryObject<EntityType<PaintBall>> = registerProjectile("paint_ball", ::PaintBall, 0.42f, 0.42f)
    val LASER_BULLET: RegistryObject<EntityType<LaserBullet>> = registerProjectile("laser_bullet", ::LaserBullet, 0.5f, 0.5f)
    val MISSILE: RegistryObject<EntityType<Missile>> = registerProjectile("missile", ::Missile, 0.42f, 0.42f)
    val THROWN_SUN_BOTTLE: RegistryObject<EntityType<joshxviii.plantz.entity.projectile.ThrownSunBottle>> = ENTITY_TYPES.register("thrown_sun_bottle") {
        EntityType.Builder.of<joshxviii.plantz.entity.projectile.ThrownSunBottle>({ t, l -> joshxviii.plantz.entity.projectile.ThrownSunBottle(t, l) }, MobCategory.MISC).sized(0.3125f, 0.3125f).clientTrackingRange(4).updateInterval(10).build("plantz:thrown_sun_bottle")
    }
    val PLANT_POT_MINECART: RegistryObject<EntityType<joshxviii.plantz.entity.PlantPotMinecart>> = ENTITY_TYPES.register("plant_pot_minecart") {
        EntityType.Builder.of<joshxviii.plantz.entity.PlantPotMinecart>({ t, l -> joshxviii.plantz.entity.PlantPotMinecart(t, l) }, MobCategory.MISC).sized(0.98f, 0.7f).clientTrackingRange(8).build("plantz:plant_pot_minecart")
    }
    val BALLOON: RegistryObject<EntityType<joshxviii.plantz.entity.Balloon>> = ENTITY_TYPES.register("balloon") {
        EntityType.Builder.of(::Balloon, MobCategory.MISC).sized(0.6f, 0.7f).clientTrackingRange(8).updateInterval(2).build("plantz:balloon")
    }
    val WATER_SPORE: RegistryObject<EntityType<WaterSpore>> = registerProjectile("water_spore", ::WaterSpore)
    val SPORE: RegistryObject<EntityType<Spore>> = registerProjectile("spore", ::Spore)
    // upstream PowderSnowChunk reuses minecraft:snowball's type; registered here so it can be saved/loaded and rendered
    val POWDER_SNOW_CHUNK: RegistryObject<EntityType<joshxviii.plantz.entity.zombie.PowderSnowChunk>> = ENTITY_TYPES.register("powder_snow_chunk") {
        EntityType.Builder.of(::PowderSnowChunk, MobCategory.MISC).sized(0.25f, 0.25f).clientTrackingRange(4).updateInterval(10).build("plantz:powder_snow_chunk")
    }

    private fun <T : PazProjectile> registerProjectile(name: String, factory: (EntityType<T>, net.minecraft.world.level.Level) -> T,
                                                       width: Float = 0.3125f, height: Float = 0.3125f): RegistryObject<EntityType<T>> =
        ENTITY_TYPES.register(name) {
            EntityType.Builder.of(factory, MobCategory.MISC).sized(width, height).clientTrackingRange(4).updateInterval(10).build("plantz:$name")
        }
    val SUN: RegistryObject<EntityType<Sun>> = ENTITY_TYPES.register("sun") {
        EntityType.Builder.of<Sun>(::Sun, MobCategory.MISC).fireImmune().sized(0.3f, 0.3f).clientTrackingRange(6).updateInterval(2).build("plantz:sun")
    }
    // endregion

    private fun <T : PazZombie> registerZombie(
        name: String,
        factory: (EntityType<T>, net.minecraft.world.level.Level) -> T,
        attributes: PazZombie.Companion.PazZombieAttributes,
        width: Float = 0.6f,
        height: Float = 1.95f,
        category: MobCategory = MobCategory.MONSTER,
    ): RegistryObject<EntityType<T>> {
        val obj = ENTITY_TYPES.register(name) {
            EntityType.Builder.of(factory, category).sized(width, height).clientTrackingRange(8).build("plantz:$name")
        }
        this.attributes += obj to { attributes.build() }
        attackRanges += obj to attributes.attackRange
        return obj
    }

    private fun <T : Plant> registerPlant(
        name: String,
        factory: (EntityType<T>, net.minecraft.world.level.Level) -> T,
        width: Float = 0.6f,
        height: Float = 1.0f,
        eyeHeight: Float? = null,
        attributes: Plant.Companion.PlantAttributes = Plant.Companion.PlantAttributes()
    ): RegistryObject<EntityType<T>> {
        // 1.20.1 has no Builder.eyeHeight: eye height = 0.85 * height is vanilla's default for LivingEntity, same as upstream's.
        val obj = ENTITY_TYPES.register(name) {
            EntityType.Builder.of(factory, MobCategory.CREATURE).sized(width, height).clientTrackingRange(10).build("plantz:$name")
        }
        this.attributes += obj to { attributes.apply(TamableAnimal.createMobAttributes()).build() }
        if (eyeHeight != null) eyeHeights += obj to eyeHeight
        attackRanges += obj to attributes.attackRange
        return obj
    }

    fun onAttributes(event: EntityAttributeCreationEvent) {
        for ((type, h) in eyeHeights) Plant.EYE_HEIGHTS[type.get()] = h
        for ((type, r) in attackRanges) Plant.ATTACK_RANGES[type.get()] = r
        for ((type, supplier) in attributes) event.put(type.get(), supplier())
    }
}
