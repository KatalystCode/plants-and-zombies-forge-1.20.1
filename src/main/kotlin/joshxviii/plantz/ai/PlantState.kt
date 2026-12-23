package joshxviii.plantz.ai

import net.minecraft.util.StringRepresentable

/** The Plant's state used for Animations and Behavior. (Upstream ai/PlantState.kt; stream codecs dropped: synced as INT ordinal.) */
enum class PlantState(val title: String, val id: Int) : StringRepresentable {
    INIT("init", 0),
    IDLE("idle", 1),
    GROWING("growing", 2),
    ACTION("action", 3),
    COOLDOWN("cooldown", 4),
    RECHARGE("recharge", 5),
    SLEEP("sleep", 6);
    override fun getSerializedName(): String = this.title
    companion object {
        fun byId(id: Int): PlantState = entries.getOrElse(id) { IDLE }
    }
}
