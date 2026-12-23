package joshxviii.plantz

import com.google.gson.JsonParser
import net.minecraft.sounds.SoundEvent
import net.minecraftforge.registries.DeferredRegister
import net.minecraftforge.registries.ForgeRegistries
import net.minecraftforge.registries.RegistryObject

/**
 * Port of upstream PazSounds.kt. Every event in our own assets/plantz/sounds.json is registered automatically,
 * so new sounds from upstream only need sounds.json + the .ogg files. Named vals below are the ones code uses.
 */
object PazSounds {
    val SOUND_EVENTS: DeferredRegister<SoundEvent> = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, "plantz")
    private val byName = HashMap<String, RegistryObject<SoundEvent>>()

    init {
        val names = PazSounds::class.java.getResourceAsStream("/assets/plantz/sounds.json")!!.reader().use {
            JsonParser.parseReader(it).asJsonObject.keySet()
        }
        for (n in names) byName[n] = SOUND_EVENTS.register(n) { SoundEvent.createVariableRangeEvent(pazResource(n)) }
    }

    fun get(name: String): SoundEvent = byName[name]?.get() ?: error("plantz sound '$name' missing from sounds.json")

    /** a newer Minecraft sound, if a backport mod (Vanilla Backport, Trials) brings it; else the 1.20.1 stand-in */
    fun newer(id: String, standIn: SoundEvent): SoundEvent = ForgeRegistries.SOUND_EVENTS.getValue(net.minecraft.resources.ResourceLocation(id)) ?: standIn

    val PROJECTILE_SHOOT: SoundEvent get() = get("entity.projectile.shoot")
    val ZOMBIE_EATS: SoundEvent get() = get("entity.zombie.eat")
    val SUN_PICKUP: SoundEvent get() = get("entity.sun.pickup")
    val PLANT_GLOW: SoundEvent get() = get("entity.plant.glow")
    val PLANT_GENERATE_SUN: SoundEvent get() = get("entity.plant.generate_sun")
    val PLANT_HURT: SoundEvent get() = get("entity.plant.hurt")
}
