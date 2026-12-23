package joshxviii.plantz.ai

import net.minecraft.util.StringRepresentable

/** Zombie's state used for Animations and some Behavior. (Upstream ai/ZombieState.kt; synced as INT ordinal.) */
enum class ZombieState(val title: String, val id: Int) : StringRepresentable {
    IDLE("idle", 0),
    EMERGING("emerging", 1),
    RETREATING("retreating", 2),
    FLYING("flying", 3);
    override fun getSerializedName(): String = this.title
    companion object { fun byId(id: Int): ZombieState = entries.getOrElse(id) { IDLE } }
}
