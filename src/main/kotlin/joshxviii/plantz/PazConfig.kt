package joshxviii.plantz

import com.google.gson.GsonBuilder
import net.minecraft.world.entity.EntityType
import net.minecraftforge.fml.loading.FMLPaths
import net.minecraftforge.registries.ForgeRegistries
import org.apache.logging.log4j.LogManager
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.reader
import kotlin.io.path.writer
import kotlin.math.pow

/** Upstream PazConfig.ServerConfig, same file, same keys, same defaults (config/plants-and-zombies/paz-server.json). */
data class ServerConfig(
    var coopPlanting: Boolean = true,
    var playerCreditForPlantKills: Boolean = false,
    var seedGrowTime: Int = 12000,
    var extraGrowTimePerSun: Int = 2400,
    var zenPotTimeReduction: Double = 0.25,
    var hydrationSunReduction: Double = 0.5,
    var plantPotDamageReduction: Double = 0.5,
    var poweredUpCooldownReduction: Double = 0.2,
    var coffeeBuffDuration: Int = 48_000,
    var pumpkinArmorAmount: Int = 35,
    var sunCostTamingThreshold: Int = 30,
    var plantCooldownEnabled: Boolean = false,
    var plantCooldownTime: Double = 4.0,
    var plantCooldownTimePerSun: Double = 2.5,
    var solarBatteryMax: Int = 512,
    var defaultPlantEntityLimit: Int = 30,
    var customPlantEntityLimits: MutableMap<String, Int> = mutableMapOf(
        "plantz:melonpult" to 20, "plantz:winter_melon" to 20, "plantz:doomshroom" to 20, "plantz:coffeebean" to -1, "plantz:grave_buster" to -1),
    var alloyCosts: MutableMap<String, Int> = mutableMapOf(
        "plantz:zombie_turret" to 12, "plantz:zombie_drone" to 8, "plantz:electro_turret" to 10, "plantz:lawn_mower" to 14),
    var sunCosts: MutableMap<String, Int> = mutableMapOf(
        "plantz:sunflower" to 5, "plantz:marigold" to 5, "plantz:peashooter" to 5, "plantz:wallnut" to 5, "plantz:explode_o_nut" to 5,
        "plantz:chomper" to 7, "plantz:cherrybomb" to 7, "plantz:potatomine" to 3, "plantz:repeater" to 7, "plantz:ice_peashooter" to 7,
        "plantz:fire_peashooter" to 7, "plantz:electric_peashooter" to 8, "plantz:cactus" to 6, "plantz:lightning_reed" to 8,
        "plantz:cabbagepult" to 5, "plantz:kernelpult" to 6, "plantz:melonpult" to 10, "plantz:winter_melon" to 12, "plantz:bonkchoy" to 4,
        "plantz:tanglekelp" to 2, "plantz:puffshroom" to 0, "plantz:scaredyshroom" to 3, "plantz:fumeshroom" to 6, "plantz:sunshroom" to 6,
        "plantz:hypnoshroom" to 7, "plantz:iceshroom" to 5, "plantz:doomshroom" to 14, "plantz:seashroom" to 0, "plantz:coffeebean" to 2,
        "plantz:grave_buster" to 3, "plantz:pumpkin" to 6, "plantz:squash" to 4),
    var graveStoneActivationRange: Double = 24.0,
    var enableExperimentalFeatures: Boolean = false,
    /** Port only: turn it off to keep Doom-shrooms from destroying blocks. When on, the mobGriefing rule still applies, as for creepers. */
    var doomShroomBreaksBlocks: Boolean = true,
)

/** Upstream PazConfig.ClientConfig (config/plants-and-zombies/paz-client.json), changed in game with /pz options. */
data class ClientConfig(
    var showDebugInfo: Boolean = false,
    var splitItemTabs: Boolean = true,
    var showRaidUi: Boolean = true,
    var showSunInfo: Boolean = false,
    var raidMusicChannel: String = "MUSIC",
    /** stands in for 26.x's own Music Toast option, which is off by default too */
    var showMusicToast: Boolean = false,
)

/** Port of upstream PazConfig.kt. */
object PazConfig {
    private val LOGGER = LogManager.getLogger("plantz-config")
    private val GSON = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
    private val defaults = ServerConfig()
    var server = ServerConfig()
    private val path: Path? get() = FMLPaths.CONFIGDIR.get()?.resolve("plants-and-zombies/paz-server.json")
    val client: ClientConfig by lazy {
        val p = clientPath
        val c = if (p != null && p.exists()) try { p.reader().use { GSON.fromJson(it, ClientConfig::class.java) } } catch (e: Exception) { LOGGER.error("Failed to read {}, using defaults (file left as it is)", p, e); return@lazy ClientConfig() } else null
        (c ?: ClientConfig()).also { write(p, it) }
    }
    private val clientPath: Path? get() = FMLPaths.CONFIGDIR.get()?.resolve("plants-and-zombies/paz-client.json")
    fun saveClient() = write(clientPath, client)

    fun load() {
        val p = path ?: return
        server = if (p.exists()) try { p.reader().use { GSON.fromJson(it, ServerConfig::class.java) } ?: ServerConfig() }
            catch (e: Exception) { LOGGER.error("Failed to read {}, using defaults (file left as it is)", p, e); return }
        else ServerConfig()
        save() // writes the file on first start and adds settings that are new in this version
    }
    private fun save() = write(path, server)
    /** clients use the settings of the server they are on (costs in tooltips); their own file stays as it is */
    fun serverJson(): String = GSON.toJson(server)
    fun sync(json: String) { try { server = GSON.fromJson(json, ServerConfig::class.java) } catch (e: Exception) { LOGGER.error("Failed to read the server's config", e) } }
    private fun write(p: Path?, config: Any) {
        if (p == null) return
        try { Files.createDirectories(p.parent); p.writer().use { GSON.toJson(config, it) } } catch (e: Exception) { LOGGER.error("Failed to save {}", p, e) }
    }

    val COFFEE_BUFF_DURATION: Int get() = server.coffeeBuffDuration.coerceAtLeast(0)
    val COOP_PLANTING: Boolean get() = server.coopPlanting
    val PLAYER_CREDIT_FOR_PLANT_KILLS: Boolean get() = server.playerCreditForPlantKills
    val HYDRATION_SUN_REDUCTION: Double get() = 1.0 - server.hydrationSunReduction.coerceIn(0.0, 1.0)
    val PLANT_POT_DAMAGE_REDUCTION: Double get() = 1.0 - server.plantPotDamageReduction.coerceIn(0.0, 1.0)
    val POWERED_UP_COOLDOWN_REDUCTION: Double get() = 1.0 - server.poweredUpCooldownReduction.coerceIn(0.0, 1.0)
    fun getAlloyCost(type: EntityType<*>?): Int = key(type)?.let { server.alloyCosts[it] ?: defaults.alloyCosts[it] }?.coerceAtLeast(0) ?: 0
    val SUN_BATTERY_MAX: Int get() = server.solarBatteryMax.coerceAtLeast(0)
    val SHOW_SUN_INFO: Boolean get() = client.showSunInfo
    val EXPERIMENTAL_FEATURES_ENABLED: Boolean get() = server.enableExperimentalFeatures
    val DOOM_SHROOM_BREAKS_BLOCKS: Boolean get() = server.doomShroomBreaksBlocks
    val PUMPKIN_ARMOR_AMOUNT: Int get() = server.pumpkinArmorAmount.coerceAtLeast(0)
    val GRAVESTONE_ACTIVATION_RANGE: Double get() = server.graveStoneActivationRange

    fun getGrowTime(sunCost: Int, zenBuff: Boolean): Int {
        val time = server.seedGrowTime.coerceAtLeast(0) + sunCost * server.extraGrowTimePerSun.coerceAtLeast(0)
        return if (zenBuff) (time * (1.0 - server.zenPotTimeReduction.coerceIn(0.0, 1.0))).toInt() else time
    }
    private fun key(type: EntityType<*>?): String? = type?.let { ForgeRegistries.ENTITY_TYPES.getKey(it)?.toString() }
    val PLANT_COOLDOWN_ENABLED: Boolean get() = server.plantCooldownEnabled
    fun getCooldownTime(sunCost: Int): Float = (server.plantCooldownTime + sunCost * server.plantCooldownTimePerSun).toFloat().coerceAtLeast(1f)
    fun getSunCost(type: EntityType<*>?): Int {
        val key = key(type) ?: return 0
        return (server.sunCosts[key] ?: defaults.sunCosts[key] ?: -1).coerceAtLeast(-1)
    }
    fun getEntityLimit(type: EntityType<*>?): Int = (server.customPlantEntityLimits[key(type)] ?: server.defaultPlantEntityLimit).coerceAtLeast(-1)
    fun getTameChance(type: EntityType<*>?): Double = tameChanceForCost(getSunCost(type))
    fun tameChanceForCost(sunCost: Int): Double {
        val a = server.sunCostTamingThreshold
        val cost = sunCost.coerceAtMost(a)
        return ((a - cost).toDouble() / (a + cost).toDouble()).pow(3).coerceIn(0.02, 1.0) // higher exponent = harder to tame
    }
}
