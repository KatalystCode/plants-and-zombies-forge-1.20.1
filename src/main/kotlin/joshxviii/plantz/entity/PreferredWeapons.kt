package joshxviii.plantz.entity

import net.minecraft.tags.TagKey
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack

/** 26.x Mob.getPreferredWeaponType: a mob takes a weapon from its list whatever it does, and never swaps one for something else. null = decide as usual. */
fun preferredWeapon(preferred: TagKey<Item>, new: ItemStack, current: ItemStack): Boolean? = when {
    current.isEmpty -> null
    current.`is`(preferred) && !new.`is`(preferred) -> false
    !current.`is`(preferred) && new.`is`(preferred) -> true
    else -> null
}
