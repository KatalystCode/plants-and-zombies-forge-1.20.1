package joshxviii.plantz.entity

import joshxviii.plantz.item.PazItems
import net.minecraft.util.RandomSource
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Port of upstream entity/ZombieEquipment.kt (cones, buckets, screen doors, coffins for spawned zombies). */
object ZombieEquipment {
    val CONE = { ItemStack(PazItems.CONE.get()) }
    val BUCKET = { ItemStack(Items.BUCKET) }
    val DOOR = { ItemStack(PazItems.DOOR_SHIELD.get()).also { it.damageValue = RandomSource.create().nextIntBetweenInclusive(250, 300) } }
    val COFFIN = { ItemStack(PazItems.COFFIN.get()) }

    fun Zombie.equipZombieEquipment(random: RandomSource, equipmentChance: Float) {
        if (getItemBySlot(EquipmentSlot.HEAD).isEmpty) {
            if (random.nextFloat() < 0.28f * equipmentChance) {
                setItemSlot(EquipmentSlot.HEAD, CONE())
                setDropChance(EquipmentSlot.HEAD, 0.02f)
            } else if (random.nextFloat() < 0.11f * equipmentChance && getItemBySlot(EquipmentSlot.HEAD).isEmpty) {
                setItemSlot(EquipmentSlot.HEAD, BUCKET())
                setDropChance(EquipmentSlot.HEAD, 0f)
            }
        }
        if (getItemBySlot(EquipmentSlot.OFFHAND).isEmpty && random.nextFloat() < 0.07f * equipmentChance) {
            setItemSlot(EquipmentSlot.OFFHAND, DOOR())
            setDropChance(EquipmentSlot.OFFHAND, 0f)
        }
        if (getItemBySlot(EquipmentSlot.CHEST).isEmpty && random.nextFloat() < 0.05f * equipmentChance) {
            setItemSlot(EquipmentSlot.CHEST, COFFIN())
            setDropChance(EquipmentSlot.CHEST, 0f)
        }
    }
    fun Zombie.enchantZombieEquipment(random: RandomSource, difficulty: net.minecraft.world.DifficultyInstance) {
        val head = getItemBySlot(EquipmentSlot.HEAD)
        if ((head.`is`(PazItems.CONE.get()) || head.`is`(Items.BUCKET)) && random.nextFloat() < 0.5f * difficulty.specialMultiplier)
            setItemSlot(EquipmentSlot.HEAD, joshxviii.plantz.raid.WaveType.enchantMobSpawn(random, head, difficulty))
    }
}
