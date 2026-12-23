package joshxviii.plantz.client

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import com.mojang.logging.LogUtils
import joshxviii.plantz.PazConfig
import joshxviii.plantz.PazEntities
import joshxviii.plantz.entity.blueprint_machines.LawnMower
import joshxviii.plantz.forge.PazNetwork
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.toasts.Toast
import net.minecraft.client.gui.components.toasts.ToastComponent
import net.minecraft.client.renderer.DimensionSpecialEffects
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.util.Mth
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityType
import net.minecraft.world.phys.Vec3
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent
import net.minecraftforge.registries.ForgeRegistries
import java.lang.reflect.Proxy

/** 26.x dimension type: no sky box, fog in the biome's own colour, whatever the time. */
object TimeSky : DimensionSpecialEffects(Float.NaN, false, SkyType.NONE, false, false) {
    override fun getBrightnessDependentFogColor(color: Vec3, brightness: Float): Vec3 = color
    override fun isFoggyAt(x: Int, z: Int): Boolean = false
    override fun getSunriseColor(time: Float, partial: Float): FloatArray? = null
    fun register(ev: RegisterDimensionSpecialEffectsEvent) = ev.register(pazResource("time_space"), this)
}

/** Lets go of the mower when the use key is up (upstream PazClientNetwork). */
fun registerMowerHook() {
    LawnMower.clientGrabHook = { mower ->
        val mc = Minecraft.getInstance()
        if (mower.grabberId == mc.player?.id && !mc.options.keyUse.isDown) PazNetwork.toServer(PazNetwork.ReleaseLawnMower(mower.id))
    }
}

/**
 * 26.x shows a "now playing" note at the top left when music starts, if its Music Toast option is on (default: never); upstream names the raid's song in it.
 * 1.20.1 has neither, so this is the note for the raid music, behind an option of ours with the same default.
 */
class NowPlayingToast(private val song: Component) : Toast {
    companion object {
        private val NOTE = ResourceLocation("textures/particle/note.png")
        fun show(layer: String) { if (PazConfig.client.showMusicToast) Minecraft.getInstance().toasts.addToast(NowPlayingToast(Component.translatable("music.plantz.raid.$layer"))) }
    }
    private val textWidth = Minecraft.getInstance().font.width(song)
    override fun width(): Int = 30 + textWidth + 7
    override fun height(): Int = 32
    override fun render(g: GuiGraphics, toasts: ToastComponent, time: Long): Toast.Visibility {
        // the advancement toast's frame, stretched to the text
        val left = width() / 2; val right = width() - left
        g.blit(Toast.TEXTURE, 0, 0, 0, 0, left, 32)
        g.blit(Toast.TEXTURE, left, 0, 160 - right, 0, right, 32)
        val c = Mth.hsvToRgb((time % 3000) / 3000f, 0.7f, 1f)
        g.setColor((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f, 1f)
        g.blit(NOTE, 7, 8, 16, 16, 0f, 0f, 8, 8, 8, 8)
        g.setColor(1f, 1f, 1f, 1f)
        g.drawString(toasts.minecraft.font, song, 30, 12, -1, false)
        return if (time >= 5000 * toasts.notificationDisplayTimeMultiplier) Toast.Visibility.HIDE else Toast.Visibility.SHOW
    }
}

/**
 * Upstream ships light levels for LambDynamicLights (assets/plantz/dynamiclights/entity). The 1.20.1 versions of that mod (LambDynamicLights, Sodium Dynamic Lights)
 * can't read these files, so they are read here and handed over through its API. Does nothing without such a mod.
 */
object DynamicLights {
    private val LOG = LogUtils.getLogger()
    private val FILES = listOf("electric_peashooter", "fire_peashooter", "hypnoshroom", "ice_peashooter", "lightning_reed", "sun")
    var registered = 0; private set
    fun register() {
        val handlers = try { Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandlers") } catch (_: Throwable) { return }
        try {
            val type = Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandler")
            val method = handlers.getMethod("registerDynamicLightHandler", EntityType::class.java, type)
            for (f in FILES) {
                val json = DynamicLights::class.java.getResourceAsStream("/assets/plantz/dynamiclights/entity/$f.json")!!.reader().use { JsonParser.parseReader(it).asJsonObject }
                val entity = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation(json.getAsJsonObject("match")["type"].asString)) ?: continue
                val level: JsonElement = json["luminance"]
                val dry = if (level.isJsonObject) level.asJsonObject["dry"].asInt else level.asInt
                val wet = if (level.isJsonObject) level.asJsonObject["wet"].asInt else dry
                method.invoke(null, entity, Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, m, args -> when (m.name) {
                    "getLuminance" -> if ((args[0] as Entity).isInWaterOrRain) wet else dry
                    "isWaterSensitive" -> false
                    "hashCode" -> System.identityHashCode(proxy); "equals" -> proxy === args[0]; "toString" -> "plantz light"
                    else -> null
                } })
                registered++
            }
            LOG.info("Dynamic lights: {} entities", registered)
        } catch (e: Throwable) { LOG.warn("Dynamic lights mod found, but its API is a different one", e) }
    }
}
