package joshxviii.plantz.raid

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap
import joshxviii.plantz.PazEffects
import joshxviii.plantz.block.FlagBlockEntity
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.pazResource
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.tags.TagKey
import net.minecraft.world.Difficulty
import net.minecraft.world.effect.MobEffectInstance
import net.minecraft.world.entity.ai.village.poi.PoiManager
import net.minecraft.world.entity.monster.Zombie
import net.minecraft.world.level.GameRules
import net.minecraft.world.level.Level
import net.minecraft.world.level.LevelAccessor
import net.minecraft.world.level.ServerLevelAccessor
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.saveddata.SavedData
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

// Port of upstream raid/{ZombieRaids, RaidUtils}.kt and networking/ZombieRaidResponsePayload.kt.

val INVALID_RAID_SPAWN: TagKey<Block> = TagKey.create(Registries.BLOCK, pazResource("invalid_raid_spawn"))

fun ServerLevel.getZombieRaids(): ZombieRaids = dataStorage.computeIfAbsent(ZombieRaids::load, ::ZombieRaids, "plantz_zombie_raids")
fun ServerPlayer.seenCredits(): Boolean = (this as joshxviii.plantz.forge.mixin.ServerPlayerAccessor).seenCreditsFlag
/** 1.20.1 only has the opposite rule, disableRaids. */
private fun ServerLevel.raidsAllowed() = !gameRules.getBoolean(GameRules.RULE_DISABLE_RAIDS) && difficulty != Difficulty.PEACEFUL

class ZombieRaids : SavedData() {
    val raids = Int2ObjectLinkedOpenHashMap<ZombieRaid>()
    private var nextId = 1
    private var tick = 0

    override fun save(tag: CompoundTag): CompoundTag {
        tag.put("zombie_raids", ListTag().also { l -> for (e in raids.int2ObjectEntrySet()) l.add(e.value.save().also { it.putInt("id", e.intKey) }) })
        tag.putInt("next_id", nextId); tag.putInt("tick", tick)
        return tag
    }

    fun tick(level: ServerLevel) {
        if (raids.isEmpty()) { activeRaidCenters.remove(level.dimension()); return }
        tick++
        val it = raids.values.iterator()
        while (it.hasNext()) {
            val raid = it.next()
            if (!level.raidsAllowed()) raid.stop(level)
            if (raid.isStopped()) {
                if (level.isLoaded(raid.center)) (level.getBlockEntity(raid.center) as? FlagBlockEntity)?.setMaxHealth(refill = true)
                it.remove()
                setDirty()
            } else if (level.isLoaded(raid.center)) raid.tick(level) else raid.pause() // upstream would force the flag's chunk to stay loaded; the raid just waits here
        }
        activeRaidCenters[level.dimension()] = raids.values.filter { r -> !r.isStopped() }.map { r -> r.center }
        if (tick % 200 == 0) setDirty()
    }

    /** [omen]: strength of the Zombie Omen that starts it (0 = none, amplifier + 1 otherwise). */
    fun createOrExtendZombieRaid(player: ServerPlayer, waveCount: Int = 0, omen: Float = 0f): ZombieRaid? {
        if (player.isSpectator) return null
        val level = player.serverLevel()
        val flag = findFlag(level, player.blockPosition()) ?: return null
        if (!level.raidsAllowed()) return null
        val raid = getNearbyRaid(flag, 16) ?: ZombieRaid(center = flag, numWaves = waveCount)
        if (raid.startedBy == null) raid.startedBy = player.uuid
        if (raid.status == ZombieRaid.ZombieRaidStatus.INIT && !raids.containsValue(raid)) {
            raids.put(++nextId, raid)
            level.players().filter { it.blockPosition().distSqr(flag) < ZombieRaid.RAID_DISTANCE * ZombieRaid.RAID_DISTANCE }.forEach {
                it.sendSystemMessage(ZombieRaid.getStartMessage(player.seenCredits()))
                raid.players.add(it)
            }
            if (omen > 0f) raid.absorbOmen(omen)
        }
        raid.starterHasSeenCredits = raid.starterHasSeenCredits || player.seenCredits()
        setDirty()
        return raid
    }

    fun getNearbyRaid(pos: BlockPos, maxDist: Int): ZombieRaid? =
        raids.values.filter { !it.isStopped() && it.center.distSqr(pos) < maxDist.toDouble() * maxDist }.minByOrNull { it.center.distSqr(pos) }

    companion object {
        const val MAX_FLAG_DISTANCE = 64
        fun load(tag: CompoundTag): ZombieRaids = ZombieRaids().apply {
            tag.getList("zombie_raids", 10).forEach { raids.put((it as CompoundTag).getInt("id"), ZombieRaid.load(it)) }
            nextId = tag.getInt("next_id"); tick = tag.getInt("tick")
        }
        fun findFlag(level: ServerLevel, near: BlockPos, distance: Int = MAX_FLAG_DISTANCE): BlockPos? =
            level.poiManager.findClosest({ it.`is`(joshxviii.plantz.item.PazItems.PLANTZ_FLAG_POI.key!!) }, near, distance, PoiManager.Occupancy.ANY).orElse(null)

        fun raidCenterNear(level: ServerLevel, pos: BlockPos): BlockPos? = level.getZombieRaids().getNearbyRaid(pos, ZombieRaid.RAID_DISTANCE)?.center

        private val activeRaidCenters = ConcurrentHashMap<ResourceKey<Level>, List<BlockPos>>()
        fun isNearActiveRaid(dimension: ResourceKey<Level>, pos: BlockPos): Boolean =
            activeRaidCenters[dimension]?.any { it.distSqr(pos) < ZombieRaid.RAID_DISTANCE.toDouble() * ZombieRaid.RAID_DISTANCE } ?: false
        fun clearActiveRaidCenters() = activeRaidCenters.clear()
    }
}

object RaidLoot {
    private fun raid(name: String) = pazResource("raid/mail_reward_$name")
    val MAIL_REWARD_DEFAULT_EASY = raid("default_easy"); val MAIL_REWARD_DEFAULT_HARD = raid("default_hard"); val MAIL_REWARD_BUCKET = raid("bucket")
    val MAIL_REWARD_HALFTIME = raid("halftime"); val MAIL_REWARD_DISCO_PARTY = raid("disco_party"); val MAIL_REWARD_WINTER = raid("winter")
    val MAIL_REWARD_ZOMBOWEEN = raid("zomboween"); val MAIL_REWARD_PIRATE = raid("pirate"); val MAIL_REWARD_ARMY = raid("army")
    val MAIL_REWARD_LEAGUE = raid("league"); val MAIL_REWARD_ZOMBOSS = raid("zomboss"); val MAIL_REWARDS_BONUS = raid("bonus")
}

data class CompletedWave(val type: WaveType, val pos: BlockPos? = null, val boss: BossType? = null) {
    fun save(): CompoundTag = CompoundTag().also { t ->
        t.putString("type", type.serializedName); pos?.let { t.put("wave_pos", NbtUtils.writeBlockPos(it)) }; boss?.let { t.putString("boss_type", it.serializedName) }
    }
    companion object {
        fun load(t: CompoundTag) = CompletedWave(WaveType.byName(t.getString("type")) ?: WaveType.DEFAULT,
            if (t.contains("wave_pos")) NbtUtils.readBlockPos(t.getCompound("wave_pos")) else null, BossType.byName(t.getString("boss_type")))
    }
}

/** The waves a hero still gets mail for (upstream: a field on the player; here in the player's own saved data). */
object GardenHeroRewards {
    private const val KEY = "plantz:CompletedWaveList"
    fun collectRewards(player: ServerPlayer): MutableList<CompletedWave> {
        val list = player.persistentData.getList(KEY, 10).mapTo(mutableListOf()) { CompletedWave.load(it as CompoundTag) }
        player.persistentData.remove(KEY)
        // hero status from a command: one normal reward per level
        if (list.isEmpty()) repeat((player.getEffect(PazEffects.GARDEN_HERO.get())?.amplifier ?: 0) + 1) { list.add(CompletedWave(WaveType.DEFAULT)) }
        return list
    }
    fun setPlayerRewards(player: ServerPlayer, waves: List<CompletedWave>) {
        player.persistentData.put(KEY, ListTag().also { l -> waves.forEach { l.add(CompletedWave(it.type, boss = it.boss).save()) } })
        player.addEffect(MobEffectInstance(PazEffects.GARDEN_HERO.get(), ZombieRaid.GARDEN_HERO_EFFECT_DURATION, (waves.size - 1).coerceAtLeast(0), false, true))
    }
}

/** Snapshot of a raider, used to find it again after its chunk unloads or the world is reopened. */
data class RaiderRecord(val uuid: UUID, val wave: Int, val health: Float, val pos: BlockPos, val isLeader: Boolean, val isBoss: Boolean) {
    fun save(): CompoundTag = CompoundTag().also {
        it.putUUID("uuid", uuid); it.putInt("wave", wave); it.putFloat("health", health); it.put("pos", NbtUtils.writeBlockPos(pos))
        it.putBoolean("is_leader", isLeader); it.putBoolean("is_boss", isBoss)
    }
    companion object {
        fun load(t: CompoundTag) = RaiderRecord(t.getUUID("uuid"), t.getInt("wave"), t.getFloat("health"), NbtUtils.readBlockPos(t.getCompound("pos")), t.getBoolean("is_leader"), t.getBoolean("is_boss"))
        fun save(z: PazZombie, wave: Int) = RaiderRecord(z.uuid, wave, z.getEffectiveRaidHealth(), z.blockPosition(), z.isRaidLeader, z.isRaidBoss)
        fun loadInto(z: PazZombie, r: RaiderRecord) { z.isFromRaid = true; z.isRaidLeader = r.isLeader; z.isRaidBoss = r.isBoss }
    }
}

class PazZombieGroupData(val isRaider: Boolean = false, val isBoss: Boolean = false, val isCountedTowardRaidHealth: Boolean = true, val ignoreFlag: Boolean = false) :
    Zombie.ZombieGroupData(false, false)

fun PazZombie.getEffectiveRaidHealth(): Float = if (addsHealthToRaid) health else 0f
fun PazZombie.isActiveInRaid(): Boolean = isFromRaid && isAlive
fun PazZombie.isBoss(): Boolean = isRaidBoss
fun PazZombie.isLeader(): Boolean = isRaidLeader

// region what the client is told (every tick while in a raid)
data class RaidDetails(val flagHealth: Float = 0f, val flagMaxHealth: Float = 0f, val remainingBossHealth: Float = 0f, val totalBossHealth: Float = 0f, val remainingRaiders: Int = 0)

class ZombieRaidClientData(
    val id: UUID, val status: ZombieRaid.ZombieRaidStatus = ZombieRaid.ZombieRaidStatus.STOPPED, val waves: List<CompletedWave> = listOf(),
    val numWaves: Int = 0, val waveTimer: Int = 0, val activeTime: Int = 0, val plantProgressBar: Float = 0f, val zombieProgressBar: Float = 0f,
    val bossProgressBar: Float = 0f, val seenCredits: Boolean = false, val bossChance: Float = 0f, val details: RaidDetails = RaidDetails(),
) {
    fun currentWaveNumber(): Int = waves.size
    fun currentWaveType(): CompletedWave? = waves.lastOrNull()
    fun isFinalWave(): Boolean = waves.size == numWaves
    fun bossIsAlive(): Boolean = bossProgressBar > 0f

    fun write(b: FriendlyByteBuf) {
        b.writeUUID(id); b.writeEnum(status)
        b.writeCollection(waves) { o, w -> o.writeEnum(w.type); o.writeByte(w.boss?.ordinal ?: -1) }
        b.writeVarInt(numWaves); b.writeInt(waveTimer); b.writeVarInt(activeTime)
        for (f in floatArrayOf(plantProgressBar, zombieProgressBar, bossProgressBar, bossChance, details.flagHealth, details.flagMaxHealth, details.remainingBossHealth, details.totalBossHealth)) b.writeFloat(f)
        b.writeBoolean(seenCredits); b.writeVarInt(details.remainingRaiders)
    }
    companion object {
        fun read(b: FriendlyByteBuf): ZombieRaidClientData {
            val id = b.readUUID(); val status = b.readEnum(ZombieRaid.ZombieRaidStatus::class.java)
            val waves = b.readList { i -> CompletedWave(i.readEnum(WaveType::class.java), boss = BossType.entries.getOrNull(i.readByte().toInt())) }
            val num = b.readVarInt(); val timer = b.readInt(); val time = b.readVarInt(); val f = FloatArray(8) { b.readFloat() }
            val credits = b.readBoolean(); val left = b.readVarInt()
            return ZombieRaidClientData(id, status, waves, num, timer, time, f[0], f[1], f[2], credits, f[3], RaidDetails(f[4], f[5], f[6], f[7], left))
        }
    }
}
// endregion
