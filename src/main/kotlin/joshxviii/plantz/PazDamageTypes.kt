package joshxviii.plantz

import net.minecraft.core.registries.Registries
import net.minecraft.resources.ResourceKey
import net.minecraft.world.damagesource.DamageSource
import net.minecraft.world.damagesource.DamageType
import net.minecraft.world.entity.Entity
import net.minecraft.world.level.Level

/** Port of upstream PazDamageTypes.kt (types are data in data/plantz/damage_type, same as 26.x). */
object PazDamageTypes {
    val PLANT: ResourceKey<DamageType> = key("plant")
    val ZOMBIE_EAT: ResourceKey<DamageType> = key("zombie_eat")
    val PIERCING_PROJECTILE: ResourceKey<DamageType> = key("piercing_projectile")
    val PLANT_EXPLODE: ResourceKey<DamageType> = key("plant_explode")
    val PLANT_FREEZE: ResourceKey<DamageType> = key("plant_freeze")
    val PLANT_FIRE: ResourceKey<DamageType> = key("plant_fire")
    val PLANT_ELECTRIC: ResourceKey<DamageType> = key("plant_electric")
    val ZAP: ResourceKey<DamageType> = key("electric_zap")
    val ZOMBIE_TRAMPLE: ResourceKey<DamageType> = key("zombie_trample")
    val PAINT: ResourceKey<DamageType> = key("paint")
    val PLANT_CHOMP: ResourceKey<DamageType> = key("plant_chomp")
    val PLANT_FUME: ResourceKey<DamageType> = key("plant_fume")
    val TOXIC: ResourceKey<DamageType> = key("toxic")
    val ZOMBIE_SMASH: ResourceKey<DamageType> = key("zombie_smash")
    val ZOMBIE_EXPLODE: ResourceKey<DamageType> = key("zombie_explode")
    val ZOMBIE_ENERGY: ResourceKey<DamageType> = key("zombie_energy")
    val ZOMBIE_ELECTRIC: ResourceKey<DamageType> = key("zombie_electric")
    val ENERGY: ResourceKey<DamageType> = key("energy")
    val MOWED: ResourceKey<DamageType> = key("mowed")
    val WALLNUT_BOWLING: ResourceKey<DamageType> = key("wallnut_bowling")

    private fun key(name: String) = ResourceKey.create(Registries.DAMAGE_TYPE, pazResource(name))

    /** 26.x damageSources().source(key, direct, causing) is private in 1.20.1. */
    fun source(level: Level, key: ResourceKey<DamageType>, direct: Entity?, causing: Entity?): DamageSource =
        DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(key), direct, causing)
}
