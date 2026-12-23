package joshxviii.plantz

import joshxviii.plantz.entity.plant.Plant
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.OwnableEntity
import net.minecraft.world.entity.TamableAnimal
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.projectile.Projectile

// Port of the owner helpers in upstream Utils.kt. 26.x OwnableEntity.rootOwner -> walk owners by hand.

val OwnableEntity.rootOwnerCompat: Entity?
    get() {
        var cur: Entity? = owner
        var guard = 0
        while (cur is OwnableEntity && cur.owner != null && guard++ < 16) cur = cur.owner
        return cur
    }

fun extractRootOwner(entity: Entity): Entity? = when (entity) {
    is OwnableEntity -> entity.rootOwnerCompat
    is Projectile -> (entity.owner as? OwnableEntity)?.rootOwnerCompat ?: entity.owner
    else -> null
}

fun Entity.hasSameRootOwner(target: Entity?): Boolean {
    if (target == null) return false
    // co-op planting (upstream config default true): tame plants are friendly to all players and tame pets
    if (this is Plant && this.isTame && PazConfig.COOP_PLANTING && ((target is TamableAnimal && target.isTame) || target is Player)) return true
    val owner = extractRootOwner(this) ?: return false
    if (owner == target) return true
    val targetOwner = extractRootOwner(target) ?: return false
    return owner == targetOwner
}
