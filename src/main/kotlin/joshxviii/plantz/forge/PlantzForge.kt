package joshxviii.plantz.forge

import joshxviii.plantz.timemachine.timeMachines
import joshxviii.plantz.PazClient
import joshxviii.plantz.PazEntities
import joshxviii.plantz.PazLoot
import joshxviii.plantz.PazEffects
import joshxviii.plantz.effect.ElectrifyMobEffect
import net.minecraftforge.event.entity.living.LivingHurtEvent
import joshxviii.plantz.PazPlantTargeting
import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.raid.getZombieRaids
import net.minecraftforge.event.entity.living.ZombieEvent
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.CreativeModeTabs
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.common.ForgeSpawnEggItem
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent
import net.minecraftforge.event.entity.EntityAttributeCreationEvent
import net.minecraftforge.event.entity.EntityJoinLevelEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent
import net.minecraftforge.fml.loading.FMLEnvironment
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject
import org.apache.logging.log4j.LogManager
import thedarkcolour.kotlinforforge.forge.FORGE_BUS
import thedarkcolour.kotlinforforge.forge.MOD_BUS

/** Forge entrypoint (stands in for upstream's PazMain + the NeoForge platform module). */
@Mod(PlantzForge.MOD_ID)
object PlantzForge {
    const val MOD_ID = "plantz"
    val LOGGER = LogManager.getLogger("plantz")

    val SUN: RegistryObject<Item> get() = joshxviii.plantz.item.PazItems.SUN
    val SEED_PACKET: RegistryObject<Item> get() = joshxviii.plantz.item.PazItems.SEED_PACKET
    val BROWN_COAT_SPAWN_EGG: RegistryObject<Item> get() = joshxviii.plantz.item.PazItems.BROWN_COAT_SPAWN_EGG

    /** Ported plants, in upstream's creative order. Grows as plants are ported. */
    val PORTED_PLANTS get() = listOf(
        PazEntities.SUNFLOWER.get(), PazEntities.PEA_SHOOTER.get(), PazEntities.WALL_NUT.get(), PazEntities.EXPLODE_O_NUT.get(),
        PazEntities.CHOMPER.get(), PazEntities.CHERRY_BOMB.get(), PazEntities.POTATO_MINE.get(), PazEntities.REPEATER.get(),
        PazEntities.ICE_PEA_SHOOTER.get(), PazEntities.FIRE_PEA_SHOOTER.get(), PazEntities.ELECTRIC_PEA_SHOOTER.get(), PazEntities.CACTUS.get(),
        PazEntities.LIGHTNING_REED.get(), PazEntities.CABBAGE_PULT.get(), PazEntities.KERNEL_PULT.get(), PazEntities.MELON_PULT.get(),
        PazEntities.WINTER_MELON.get(), PazEntities.BONK_CHOY.get(), PazEntities.TANGLE_KELP.get(), PazEntities.SUN_SHROOM.get(), PazEntities.PUFF_SHROOM.get(),
        PazEntities.FUME_SHROOM.get(), PazEntities.SCAREDY_SHROOM.get(), PazEntities.HYPNOSHROOM.get(), PazEntities.ICE_SHROOM.get(),
        PazEntities.DOOM_SHROOM.get(), PazEntities.SEA_SHROOM.get(), PazEntities.COFFEE_BEAN.get(), PazEntities.GRAVE_BUSTER.get(), PazEntities.PUMPKIN.get(),
        PazEntities.SQUASH.get(), PazEntities.MARIGOLD.get())

    init {
        joshxviii.plantz.item.ZombieSpawnEggs.NEWSPAPER_ZOMBIE // registers the zombie eggs on PazItems.ITEMS
        joshxviii.plantz.item.PazItems.ITEMS.register(MOD_BUS)
        joshxviii.plantz.item.PazItems.BLOCKS.register(MOD_BUS)
        joshxviii.plantz.item.PazItems.BLOCK_ENTITIES.register(MOD_BUS)
        joshxviii.plantz.item.PazItems.POI_TYPES.register(MOD_BUS)
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.RegisterCommandsEvent::class.java) { PazCommands.register(it.dispatcher) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.TickEvent.LevelTickEvent::class.java) {
            if (it.phase == net.minecraftforge.event.TickEvent.Phase.END) (it.level as? net.minecraft.server.level.ServerLevel)?.let { l -> l.getZombieRaids().tick(l) }
        }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.server.ServerStoppedEvent::class.java) { joshxviii.plantz.raid.ZombieRaids.clearActiveRaidCenters(); joshxviii.plantz.mail.MailboxManager.clear() }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.TickEvent.ServerTickEvent::class.java) {
            if (it.phase == net.minecraftforge.event.TickEvent.Phase.END) it.server.timeMachines().tick(it.server)
        }
        FORGE_BUS.addListener(EventPriority.HIGH, false, net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock::class.java) { joshxviii.plantz.entity.blueprint_machines.LawnMower.onInteract(it); joshxviii.plantz.timemachine.SpaceRules.onUseBlock(it) }
        FORGE_BUS.addListener(EventPriority.HIGH, false, net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickItem::class.java) { joshxviii.plantz.entity.blueprint_machines.LawnMower.onInteract(it) }
        FORGE_BUS.addListener(EventPriority.HIGH, false, net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteract::class.java) { joshxviii.plantz.entity.blueprint_machines.LawnMower.onInteract(it) }
        FORGE_BUS.addListener(EventPriority.HIGH, false, net.minecraftforge.event.entity.player.PlayerInteractEvent.EntityInteractSpecific::class.java) { joshxviii.plantz.entity.blueprint_machines.LawnMower.onInteract(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent::class.java) { joshxviii.plantz.timemachine.SpaceRules.onJoin(it) }
        joshxviii.plantz.mail.PazMenus.MENUS.register(MOD_BUS)
        joshxviii.plantz.item.PazItems.RECIPE_SERIALIZERS.register(MOD_BUS)
        joshxviii.plantz.item.PazItems.ENCHANTMENTS.register(MOD_BUS)
        joshxviii.plantz.particles.PazParticleTypes.PARTICLES.register(MOD_BUS)
        joshxviii.plantz.PazConfig.load()
        GardenHooks.register()
        joshxviii.plantz.WornPlants.register()
        joshxviii.plantz.PazWorldGen.register()
        joshxviii.plantz.PazStructures.PROCESSORS.register(MOD_BUS)
        joshxviii.plantz.PazStructures.DECORATORS.register(MOD_BUS)
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.AddPackFindersEvent::class.java) { CompatPacks.add(it) }
        PazSpawning.SERIALIZERS.register(MOD_BUS)
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.SpawnPlacementRegisterEvent::class.java) { PazSpawning.onPlacements(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.ItemAttributeModifierEvent::class.java) { PazGear.onAttributes(it) }
        FORGE_BUS.addListener(EventPriority.HIGH, false, LivingHurtEvent::class.java) { PazGear.onHurt(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.living.LivingAttackEvent::class.java) { PazGear.onAttack(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.ProjectileImpactEvent::class.java) { PazGear.onProjectileImpact(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.server.ServerAboutToStartEvent::class.java) { joshxviii.plantz.PazConfig.load() }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent::class.java) { e ->
            (e.entity as? net.minecraft.server.level.ServerPlayer)?.let { PazNetwork.sendTo(it, PazNetwork.ServerConfigSync(joshxviii.plantz.PazConfig.serverJson())) }
        }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent::class.java) { PazGear.onTick(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.living.LivingDropsEvent::class.java) { PazZombie.onDrops(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.living.PotionColorCalculationEvent::class.java) { EffectLook.onPotionColor(it) }
        // your own effects after joining, dying or changing dimension: a new player object on your side
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent::class.java) { EffectLook.resend(it.entity) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent::class.java) { EffectLook.resend(it.entity) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent::class.java) { EffectLook.resend(it.entity) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.PlayerEvent.StartTracking::class.java) { EffectLook.onStartTracking(it) }
        PazCreativeTabs.TABS.register(MOD_BUS)
        PazEntities.ENTITY_TYPES.register(MOD_BUS)
        PazSounds.SOUND_EVENTS.register(MOD_BUS)
        PazLoot.FUNCTIONS.register(MOD_BUS)
        PazEffects.EFFECTS.register(MOD_BUS)
        PazEffects.POTIONS.register(MOD_BUS)
        FORGE_BUS.addListener(EventPriority.NORMAL, false, LivingHurtEvent::class.java) { ElectrifyMobEffect.onHurt(it) }
        MOD_BUS.addListener(EventPriority.NORMAL, false, EntityAttributeCreationEvent::class.java) { PazEntities.onAttributes(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent::class.java) { PazPlantTargeting.onJoin(it) }
        FORGE_BUS.addListener(EventPriority.NORMAL, false, ZombieEvent.SummonAidEvent::class.java) { PazZombie.onSummonAid(it) }
        // Doom-shroom's block-breaking blast must not hit entities (upstream DESTRUCTIVE_EXPLOSION_CALCULATOR)
        FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.level.ExplosionEvent.Detonate::class.java) {
            if ((it.explosion.exploder as? joshxviii.plantz.entity.plant.ExplosivePlant)?.breakingBlocks == true) it.affectedEntities.clear()
        }
        if (FMLEnvironment.dist == Dist.CLIENT) PazClient.init()
        MOD_BUS.addListener(EventPriority.NORMAL, false, FMLCommonSetupEvent::class.java) {
            it.enqueueWork { PazNetwork.register(); joshxviii.plantz.PazCriteria.register(); PazDispensers.register() }
            LOGGER.info("Plants & Zombies Forge port: common setup done")
        }
        MOD_BUS.addListener(EventPriority.NORMAL, false, BuildCreativeModeTabContentsEvent::class.java) {
            if (it.tabKey == CreativeModeTabs.SPAWN_EGGS) {
                it.accept(BROWN_COAT_SPAWN_EGG.get())
                with(joshxviii.plantz.item.ZombieSpawnEggs) {
                    listOf(NEWSPAPER_ZOMBIE, DISCO_ZOMBIE, BACKUP_DANCER, ALL_STAR, ZOMBIE_YETI, DIGGER_ZOMBIE, GRAVE_DIGGER, SOLDIER_ZOMBIE, PIRATE_CAPTAIN,
                        PIRATE_CAPTAIN_GHOST, IMP, ZOMBAT).forEach { e -> it.accept(e.get()) }
                }
            }
        }
    }
}
