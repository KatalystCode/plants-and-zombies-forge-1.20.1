package joshxviii.plantz

import joshxviii.plantz.model.plants.BonkChoyModel
import joshxviii.plantz.model.plants.ChomperModel
import joshxviii.plantz.model.plants.CoffeeBeanModel
import joshxviii.plantz.model.plants.DoomShroomModel
import joshxviii.plantz.model.plants.FumeShroomModel
import joshxviii.plantz.model.plants.IceShroomModel
import joshxviii.plantz.model.plants.LightningReedModel
import joshxviii.plantz.model.plants.PlantModel
import joshxviii.plantz.model.plants.PuffShroomModel
import joshxviii.plantz.model.plants.ScaredyShroomModel
import joshxviii.plantz.model.plants.SquashModel
import joshxviii.plantz.model.plants.SunShroomBabyModel
import joshxviii.plantz.model.plants.SunShroomModel
import joshxviii.plantz.model.plants.WallNutModel
import joshxviii.plantz.model.projectiles.SmallProjectileModel
import joshxviii.plantz.client.SeedPacketIcons
import joshxviii.plantz.client.renderer.entity.ProjectileRenderer
import joshxviii.plantz.client.renderer.entity.zombie.PazZombieRenderer
import joshxviii.plantz.forge.PlantzForge
import joshxviii.plantz.model.zombies.PazZombieModel
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.item.ItemProperties
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent
import joshxviii.plantz.client.renderer.entity.SunRenderer
import joshxviii.plantz.client.renderer.entity.plant.PlantRenderer
import joshxviii.plantz.model.plants.*
import joshxviii.plantz.model.projectiles.*
import net.minecraftforge.client.event.EntityRenderersEvent
import net.minecraftforge.eventbus.api.EventPriority
import thedarkcolour.kotlinforforge.forge.MOD_BUS

/** Client-only registration (upstream PazClient.kt + PazModels.kt). Only called on the physical client. */
object PazClient {
    private val LAYERS: List<Pair<net.minecraft.client.model.geom.ModelLayerLocation, () -> net.minecraft.client.model.geom.builders.LayerDefinition>> = listOf(
        SunflowerModel.LAYER_LOCATION to SunflowerModel::createBodyLayer,
        PeaShooterModel.LAYER_LOCATION to PeaShooterModel::createBodyLayer,
        WallNutModel.LAYER_LOCATION to WallNutModel::createBodyLayer,
        CherryBombModel.LAYER_LOCATION to CherryBombModel::createBodyLayer,
        PotatoMineModel.LAYER_LOCATION to PotatoMineModel::createBodyLayer,
        RepeaterModel.LAYER_LOCATION to RepeaterModel::createBodyLayer,
        IcePeaShooterModel.LAYER_LOCATION to IcePeaShooterModel::createBodyLayer,
        FirePeaShooterModel.LAYER_LOCATION to FirePeaShooterModel::createBodyLayer,
        ElectricPeaShooterModel.LAYER_LOCATION to ElectricPeaShooterModel::createBodyLayer,
        CactusModel.LAYER_LOCATION to CactusModel::createBodyLayer,
        CabbagePultModel.LAYER_LOCATION to CabbagePultModel::createBodyLayer,
        KernelPultModel.LAYER_LOCATION to KernelPultModel::createBodyLayer,
        MelonPultModel.LAYER_LOCATION to MelonPultModel::createBodyLayer,
        WinterMelonModel.LAYER_LOCATION to WinterMelonModel::createBodyLayer,
        PeaModel.LAYER_LOCATION to PeaModel::createBodyLayer,
        NeedleModel.LAYER_LOCATION to NeedleModel::createBodyLayer,
        CabbageModel.LAYER_LOCATION to CabbageModel::createBodyLayer,
        KernelModel.LAYER_LOCATION to KernelModel::createBodyLayer,
        ButterModel.LAYER_LOCATION to ButterModel::createBodyLayer,
        MelonModel.LAYER_LOCATION to MelonModel::createBodyLayer,
        ChomperModel.LAYER_LOCATION to ChomperModel::createBodyLayer,
        LightningReedModel.LAYER_LOCATION to LightningReedModel::createBodyLayer,
        BonkChoyModel.LAYER_LOCATION to BonkChoyModel::createBodyLayer,
        PuffShroomModel.LAYER_LOCATION to PuffShroomModel::createBodyLayer,
        ScaredyShroomModel.LAYER_LOCATION to ScaredyShroomModel::createBodyLayer,
        FumeShroomModel.LAYER_LOCATION to FumeShroomModel::createBodyLayer,
        IceShroomModel.LAYER_LOCATION to IceShroomModel::createBodyLayer,
        DoomShroomModel.LAYER_LOCATION to DoomShroomModel::createBodyLayer,
        CoffeeBeanModel.LAYER_LOCATION to CoffeeBeanModel::createBodyLayer,
        SquashModel.LAYER_LOCATION to SquashModel::createBodyLayer,
        SunShroomModel.LAYER_LOCATION to SunShroomModel::createBodyLayer,
        SunShroomBabyModel.LAYER_LOCATION to SunShroomBabyModel::createBodyLayer,
        SmallProjectileModel.LAYER_LOCATION to SmallProjectileModel::createBodyLayer,
        MarigoldModel.LAYER_LOCATION to MarigoldModel::createBodyLayer,
        HypnoShroomModel.LAYER_LOCATION to HypnoShroomModel::createBodyLayer,
        SeaShroomModel.LAYER_LOCATION to SeaShroomModel::createBodyLayer,
        TangleKelpModel.LAYER_LOCATION to TangleKelpModel::createBodyLayer,
        GraveBusterModel.LAYER_LOCATION to GraveBusterModel::createBodyLayer,
        PumpkinModel.LAYER_LOCATION to PumpkinModel::createBodyLayer,
        PumpkinHelmetModel.LAYER_LOCATION to PumpkinHelmetModel::createBodyLayer,
        PazZombieModel.LAYER_LOCATION to { PazZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.DiscoZombieModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.DiscoZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.DiggerZombieModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.DiggerZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.GraveDiggerModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.GraveDiggerModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.SoldierZombieModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.SoldierZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.PirateCaptainModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.PirateCaptainModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.PirateCaptainGhostModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.PirateCaptainGhostModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.ImpModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.ImpModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.ZombatModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.ZombatModel.createBodyLayer() },
        joshxviii.plantz.client.renderer.FlagRenderer.LAYER to { joshxviii.plantz.client.renderer.FlagRenderer.createBodyLayer() },
        joshxviii.plantz.model.GnomeModel.LAYER_LOCATION to { joshxviii.plantz.model.GnomeModel.createBodyLayer() },
        CitronModel.LAYER_LOCATION to CitronModel::createBodyLayer,
        RoyalSunflowerModel.LAYER_LOCATION to RoyalSunflowerModel::createBodyLayer,
        joshxviii.plantz.model.blueprint_machines.LawnMowerModel.LAYER_LOCATION to { joshxviii.plantz.model.blueprint_machines.LawnMowerModel.createBodyLayer() },
        joshxviii.plantz.client.renderer.entity.GnomeRenderer.ARMOR.getValue(net.minecraft.world.entity.EquipmentSlot.HEAD) to { joshxviii.plantz.model.GnomeArmorModel.createHeadLayer() },
        joshxviii.plantz.client.renderer.entity.GnomeRenderer.ARMOR.getValue(net.minecraft.world.entity.EquipmentSlot.CHEST) to { joshxviii.plantz.model.GnomeArmorModel.createChestLayer() },
        joshxviii.plantz.client.renderer.entity.GnomeRenderer.ARMOR.getValue(net.minecraft.world.entity.EquipmentSlot.LEGS) to { joshxviii.plantz.model.GnomeArmorModel.createLegsLayer() },
        joshxviii.plantz.client.renderer.entity.GnomeRenderer.ARMOR.getValue(net.minecraft.world.entity.EquipmentSlot.FEET) to { joshxviii.plantz.model.GnomeArmorModel.createBootsLayer() },
        joshxviii.plantz.model.BalloonModel.LAYER_LOCATION to { joshxviii.plantz.model.BalloonModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.AllStarModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.AllStarModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.ZombieYetiModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.ZombieYetiModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.GargantuarModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.GargantuarModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.RoboZombieModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.RoboZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.SuperBrainzModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.SuperBrainzModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.ElectricSlideModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.ElectricSlideModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.EngineerZombieModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.EngineerZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.RaZombieModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.RaZombieModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.BaronVonBatsModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.BaronVonBatsModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.ZombieGoatModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.ZombieGoatModel.createBodyLayer() },
        joshxviii.plantz.model.blueprint_machines.ZombieTurretModel.LAYER_LOCATION to { joshxviii.plantz.model.blueprint_machines.ZombieTurretModel.createBodyLayer() },
        joshxviii.plantz.model.blueprint_machines.ElectroTurretModel.LAYER_LOCATION to { joshxviii.plantz.model.blueprint_machines.ElectroTurretModel.createBodyLayer() },
        joshxviii.plantz.model.blueprint_machines.ZombieDroneModel.LAYER_LOCATION to { joshxviii.plantz.model.blueprint_machines.ZombieDroneModel.createBodyLayer() },
        LaserBulletModel.LAYER_LOCATION to { LaserBulletModel.createBodyLayer() },
        MissileModel.LAYER_LOCATION to { MissileModel.createBodyLayer() },
        joshxviii.plantz.model.zombies.PazZombieBabyModel.LAYER_LOCATION to { joshxviii.plantz.model.zombies.PazZombieBabyModel.createBodyLayer() },
    )

    private fun <T : joshxviii.plantz.entity.plant.Plant> plant(ev: EntityRenderersEvent.RegisterRenderers, type: net.minecraft.world.entity.EntityType<T>,
        layer: net.minecraft.client.model.geom.ModelLayerLocation, model: (net.minecraft.client.model.geom.ModelPart) -> PlantModel) {
        @Suppress("UNCHECKED_CAST")
        ev.registerEntityRenderer(type as net.minecraft.world.entity.EntityType<joshxviii.plantz.entity.plant.Plant>) { ctx -> PlantRenderer(ctx, model(ctx.bakeLayer(layer))) }
    }

    private fun <T : joshxviii.plantz.entity.projectile.PazProjectile> projectile(ev: EntityRenderersEvent.RegisterRenderers, type: net.minecraft.world.entity.EntityType<T>,
        layer: net.minecraft.client.model.geom.ModelLayerLocation, model: (net.minecraft.client.model.geom.ModelPart) -> net.minecraft.client.model.Model) {
        ev.registerEntityRenderer(type) { ctx -> ProjectileRenderer(ctx, model(ctx.bakeLayer(layer))) }
    }

    /** raids: screen overlay, music, and forgetting it all when leaving the world */
    private fun initRaids() {
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.RegisterGuiOverlaysEvent::class.java) {
            it.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.BOSS_EVENT_PROGRESS.id(), "zombie_raid") { _, g, partial, _, _ -> joshxviii.plantz.client.ZombieRaidOverlay.render(g, partial) }
            it.registerAbove(net.minecraftforge.client.gui.overlay.VanillaGuiOverlay.HOTBAR.id(), "sun_info") { gui, g, _, w, h -> joshxviii.plantz.client.gui.SunInfoHud.render(gui, g, w, h) }
            it.registerBelowAll("paint") { _, g, _, w, h -> joshxviii.plantz.client.PaintHud.render(g, w, h) }
        }
        val bus = thedarkcolour.kotlinforforge.forge.FORGE_BUS
        bus.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.TickEvent.ClientTickEvent::class.java) {
        }
        bus.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut::class.java) { joshxviii.plantz.client.RaidClient.clear() }
        bus.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.RenderLevelStageEvent::class.java) {
            if (it.stage == net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_SKY) {
                joshxviii.plantz.client.ZombieHudMarkers.projX = it.projectionMatrix.m00(); joshxviii.plantz.client.ZombieHudMarkers.projY = it.projectionMatrix.m11()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun layersFor(ev: EntityRenderersEvent.AddLayers, type: net.minecraft.world.entity.EntityType<*>): Any? =
        ev.getRenderer<net.minecraft.world.entity.LivingEntity, net.minecraft.client.renderer.entity.LivingEntityRenderer<net.minecraft.world.entity.LivingEntity, net.minecraft.client.model.EntityModel<net.minecraft.world.entity.LivingEntity>>>(type as net.minecraft.world.entity.EntityType<net.minecraft.world.entity.LivingEntity>)

    @Suppress("UNCHECKED_CAST")
    private fun addLayers(renderer: Any) {
        val r = renderer as net.minecraft.client.renderer.entity.LivingEntityRenderer<net.minecraft.world.entity.LivingEntity, net.minecraft.client.model.EntityModel<net.minecraft.world.entity.LivingEntity>>
        val first = (r as joshxviii.plantz.forge.mixin.client.LivingEntityRendererAccessor).`plantz$getLayers`() as MutableList<net.minecraft.client.renderer.entity.layers.RenderLayer<*, *>>
        if (r.model is net.minecraft.client.model.HumanoidModel<*>) {
            val h = r as net.minecraft.client.renderer.entity.LivingEntityRenderer<net.minecraft.world.entity.LivingEntity, net.minecraft.client.model.HumanoidModel<net.minecraft.world.entity.LivingEntity>>
            if (first.none { it is joshxviii.plantz.client.renderer.GearAttachmentLayer<*, *> }) first.add(0, joshxviii.plantz.client.renderer.GearAttachmentLayer(h)) // before the head item: a coffin moves it
            h.addLayer(joshxviii.plantz.client.renderer.WornPlantLayer(h))
            h.addLayer(joshxviii.plantz.client.renderer.ButterLayer(h))
        }
        first.add(0, joshxviii.plantz.client.renderer.PaintLayer(r))
    }

    fun init() {
        initRaids()
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.RegisterShadersEvent::class.java) { joshxviii.plantz.client.renderer.PaintLayer.registerShader(it); joshxviii.plantz.client.renderer.TimePortalRenderer.registerShader(it); joshxviii.plantz.client.renderer.PazRenderTypes.registerShader(it) }
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent::class.java) { joshxviii.plantz.client.TimeSky.register(it) }
        joshxviii.plantz.client.registerMowerHook()
        net.minecraftforge.fml.ModLoadingContext.get().registerExtensionPoint(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory::class.java) {
            net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory { _, parent -> joshxviii.plantz.client.gui.PazOptionsScreen(parent) } }
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent::class.java) { it.enqueueWork { joshxviii.plantz.client.gui.MailClient.registerScreens(); joshxviii.plantz.client.DynamicLights.register() } }
        MOD_BUS.addListener(EventPriority.NORMAL, false, EntityRenderersEvent.RegisterLayerDefinitions::class.java) { ev ->
            for ((loc, layer) in LAYERS) ev.registerLayerDefinition(loc) { layer() }
        }
        MOD_BUS.addListener(EventPriority.NORMAL, false, EntityRenderersEvent.RegisterRenderers::class.java) {
            plant(it, PazEntities.SUNFLOWER.get(), SunflowerModel.LAYER_LOCATION, ::SunflowerModel)
            plant(it, PazEntities.PEA_SHOOTER.get(), PeaShooterModel.LAYER_LOCATION, ::PeaShooterModel)
            plant(it, PazEntities.WALL_NUT.get(), WallNutModel.LAYER_LOCATION, ::WallNutModel)
            plant(it, PazEntities.CHERRY_BOMB.get(), CherryBombModel.LAYER_LOCATION, ::CherryBombModel)
            plant(it, PazEntities.POTATO_MINE.get(), PotatoMineModel.LAYER_LOCATION, ::PotatoMineModel)
            plant(it, PazEntities.REPEATER.get(), RepeaterModel.LAYER_LOCATION, ::RepeaterModel)
            plant(it, PazEntities.ICE_PEA_SHOOTER.get(), IcePeaShooterModel.LAYER_LOCATION, ::IcePeaShooterModel)
            plant(it, PazEntities.FIRE_PEA_SHOOTER.get(), FirePeaShooterModel.LAYER_LOCATION, ::FirePeaShooterModel)
            plant(it, PazEntities.ELECTRIC_PEA_SHOOTER.get(), ElectricPeaShooterModel.LAYER_LOCATION, ::ElectricPeaShooterModel)
            plant(it, PazEntities.CACTUS.get(), CactusModel.LAYER_LOCATION, ::CactusModel)
            plant(it, PazEntities.CABBAGE_PULT.get(), CabbagePultModel.LAYER_LOCATION, ::CabbagePultModel)
            plant(it, PazEntities.KERNEL_PULT.get(), KernelPultModel.LAYER_LOCATION, ::KernelPultModel)
            plant(it, PazEntities.MELON_PULT.get(), MelonPultModel.LAYER_LOCATION, ::MelonPultModel)
            plant(it, PazEntities.WINTER_MELON.get(), WinterMelonModel.LAYER_LOCATION, ::WinterMelonModel)
            plant(it, PazEntities.EXPLODE_O_NUT.get(), WallNutModel.LAYER_LOCATION, ::WallNutModel)
            plant(it, PazEntities.CHOMPER.get(), ChomperModel.LAYER_LOCATION, ::ChomperModel)
            plant(it, PazEntities.LIGHTNING_REED.get(), LightningReedModel.LAYER_LOCATION, ::LightningReedModel)
            plant(it, PazEntities.BONK_CHOY.get(), BonkChoyModel.LAYER_LOCATION, ::BonkChoyModel)
            plant(it, PazEntities.PUFF_SHROOM.get(), PuffShroomModel.LAYER_LOCATION, ::PuffShroomModel)
            plant(it, PazEntities.SCAREDY_SHROOM.get(), ScaredyShroomModel.LAYER_LOCATION, ::ScaredyShroomModel)
            plant(it, PazEntities.FUME_SHROOM.get(), FumeShroomModel.LAYER_LOCATION, ::FumeShroomModel)
            plant(it, PazEntities.ICE_SHROOM.get(), IceShroomModel.LAYER_LOCATION, ::IceShroomModel)
            plant(it, PazEntities.DOOM_SHROOM.get(), DoomShroomModel.LAYER_LOCATION, ::DoomShroomModel)
            plant(it, PazEntities.COFFEE_BEAN.get(), CoffeeBeanModel.LAYER_LOCATION, ::CoffeeBeanModel)
            plant(it, PazEntities.SQUASH.get(), SquashModel.LAYER_LOCATION, ::SquashModel)
            @Suppress("UNCHECKED_CAST")
            it.registerEntityRenderer(PazEntities.SUN_SHROOM.get() as net.minecraft.world.entity.EntityType<joshxviii.plantz.entity.plant.Plant>) { ctx ->
                PlantRenderer(ctx, SunShroomModel(ctx.bakeLayer(SunShroomModel.LAYER_LOCATION)),
                    SunShroomBabyModel(ctx.bakeLayer(SunShroomBabyModel.LAYER_LOCATION))) }
            plant(it, PazEntities.MARIGOLD.get(), MarigoldModel.LAYER_LOCATION, ::MarigoldModel)
            plant(it, PazEntities.HYPNOSHROOM.get(), HypnoShroomModel.LAYER_LOCATION, ::HypnoShroomModel)
            plant(it, PazEntities.SEA_SHROOM.get(), SeaShroomModel.LAYER_LOCATION, ::SeaShroomModel)
            plant(it, PazEntities.TANGLE_KELP.get(), TangleKelpModel.LAYER_LOCATION, ::TangleKelpModel)
            plant(it, PazEntities.GRAVE_BUSTER.get(), GraveBusterModel.LAYER_LOCATION, ::GraveBusterModel)
            plant(it, PazEntities.PUMPKIN.get(), PumpkinModel.LAYER_LOCATION, ::PumpkinModel)
            plant(it, PazEntities.CITRON.get(), CitronModel.LAYER_LOCATION, ::CitronModel)
            plant(it, PazEntities.ROYAL_SUNFLOWER.get(), RoyalSunflowerModel.LAYER_LOCATION, ::RoyalSunflowerModel)
            it.registerEntityRenderer(PazEntities.LAWN_MOWER.get()) { ctx -> joshxviii.plantz.client.renderer.entity.LawnMowerRenderer(ctx) }
            it.registerEntityRenderer(PazEntities.LAWN_MOWER_HANDLE.get()) { ctx -> net.minecraft.client.renderer.entity.NoopRenderer(ctx) }
            it.registerEntityRenderer(PazEntities.GNOME.get()) { ctx -> joshxviii.plantz.client.renderer.entity.GnomeRenderer(ctx) }
            it.registerBlockEntityRenderer(joshxviii.plantz.item.PazItems.TIME_PORTAL_BLOCK_ENTITY.get()) { joshxviii.plantz.client.renderer.TimePortalRenderer() }
            projectile(it, PazEntities.WATER_SPORE.get(), SmallProjectileModel.LAYER_LOCATION, ::SmallProjectileModel)
            projectile(it, PazEntities.SPORE.get(), SmallProjectileModel.LAYER_LOCATION, ::SmallProjectileModel)

            projectile(it, PazEntities.PEA.get(), PeaModel.LAYER_LOCATION, ::PeaModel)
            projectile(it, PazEntities.PEA_ICE.get(), PeaModel.LAYER_LOCATION, ::PeaModel)
            projectile(it, PazEntities.PEA_FIRE.get(), PeaModel.LAYER_LOCATION, ::PeaModel)
            projectile(it, PazEntities.PEA_ELECTRIC.get(), PeaModel.LAYER_LOCATION, ::PeaModel)
            projectile(it, PazEntities.NEEDLE.get(), NeedleModel.LAYER_LOCATION, ::NeedleModel)
            projectile(it, PazEntities.CABBAGE.get(), CabbageModel.LAYER_LOCATION, ::CabbageModel)
            projectile(it, PazEntities.KERNEL.get(), KernelModel.LAYER_LOCATION, ::KernelModel)
            projectile(it, PazEntities.BUTTER.get(), ButterModel.LAYER_LOCATION, ::ButterModel)
            projectile(it, PazEntities.MELON.get(), MelonModel.LAYER_LOCATION, ::MelonModel)
            projectile(it, PazEntities.FROZEN_MELON.get(), MelonModel.LAYER_LOCATION, ::MelonModel)

            it.registerEntityRenderer(PazEntities.SUN.get()) { ctx -> SunRenderer(ctx) }
            val baby = { ctx: EntityRendererProvider.Context -> joshxviii.plantz.model.zombies.PazZombieBabyModel<joshxviii.plantz.entity.zombie.PazZombie>(ctx.bakeLayer(joshxviii.plantz.model.zombies.PazZombieBabyModel.LAYER_LOCATION)) }
            fun <T : joshxviii.plantz.entity.zombie.PazZombie> zombie(type: net.minecraft.world.entity.EntityType<T>,
                    model: (EntityRendererProvider.Context) -> PazZombieModel<T>, withBaby: Boolean = false) {
                @Suppress("UNCHECKED_CAST")
                it.registerEntityRenderer(type) { ctx -> PazZombieRenderer(ctx, model(ctx), if (withBaby) baby(ctx) as PazZombieModel<T> else null) }
            }
            zombie(PazEntities.BROWN_COAT.get(), { ctx -> PazZombieModel(ctx.bakeLayer(PazZombieModel.LAYER_LOCATION)) }, withBaby = true)
            zombie(PazEntities.NEWSPAPER_ZOMBIE.get(), { ctx -> PazZombieModel(ctx.bakeLayer(PazZombieModel.LAYER_LOCATION)) }, withBaby = true)
            zombie(PazEntities.ZOMBIE_YETI.get(), { ctx -> joshxviii.plantz.model.zombies.ZombieYetiModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.ZombieYetiModel.LAYER_LOCATION)) })
            zombie(PazEntities.BACKUP_DANCER.get(), { ctx -> joshxviii.plantz.model.zombies.DiscoZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.DiscoZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.DISCO_ZOMBIE.get(), { ctx -> joshxviii.plantz.model.zombies.DiscoZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.DiscoZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.ALL_STAR.get(), { ctx -> joshxviii.plantz.model.zombies.AllStarModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.AllStarModel.LAYER_LOCATION)) })
            zombie(PazEntities.DIGGER_ZOMBIE.get(), { ctx -> joshxviii.plantz.model.zombies.DiggerZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.DiggerZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.GRAVE_DIGGER.get(), { ctx -> joshxviii.plantz.model.zombies.GraveDiggerModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.GraveDiggerModel.LAYER_LOCATION)) })
            zombie(PazEntities.SOLDIER_ZOMBIE.get(), { ctx -> joshxviii.plantz.model.zombies.SoldierZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.SoldierZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.PIRATE_CAPTAIN.get(), { ctx -> joshxviii.plantz.model.zombies.PirateCaptainModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.PirateCaptainModel.LAYER_LOCATION)) })
            zombie(PazEntities.PIRATE_CAPTAIN_GHOST.get(), { ctx -> joshxviii.plantz.model.zombies.PirateCaptainGhostModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.PirateCaptainGhostModel.LAYER_LOCATION)) })
            zombie(PazEntities.IMP.get(), { ctx -> joshxviii.plantz.model.zombies.ImpModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.ImpModel.LAYER_LOCATION)) })
            it.registerEntityRenderer(PazEntities.ZOMBAT.get()) { ctx -> joshxviii.plantz.client.renderer.entity.zombie.ZombatRenderer(ctx) }
            zombie(PazEntities.GARGANTUAR.get(), { ctx -> joshxviii.plantz.model.zombies.GargantuarModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.GargantuarModel.LAYER_LOCATION)) })
            zombie(PazEntities.ROBO_ZOMBIE.get(), { ctx -> joshxviii.plantz.model.zombies.RoboZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.RoboZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.SUPER_BRAINZ.get(), { ctx -> joshxviii.plantz.model.zombies.SuperBrainzModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.SuperBrainzModel.LAYER_LOCATION)) })
            zombie(PazEntities.ELECTRIC_SLIDE.get(), { ctx -> joshxviii.plantz.model.zombies.ElectricSlideModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.ElectricSlideModel.LAYER_LOCATION)) })
            zombie(PazEntities.ENGINEER_ZOMBIE.get(), { ctx -> joshxviii.plantz.model.zombies.EngineerZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.EngineerZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.RA_ZOMBIE.get(), { ctx -> joshxviii.plantz.model.zombies.RaZombieModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.RaZombieModel.LAYER_LOCATION)) })
            zombie(PazEntities.BARON_VON_BATS.get(), { ctx -> joshxviii.plantz.model.zombies.BaronVonBatsModel(ctx.bakeLayer(joshxviii.plantz.model.zombies.BaronVonBatsModel.LAYER_LOCATION)) })
            it.registerEntityRenderer(PazEntities.ZOMBIE_GOAT.get()) { ctx -> joshxviii.plantz.client.renderer.entity.zombie.ZombieGoatRenderer(ctx) }
            @Suppress("UNCHECKED_CAST")
            fun robot(type: net.minecraft.world.entity.EntityType<*>, model: (EntityRendererProvider.Context) -> joshxviii.plantz.model.blueprint_machines.RobotModel) =
                it.registerEntityRenderer(type as net.minecraft.world.entity.EntityType<joshxviii.plantz.entity.blueprint_machines.ZombieRobot>) { ctx -> joshxviii.plantz.client.renderer.entity.BlueprintMachineRenderer(ctx, model(ctx)) }
            robot(PazEntities.ZOMBIE_TURRET.get()) { ctx -> joshxviii.plantz.model.blueprint_machines.ZombieTurretModel(ctx.bakeLayer(joshxviii.plantz.model.blueprint_machines.ZombieTurretModel.LAYER_LOCATION)) }
            robot(PazEntities.ELECTRO_TURRET.get()) { ctx -> joshxviii.plantz.model.blueprint_machines.ElectroTurretModel(ctx.bakeLayer(joshxviii.plantz.model.blueprint_machines.ElectroTurretModel.LAYER_LOCATION)) }
            robot(PazEntities.ZOMBIE_DRONE.get()) { ctx -> joshxviii.plantz.model.blueprint_machines.ZombieDroneModel(ctx.bakeLayer(joshxviii.plantz.model.blueprint_machines.ZombieDroneModel.LAYER_LOCATION)) }
            projectile(it, PazEntities.LASER_BULLET.get(), LaserBulletModel.LAYER_LOCATION, ::LaserBulletModel)
            projectile(it, PazEntities.MISSILE.get(), MissileModel.LAYER_LOCATION, ::MissileModel)
            it.registerEntityRenderer(PazEntities.THROWN_SUN_BOTTLE.get()) { ctx -> net.minecraft.client.renderer.entity.ThrownItemRenderer(ctx) }
            it.registerEntityRenderer(PazEntities.PLANT_POT_MINECART.get()) { ctx -> joshxviii.plantz.client.renderer.PlantPotMinecartRenderer(ctx) }
            it.registerBlockEntityRenderer(joshxviii.plantz.item.PazItems.GARDEN_GNOME_BLOCK_ENTITY.get()) { ctx -> joshxviii.plantz.client.renderer.GardenGnomeBlockRenderer(ctx) }
            it.registerBlockEntityRenderer(joshxviii.plantz.item.PazItems.SUN_BATTERY_BLOCK_ENTITY.get()) { ctx -> joshxviii.plantz.client.renderer.SunBatteryRenderer() }
            it.registerBlockEntityRenderer(joshxviii.plantz.item.PazItems.TIME_MACHINE_BLOCK_ENTITY.get()) { _ -> joshxviii.plantz.client.renderer.TimeMachineRenderer() }
            it.registerBlockEntityRenderer(joshxviii.plantz.item.PazItems.FLAG_BLOCK_ENTITY.get()) { ctx -> joshxviii.plantz.client.renderer.FlagRenderer(ctx) }
            it.registerEntityRenderer(PazEntities.BALLOON.get()) { ctx -> joshxviii.plantz.client.renderer.entity.BalloonRenderer(ctx) }
            projectile(it, PazEntities.PAINT_BALL.get(), SmallProjectileModel.LAYER_LOCATION, ::SmallProjectileModel)
            it.registerEntityRenderer(PazEntities.POWDER_SNOW_CHUNK.get()) { ctx -> net.minecraft.client.renderer.entity.NoopRenderer(ctx) }
        }
        thedarkcolour.kotlinforforge.forge.FORGE_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.event.entity.player.ItemTooltipEvent::class.java) { e ->
            e.toolTip.addAll(1.coerceAtMost(e.toolTip.size), joshxviii.plantz.forge.PazGear.tooltip(e.itemStack))
        }
        // upstream adds these layers to every living thing's renderer: paint for all, gear, butter and the worn plant for humanoids
        MOD_BUS.addListener(EventPriority.NORMAL, false, EntityRenderersEvent.AddLayers::class.java) { ev ->
            val renderers = java.util.Collections.newSetFromMap(java.util.IdentityHashMap<Any, Boolean>())
            for (skin in ev.skins) ev.getSkin<net.minecraft.client.renderer.entity.LivingEntityRenderer<net.minecraft.world.entity.player.Player, net.minecraft.client.model.EntityModel<net.minecraft.world.entity.player.Player>>>(skin)?.let { renderers.add(it) }
            for (type in net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.values) {
                if (type == net.minecraft.world.entity.EntityType.PLAYER || !net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)) continue
                try { layersFor(ev, type)?.let { renderers.add(it) } } catch (_: ClassCastException) {} // a living thing with a renderer of its own kind
            }
            renderers.forEach { addLayers(it) }
        }
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.RegisterColorHandlersEvent.Item::class.java) { ev ->
            ev.register({ stack, layer -> if (layer == 0) joshxviii.plantz.item.RewardLetterItem.color(stack) else 0xFFFFFF }, joshxviii.plantz.item.PazItems.REWARD_LETTER.get())
            ev.register({ stack, layer -> if (layer == 0 && !joshxviii.plantz.mail.LetterData.isOpen(stack)) 0xCA3D32 else 0xFFFFFF }, joshxviii.plantz.item.PazItems.LETTER.get())
            ev.register({ stack, layer -> if (layer == 0) joshxviii.plantz.item.DyeBlasterItem.loadedColor(stack)?.fireworkColor ?: 0xFFFFFF else 0xFFFFFF },
                joshxviii.plantz.item.PazItems.DYE_BLASTER.get())
        }
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.ModelEvent.RegisterAdditional::class.java) { ev ->
            ev.register(joshxviii.plantz.client.renderer.GearAttachmentLayer.SKATE_LEFT)
            ev.register(joshxviii.plantz.client.renderer.GearAttachmentLayer.SKATE_RIGHT)
        }
        MOD_BUS.addListener(EventPriority.NORMAL, false, net.minecraftforge.client.event.RegisterParticleProvidersEvent::class.java) { joshxviii.plantz.client.PazParticles.register(it) }
        MOD_BUS.addListener(EventPriority.NORMAL, false, FMLClientSetupEvent::class.java) { ev ->
            ev.enqueueWork {
                joshxviii.plantz.client.renderer.GearItemProperties.register()
                for ((egg, item) in listOf("browncoat" to joshxviii.plantz.item.PazItems.BROWN_COAT_SPAWN_EGG.get(), "all_star" to joshxviii.plantz.item.ZombieSpawnEggs.ALL_STAR.get(),
                        "imp" to joshxviii.plantz.item.ZombieSpawnEggs.IMP.get(), "digger_zombie" to joshxviii.plantz.item.ZombieSpawnEggs.DIGGER_ZOMBIE.get(),
                        "robo_zombie" to joshxviii.plantz.item.ZombieSpawnEggs.ROBO_ZOMBIE.get(), "super_brainz" to joshxviii.plantz.item.ZombieSpawnEggs.SUPER_BRAINZ.get(),
                        "electric_slide" to joshxviii.plantz.item.ZombieSpawnEggs.ELECTRIC_SLIDE.get(), "gargantuar" to joshxviii.plantz.item.ZombieSpawnEggs.GARGANTUAR.get()))
                    ItemProperties.register(item, pazResource("variant")) { stack, _, _, _ -> joshxviii.plantz.item.ZombieSpawnEggs.variantIndex(stack, egg) }
                ItemProperties.register(joshxviii.plantz.item.PazItems.SUN_BATTERY.get(), pazResource("battery_empty")) { stack, _, _, _ ->
                    if (joshxviii.plantz.item.SunStorage.stored(stack) == 0) 1f else 0f }
                ItemProperties.register(joshxviii.plantz.item.PazItems.WATERING_CAN.get(), pazResource("has_water")) { stack, _, _, _ ->
                    if (joshxviii.plantz.item.WateringCanItem.water(stack) > 0) 1f else 0f }
                ItemProperties.register(joshxviii.plantz.item.PazItems.GARDENING_GLOVE.get(), pazResource("icon")) { stack, _, _, _ -> SeedPacketIcons.index(stack) / 1000f }
                ItemProperties.register(joshxviii.plantz.item.PazItems.SEED_PACKET.get(), pazResource("icon")) { stack, level, entity, seed ->
                    SeedPacketIcons.value(stack, level, entity, seed)
                }
            }
        }
    }
}
