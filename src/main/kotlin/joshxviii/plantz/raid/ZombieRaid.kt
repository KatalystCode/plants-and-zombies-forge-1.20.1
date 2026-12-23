package joshxviii.plantz.raid

import com.google.common.collect.Maps
import com.google.common.collect.Sets
import joshxviii.plantz.*
import joshxviii.plantz.ai.ZombieState
import joshxviii.plantz.block.FlagBlockEntity
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.forge.PazNetwork
import joshxviii.plantz.item.PazItems
import net.minecraft.ChatFormatting
import net.minecraft.core.BlockPos
import net.minecraft.core.BlockPos.MutableBlockPos
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.network.chat.Component
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.tags.FluidTags
import net.minecraft.util.Mth
import net.minecraft.util.RandomSource
import net.minecraft.util.StringRepresentable
import net.minecraft.world.Difficulty
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.MobSpawnType
import net.minecraft.world.entity.projectile.FireworkRocketEntity
import net.minecraft.world.item.FireworkRocketItem
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.ChunkPos
import net.minecraft.world.level.levelgen.Heightmap
import net.minecraft.world.phys.AABB
import java.util.*
import java.util.function.Predicate
import kotlin.math.abs
import kotlin.math.pow

/** Port of upstream raid/ZombieRaid.kt (one raid around a Plantz Flag). Advancement triggers come with the advancements batch. */
class ZombieRaid(
    val center: BlockPos,
    var numWaves: Int = 0,
    var ticksActive: Long = 0,
    var zombieRaidOmenLevel: Float = 0f,
    var waves: MutableList<CompletedWave> = mutableListOf(),
    var raidCooldownTicks: Int = PRE_RAID_TICKS,
    var postRaidTicks: Int = 0,
    var totalZombieHealth: Float = 0f,
    var totalBossHealth: Float = 0f,
    var waveTimer: Int = 0,
    var status: ZombieRaidStatus = ZombieRaidStatus.INIT,
    var startedBy: UUID? = null,
    var starterHasSeenCredits: Boolean = false,
    savedRaiders: List<RaiderRecord> = listOf(),
    var bossChance: Float = 0f,
) {
    companion object {
        private fun getVictoryFirework(): ItemStack = ItemStack(Items.FIREWORK_ROCKET).also { rocket ->
            val explosion = CompoundTag().apply {
                putByte("Type", FireworkRocketItem.Shape.BURST.id.toByte())
                putIntArray("Colors", intArrayOf(0xF2C55C, 0xFFD700)); putBoolean("Flicker", true)
            }
            rocket.orCreateTag.put("Fireworks", CompoundTag().apply { putByte("Flight", 1); put("Explosions", ListTag().also { it.add(explosion) }) })
        }

        fun getWaveSpawnCount(difficulty: Difficulty, raid: ZombieRaid): Int {
            //if (creditsUnlocked && omenLevel >= 5) return 20 // Force Zomboss wave with lvl 5 omen and after credits are unlocked
            val baseWaves = 2 + difficulty.id
            val omenBonus = Mth.ceil(raid.zombieRaidOmenLevel * 2)
            val creditsBonus = if (raid.starterHasSeenCredits) 2 else 0
            return (baseWaves + omenBonus + creditsBonus).coerceAtMost(MAXIMUM_WAVE_COUNT)
        }
        fun getStartMessage(creditsUnlocked: Boolean): Component {
            return if (creditsUnlocked) ZOMBIE_RAID_BAR_START_CREDITS else ZOMBIE_RAID_BAR_START
        }
        fun load(tag: CompoundTag): ZombieRaid = ZombieRaid(
            center = NbtUtils.readBlockPos(tag.getCompound("center")),
            numWaves = tag.getInt("wave_count"), ticksActive = tag.getLong("ticks_active"), zombieRaidOmenLevel = tag.getFloat("raid_omen_level"),
            waves = tag.getList("wave_types", 10).mapTo(mutableListOf()) { CompletedWave.load(it as CompoundTag) },
            raidCooldownTicks = tag.getInt("cooldown_ticks"), postRaidTicks = tag.getInt("post_raid_ticks"),
            totalZombieHealth = tag.getFloat("total_health"), totalBossHealth = tag.getFloat("total_boss"), waveTimer = tag.getInt("wave_timer"),
            status = ZombieRaidStatus.entries.firstOrNull { it.serializedName == tag.getString("status") } ?: ZombieRaidStatus.STOPPED,
            startedBy = if (tag.hasUUID("started_by")) tag.getUUID("started_by") else null,
            starterHasSeenCredits = tag.getBoolean("starter_has_seen_credits"),
            savedRaiders = tag.getList("raiders", 10).map { RaiderRecord.load(it as CompoundTag) },
            bossChance = tag.getFloat("boss_chance"),
        )
        val ZOMBIE_RAID_BAR_START: Component = Component.translatable("event.plantz.zombie_raid.start").withStyle(ChatFormatting.GOLD)
        val ZOMBIE_RAID_BAR_START_CREDITS: Component = Component.translatable("event.plantz.zombie_raid.start.after_credits").withStyle(ChatFormatting.GOLD)
        val ZOMBIE_RAID_VICTORY: Component = Component.translatable("event.plantz.zombie_raid.victory").withStyle(ChatFormatting.GOLD)
        val ZOMBIE_RAID_VICTORY_TITLE: Component = Component.translatable("event.plantz.zombie_raid.victory_title").withStyle(ChatFormatting.GOLD).withStyle(ChatFormatting.BOLD)
        val ZOMBIE_RAID_DEFEAT: Component = Component.translatable("event.plantz.zombie_raid.defeat").withStyle(ChatFormatting.RED)
        val ZOMBIE_RAID_DEFEAT_TITLE: Component = Component.translatable("event.plantz.zombie_raid.defeat_title").withStyle(ChatFormatting.DARK_RED).withStyle(ChatFormatting.BOLD)
        const val WAVE_DURATION: Int = 3000 // 2.5 minutes
        const val BOSS_WAVE_DURATION: Int = 4500 // 3.75 minutes
        const val FINAL_WAVE_DURATION: Int = WAVE_DURATION * 2 // 5 minutes
        const val PANIC_START_TIME: Int = 600
        const val MIN_PANIC_DISTANCE: Int = 6
        const val MAX_PANIC_DISTANCE: Int = 12

        const val FLAG_MAX_HEALTH: Int = 500

        const val PRE_RAID_TICKS: Int = 100
        const val POST_RAID_TICKS: Int = 80
        const val SPAWN_DISTANCE: Int = 88
        const val MAX_SPAWN_HEIGHT_DIFFERENCE: Int = 32
        const val RAID_DISTANCE: Int = 160
        const val GARDEN_HERO_EFFECT_DURATION: Int = 72000
        const val COUNTDOWN_BEFORE_LOSS: Int = 200 //10 seconds
        const val MAXIMUM_WAVE_COUNT: Int = 20
        private const val BOSS_CHANCE_GROWTH_FACTOR = 2.5f
        private const val WAVES_UNTIL_GUARANTEED_BOSS = 6f
        private const val BOSS_CHANCE_SPEED_BONUS_WINDOW_SECONDS = 60f
    }

    fun save(): CompoundTag = CompoundTag().also { tag ->
        tag.put("center", NbtUtils.writeBlockPos(center)); tag.putInt("wave_count", numWaves); tag.putLong("ticks_active", ticksActive)
        tag.putFloat("raid_omen_level", zombieRaidOmenLevel); tag.put("wave_types", ListTag().also { l -> waves.forEach { l.add(it.save()) } })
        tag.putInt("cooldown_ticks", raidCooldownTicks); tag.putInt("post_raid_ticks", postRaidTicks)
        tag.putFloat("total_health", totalZombieHealth); tag.putFloat("total_boss", totalBossHealth); tag.putInt("wave_timer", waveTimer)
        tag.putString("status", status.serializedName); startedBy?.let { tag.putUUID("started_by", it) }
        tag.putBoolean("starter_has_seen_credits", starterHasSeenCredits)
        tag.put("raiders", ListTag().also { l -> raiderRecords().forEach { l.add(it.save()) } }); tag.putFloat("boss_chance", bossChance)
    }

    val random: RandomSource = RandomSource.create()
    /** Upstream keeps the players in a vanilla boss bar it then hides on the client; here it's just the list. */
    val id: UUID = UUID.randomUUID()
    val players: MutableSet<ServerPlayer> = LinkedHashSet()
    private val waveZombieMap: MutableMap<Int, MutableSet<PazZombie>> = Maps.newHashMap<Int, MutableSet<PazZombie>>()
    // raiders that are part of the raid but not currently loaded in the world (unloaded chunk or not yet loaded after a restart)
    private val pendingRaiders: MutableMap<UUID, RaiderRecord> = savedRaiders.associateByTo(Maps.newHashMap()) { it.uuid }

    enum class ZombieRaidStatus(private val state: String) : StringRepresentable {
        INIT("init"),
        ONGOING("ongoing"),
        NEXT_WAVE("next_wave"),
        VICTORY("victory"),
        LOSS("loss"),
        STOPPED("stopped"),
        TERMINATE("terminate");

        override fun getSerializedName(): String = state

    }

    fun tick(level: ServerLevel) {
        updateRaid(level)
        if (ticksActive % 20L == 0L) {
            updatePlayers(level)
            updateZombieRaiders(level)
        }
        sendClientUpdate(level)
    }

    fun updateRaid(level: ServerLevel) {
        if (!isStopped()) (level.getBlockEntity(center) as? FlagBlockEntity)
            ?.setMaxHealth(isRaid = true, refill = status == ZombieRaidStatus.INIT)

        if (status == ZombieRaidStatus.INIT) vanishAllWildPlants(level)

        if (isStopped()) return
        ticksActive++
        refreshRaidProfile(level)

        if (postRaidTicks > 0) { postRaidTicks-- // post-loading time
            if (postRaidTicks <= 0) stop(level)
            if (status == ZombieRaidStatus.VICTORY) {
                if (ticksActive % 20L == 0L) {
                    level.addFreshEntity(FireworkRocketEntity(level, center.x + 0.5, center.y.toDouble(), center.z + 0.5, getVictoryFirework()))
                }
            }
            return
        }

        if (
            ((getAliveRaiders() == 0 && raidCooldownTicks > 0) || waveTimer == 0) && !willLoseWhenTimeRunsOut()
        ) {
            raidCooldownTicks-- // pre-loading time
            waveTimer = 0
            if (raidCooldownTicks <= 0) {
                status = ZombieRaidStatus.ONGOING
                raidCooldownTicks = PRE_RAID_TICKS
            }
            else {
                status = ZombieRaidStatus.NEXT_WAVE
                return
            }
        }

        if (waveTimer>0) {
            waveTimer--
            if (willLoseWhenTimeRunsOut() && (waveTimer<=COUNTDOWN_BEFORE_LOSS+20 && waveTimer%20==19 || waveTimer==PANIC_START_TIME)) {// count down before loss
                showTitleMessage(Component.literal(waveTimer.tickSecondFormat()).withStyle(ChatFormatting.RED).withStyle(ChatFormatting.BOLD))
            }
        }

        // victory condition (all zombies dead and all waves completed)
        if (getAliveRaiders() == 0 && isFinalWave()) {
            status = ZombieRaidStatus.VICTORY
            postRaidTicks = POST_RAID_TICKS
            players.forEach { player ->
                joshxviii.plantz.PazCriteria.WIN_ZOMBIE_RAID.trigger(player)
                if (numWaves >= MAXIMUM_WAVE_COUNT && hasRaidStarterSeenCredits(level)) joshxviii.plantz.PazCriteria.WIN_HARDEST_RAID.trigger(player)
                GardenHeroRewards.setPlayerRewards(player, waves)
                player.sendSystemMessage(ZOMBIE_RAID_VICTORY)
                showTitleMessage(ZOMBIE_RAID_VICTORY_TITLE, sound = PazSounds.get("event.raid.victory"), soundSource = SoundSource.MUSIC)
            }
            vanishAllZombies(level)
            return
        }
        // lose condition (flag destroyed)
        else if (!level.getBlockState(center).`is`(PazItems.PLANTZ_FLAG.get())) {
            status = ZombieRaidStatus.LOSS
            postRaidTicks = POST_RAID_TICKS
            players.forEach { player ->
                player.sendSystemMessage(ZOMBIE_RAID_DEFEAT)
                showTitleMessage(ZOMBIE_RAID_DEFEAT_TITLE, sound = PazSounds.get("event.raid.defeat"), soundSource = SoundSource.MUSIC)
            }
            vanishAllZombies(level)
            return
        }

        if (shouldSpawnNextWave()) spawnNextWave(level)
        else if (waveTimer <= 0) {// destroy flag when timer runs out
            (level.getBlockEntity(center) as? FlagBlockEntity)?.destroy()
        }
    }

    fun isNear(level: ServerLevel, pos: BlockPos): Boolean {
        return level.getZombieRaids().getNearbyRaid(pos, RAID_DISTANCE) === this
    }

    private fun validPlayer(): Predicate<ServerPlayer> {
        return Predicate { player: ServerPlayer ->
            player.isAlive && isNear(player.serverLevel(), player.blockPosition())
        }
    }

    private fun updatePlayers(level: ServerLevel) {
        val currentPlayersInRaid: MutableSet<ServerPlayer> = Sets.newHashSet(players)
        val newPlayersInRaid = level.getPlayers( validPlayer() )
        for (player in newPlayersInRaid) if (!currentPlayersInRaid.contains(player)) {
            players.add(player)
            sendClientUpdate(level)
        }
        for (player in currentPlayersInRaid) if (!newPlayersInRaid.contains(player)) {
            sendClientUpdate(level, true)
            players.remove(player)
        }

        if (!isFinalWave()) players.filter { it.hasEffect(PazEffects.ZOMBIE_OMEN.get()) }.forEach(::absorbRaidOmen)
    }

    private fun updateZombieRaiders(level: ServerLevel) {
        // relink raiders that have been loaded back into the world
        val pending = pendingRaiders.values.iterator()
        while (pending.hasNext()) {
            val record = pending.next()
            val entity = level.getEntity(record.uuid)
            if (entity is PazZombie && entity.isAlive) {
                pending.remove()
                addWaveMob(entity, record.wave, level)
                RaiderRecord.loadInto(entity, record)
                setDirty(level)
            }
            else if (level.areEntitiesLoaded(ChunkPos.asLong(record.pos))) {// chunk is loaded but the zombie is gone
                pending.remove()
                totalZombieHealth -= record.health
                if (record.isBoss) totalBossHealth -= record.health
                setDirty(level)
            }
        }

        val zombies: MutableIterator<Map.Entry<Int, MutableSet<PazZombie>>> = waveZombieMap.entries.iterator()
        val toRemove: HashSet<PazZombie> = Sets.newHashSet<PazZombie>()
        while (zombies.hasNext()) {
            val (wave, zombieSet) = zombies.next()
            val unloaded = zombieSet.filter { it.isRemoved && it.removalReason?.shouldSave() == true }
            for (zombie in unloaded) {// keep track of raiders in unloaded chunks until they load back in
                zombieSet.remove(zombie)
                pendingRaiders[zombie.uuid] = RaiderRecord.save(zombie, wave)
            }
            for (zombie in zombieSet) {
                val zombiePos = zombie.blockPosition()
                if (zombie.isRemoved || zombie.level().dimension() !== level.dimension() || this.center.distSqr(zombiePos) >= RAID_DISTANCE * RAID_DISTANCE * 2
                ) {
                    toRemove.add(zombie)
                    continue
                }
                if (
                    willLoseWhenTimeRunsOut() && waveTimer == PANIC_START_TIME &&
                    zombiePos.distSqr(center) > MAX_PANIC_DISTANCE * MAX_PANIC_DISTANCE
                ) {
                    findPanicTeleportPos(level, zombie, 10)?.let { teleportPos ->
                        zombie.state = ZombieState.EMERGING
                        zombie.teleportTo(teleportPos.x + 0.5, teleportPos.y.toDouble(), teleportPos.z + 0.5)
                        zombie.navigation.stop()
                        zombie.setOnGround(true)
                    }
                }
                if (zombie.tickCount <= 600) continue
                if (level.getEntity(zombie.getUUID()) == null) toRemove.add(zombie)
            }
        }
        val bossWasDefeated = toRemove.any { it.isBoss() && it.isDeadOrDying }
        val livingBossWasRemoved = toRemove.any { it.isBoss() && !it.isDeadOrDying }
        for (zombie in toRemove) removeFromRaid(level, zombie, true)
        if (
            bossWasDefeated && !livingBossWasRemoved && isActive() &&
            getBosses().isEmpty() && pendingRaiders.values.none { it.isBoss }
        ) {
            players.forEach { player ->
                player.sendSystemMessage(Component.translatable("event.plantz.zombie_raid.boss.defeat").withStyle(ChatFormatting.GOLD))
                joshxviii.plantz.PazCriteria.BOSS_DEFEAT.trigger(player)
            }
        }
    }

    fun absorbRaidOmen(player: ServerPlayer): Boolean {
        val effect = player.getEffect(PazEffects.ZOMBIE_OMEN.get())?: return false
        val amp = effect.amplifier+1f
        if (status != ZombieRaidStatus.INIT) numWaves += Mth.floor(amp)
        zombieRaidOmenLevel += amp * if (status == ZombieRaidStatus.INIT) 1f else .5f
        player.removeEffect(PazEffects.ZOMBIE_OMEN.get())
        return true
    }

    fun spawnNextWave(level: ServerLevel, forceWaveType: WaveType? = null, forceBossType: BossType? = null) {
        if (getAliveRaiders() == 0) {
            totalZombieHealth = 0f
            totalBossHealth = 0f
        }
        val pos = findRandomSpawnPos(level, 20) ?: return
        val creditsUnlocked = hasRaidStarterSeenCredits(level)
        val waveType = forceWaveType ?: WaveType.pickWaveType(this, creditsUnlocked)
        val bossType = forceBossType ?: if (random.nextFloat() < bossChance) BossType.pickBossType(this, waveType) else null
        waves.add(CompletedWave(waveType, pos, bossType))
        val wave = currentWaveNumber()
        waveTimer = if (wave >= numWaves) FINAL_WAVE_DURATION else if (bossType!=null) BOSS_WAVE_DURATION else WAVE_DURATION

        // Wave spawns
        spawnWave(level, waveType, pos, creditsUnlocked)

        // Boss spawns
        if (bossType!=null) spawnBoss(level, bossType, pos, waveType)

        //next boss chance
        bossChance = calculateBossChance()
        if (isFinalWave()) showTitleMessage(Component.translatable("event.plantz.zombie_raid.final_wave").apply { withStyle(ChatFormatting.RED) }, Component.empty())
        players.forEach { joshxviii.plantz.PazCriteria.RAID_WAVE.trigger(it, currentWaveNumber()) }
    }

    /**
     * Spawns a new wave for this raid.
     */
    private fun spawnWave(
        level: ServerLevel,
        waveType: WaveType,
        pos: BlockPos = currentWave()?.pos ?: BlockPos.ZERO,
        creditsUnlocked: Boolean = hasRaidStarterSeenCredits(level),
    ) {
        val waveEntries = waveType.spawnEntries(this, creditsUnlocked)
        var leaderSet = false
        for ((type, count, configure) in waveEntries) {
            for (i in 0..<count) {
                val zombie = type.create(level) ?: break
                val spawnPos = findClearSpawnPos(level, zombie, pos, 20) ?: pos
                if (!leaderSet) {
                    setLeader(zombie)
                    leaderSet = true
                }
                joinRaid(level, zombie, true, exists = false, pos = spawnPos, configure = configure)
            }
        }
        if (waveType != WaveType.DEFAULT) announceSpecialWave(waveType)
    }

    /**
     * Spawns a boss for this current raid.
     */
    private fun spawnBoss(
        level: ServerLevel,
        bossType: BossType,
        pos: BlockPos = currentWave()?.pos ?: BlockPos.ZERO,
        waveType: WaveType = currentWave()?.type ?: WaveType.DEFAULT,
    ) {
        var bossName: Component? = null
        val bossEntities = bossType.bossEntityEntries(this, waveType)
        for ((type, configure) in bossEntities) {
            val zombie = type.create(level) ?: break
            if (joinRaid(level, zombie, true, joinAsBoss = true, exists = false, pos = pos, configure = configure))
            if (bossName == null) bossName = zombie.name
        }
        announceBoss((bossName ?: Component.empty()))
    }

    private fun calculateBossChance(): Float {
        if (isFinalWave()) return 0f
        //if (currentWaveNumber() >= numWaves-1) return 1f// final wave always has a boss
        val wavesSinceLastBoss = (waves.filterIndexed { index, _ -> index!=0 }.asReversed().takeWhile { it.boss == null }.size).coerceAtLeast(0)+1
        val x = wavesSinceLastBoss / (WAVES_UNTIL_GUARANTEED_BOSS - 1)
        return (x.pow(BOSS_CHANCE_GROWTH_FACTOR).coerceIn(0f, 1f)).coerceAtMost(1f)
    }

    fun joinRaid(
        level: ServerLevel,
        zombie: PazZombie,
        addMaxHealth: Boolean = true,
        joinAsBoss: Boolean = false,
        waveNumber: Int = currentWaveNumber(),
        exists: Boolean = true,
        pos: BlockPos? = null,
        configure: (PazZombie) -> Unit = {},
    ): Boolean {
        if (status != ZombieRaidStatus.ONGOING) return false
        val added = addWaveMob(zombie, waveNumber, level)
        if (added) {
            if (!exists && pos != null) {
                zombie.setPos(pos.x.toDouble() + 0.5, pos.y.toDouble(), pos.z.toDouble() + 0.5)
                zombie.finalizeSpawn(
                    level,
                    level.getCurrentDifficultyAt(pos),
                    MobSpawnType.EVENT,
                    PazZombieGroupData(true, joinAsBoss, addMaxHealth), null
                )
                zombie.setOnGround(true)
                zombie.setPersistenceRequired()
                configure(zombie)
                level.addFreshEntityWithPassengers(zombie)
            }
            zombie.isRaidBoss = joinAsBoss
            if (addMaxHealth) {
                val countHealth = zombie.addsHealthToRaid
                if (countHealth) {
                    totalZombieHealth += zombie.maxHealth
                    if (joinAsBoss) totalBossHealth += zombie.maxHealth
                }
            }
        }
        return added
    }

    fun removeFromRaid(level: ServerLevel, zombie: PazZombie, removeFromTotalHealth: Boolean = true) {
        for (zombies in waveZombieMap.values) {
            if (zombies.remove(zombie)) {
                if (removeFromTotalHealth) {
                    totalZombieHealth -= zombie.getEffectiveRaidHealth()
                    if (zombie.isBoss()) totalBossHealth -= zombie.getEffectiveRaidHealth()
                }
                zombie.isFromRaid = false
                sendClientUpdate(level)
                setDirty(level)
                break
            }
        }
    }

    private fun vanishAllZombies(level: ServerLevel) {
        waveZombieMap.values.forEach { zombies ->
            zombies.forEach { zombie ->
                if (zombie is PazZombie) {
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, zombie.x, zombie.y, zombie.z, 10, 0.5, 0.5, 0.5, 0.02)
                    zombie.discard()
                }
            }
        }
        pendingRaiders.clear()
        totalZombieHealth = 0f
        totalBossHealth = 0f
        setDirty(level)
    }

    private fun vanishAllWildPlants(level: ServerLevel) {
        val maxDistSqr = (RAID_DISTANCE * RAID_DISTANCE).toDouble()
        level.getEntitiesOfClass(Plant::class.java, AABB(center).inflate(RAID_DISTANCE.toDouble())) {
            !it.isTame && it.blockPosition().distSqr(center) < maxDistSqr
        }.forEach { it.vanish(level) }
    }

    private fun setDirty(level: ServerLevel) { level.getZombieRaids().setDirty() }

    private fun addWaveMob(zombie: PazZombie, wave: Int = currentWaveNumber(), level: ServerLevel): Boolean {
        waveZombieMap.computeIfAbsent(wave) { Sets.newHashSet<PazZombie>() }
        val zombies = waveZombieMap[wave] as MutableSet<PazZombie>
        if (zombies.contains(zombie)) return false
        var existingCopy: PazZombie? = null

        zombies.firstOrNull { it.getUUID() == zombie.getUUID() }?.let { existingCopy = it }

        if (existingCopy != null) zombies.remove(existingCopy)

        zombies.add(zombie)
        zombie.isFromRaid = true
        sendClientUpdate(level)
        return true
    }

    private fun sendClientUpdate(level: ServerLevel, terminate: Boolean = false) {
        val data = ZombieRaidClientData(
            id = id,
            status = if (terminate) ZombieRaidStatus.TERMINATE else status,
            waves = waves,
            activeTime = ticksActive.toInt(),
            numWaves = numWaves,
            waveTimer = waveTimer,
            bossProgressBar = bossProgressBar(),
            zombieProgressBar = zombieProgressBar(),
            plantProgressBar = plantProgressBar(level),
            seenCredits = starterHasSeenCredits,
            bossChance = bossChance,
            details = raidDetails(level),
        )

        players.forEach { player ->
            PazNetwork.sendTo(player, data)
        }
    }

    fun setLeader(zombie: PazZombie) {
        zombie.isRaidLeader = true
        zombie.setItemSlot(EquipmentSlot.OFFHAND, PazItems.BRAINZ_FLAG_ITEM.get().defaultInstance)
        zombie.setDropChance(EquipmentSlot.OFFHAND, 0.0f)
    }

    fun isStopped(): Boolean = status == ZombieRaidStatus.STOPPED
    fun isActive(): Boolean = status == ZombieRaidStatus.NEXT_WAVE || status == ZombieRaidStatus.ONGOING
    fun isFinalWave(): Boolean = currentWaveNumber() >= numWaves
    private fun willLoseWhenTimeRunsOut(): Boolean = isFinalWave() || getBosses().isNotEmpty()
    fun currentWaveNumber(): Int = waves.size
    fun currentWave(): CompletedWave? = waves.lastOrNull()
    fun getLeaders(): List<PazZombie> = waveZombieMap.values.flatMap { it.filter { z -> z.isLeader() } }
    fun getBosses(): List<PazZombie> = waveZombieMap.values.flatMap { it.filter { z -> z.isBoss() } }
    fun getAliveRaiders(): Int = waveZombieMap.values.stream().mapToInt { it.map { z -> if (z.getEffectiveRaidHealth()>0f) 1 else 0 }.sum() }.sum() + pendingRaiders.size
    private fun raidDetails(level: ServerLevel): RaidDetails {
        val flag = level.getBlockEntity(center) as? FlagBlockEntity
        val bosses = getBosses()
        return RaidDetails(
            flagHealth = flag?.health ?: 0f,
            flagMaxHealth = flag?.maxHealth ?: 0f,
            remainingBossHealth = bosses.sumOf { it.getEffectiveRaidHealth().toDouble() }.toFloat(),
            totalBossHealth = totalBossHealth,
            remainingRaiders = getAliveRaiders(),
        )
    }
    fun plantProgressBar(level: ServerLevel): Float {
        if (status == ZombieRaidStatus.LOSS) return 0f
        else {
            val flag = level.getBlockEntity(center) as? FlagBlockEntity
            return flag?.healthProgress() ?: 0f
        }
    }
    fun zombieProgressBar(): Float =
        (if (status != ZombieRaidStatus.NEXT_WAVE)// zombie health bar
            waveZombieMap.values.map { it.map { z -> z.getEffectiveRaidHealth() }.sum() }.sum() / totalZombieHealth
        else// next wave loading bar
            1f - (raidCooldownTicks.toFloat() / PRE_RAID_TICKS.toFloat())).coerceIn(0f, 1f)
    fun bossProgressBar(): Float {
        val l = (getBosses().map { it.getEffectiveRaidHealth() }.sum() / totalBossHealth).coerceIn(0f, 1f)
        return l
    }

    private fun raiderRecords(): List<RaiderRecord> =
        waveZombieMap.flatMap { (wave, zombies) ->
            zombies.filter { it.isAlive && (!it.isRemoved || it.removalReason?.shouldSave() == true) }.map { RaiderRecord.save(it, wave) }
        } + pendingRaiders.values

    private fun shouldSpawnNextWave(): Boolean {
        return (getAliveRaiders() == 0 || waveTimer == 0)
            && status == ZombieRaidStatus.ONGOING
            && !willLoseWhenTimeRunsOut()

    }

    private fun refreshRaidProfile(level: ServerLevel) {
        if (!starterHasSeenCredits) starterHasSeenCredits = hasRaidStarterSeenCredits(level)
        if (numWaves<=0) numWaves = getWaveSpawnCount(level.difficulty, this)
    }

    private fun hasRaidStarterSeenCredits(level: ServerLevel): Boolean {
        val starter = startedBy ?: return starterHasSeenCredits
        val player = level.server.playerList.getPlayer(starter) ?: return starterHasSeenCredits
        return starterHasSeenCredits || player.seenCredits()
    }

    private fun announceSpecialWave(wave: WaveType) {
        val subColor = if (wave == WaveType.ZOMBOWEEN) ChatFormatting.GOLD else ChatFormatting.RED
        val subtitle: Component = wave.popupMessage().copy().apply { withStyle(subColor, ChatFormatting.BOLD) }
        showTitleMessage(Component.empty(), subtitle)
        players.forEach {
            it.sendSystemMessage(Component.translatable("event.plantz.zombie_raid.announce_wave", subtitle).withStyle { it.withColor(0x872727) })
        }
    }

    private fun announceBoss(bossName: Component) {
        players.forEach {
            it.connection.send(ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(PazSounds.get("event.raid.boss_spawn")), SoundSource.MASTER, it.x, it.y, it.z, 1.0f, 1.0f, random.nextLong()))
            it.sendSystemMessage(Component.translatable("event.plantz.zombie_raid.boss.spawn", bossName.copy().apply { withStyle(ChatFormatting.RED, ChatFormatting.BOLD) }).withStyle { it.withColor(0x872727) })
        }
    }

    private fun showTitleMessage(title: Component, subtitle: Component = Component.empty(), sound: SoundEvent = PazSounds.get("event.raid.special_wave"), soundSource: SoundSource = SoundSource.MASTER) {
        players.forEach {
            it.connection.send(ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), soundSource, it.x, it.y, it.z, 100.0f, 1.0f, random.nextLong()))
            it.connection.send(ClientboundSetTitleTextPacket(title))
            it.connection.send(ClientboundSetSubtitleTextPacket(subtitle))
        }
    }

    /** Find the center location for the zombies to spawn */
    private fun findRandomSpawnPos(level: ServerLevel, maxTries: Int): BlockPos? {
        val spawnPos = MutableBlockPos()
        val startAngle = random.nextFloat() * (Math.PI * 2).toFloat()

        for (i in 0..<maxTries) {
            val angle = startAngle + Math.PI.toFloat() * i / 8.0f
            val spawnX = center.x + Mth.floor(Mth.cos(angle) * SPAWN_DISTANCE)
            val spawnZ = center.z + Mth.floor(Mth.sin(angle) * SPAWN_DISTANCE)
            val spawnY = findSpawnSurfaceY(level, spawnX, spawnZ)
            if (abs(spawnY - center.y) > MAX_SPAWN_HEIGHT_DIFFERENCE) continue
            val pos = BlockPos(spawnX, spawnY - 1, spawnZ)
            if (level.getBlockState(pos).`is`(INVALID_RAID_SPAWN)) continue
            spawnPos.set(spawnX, spawnY, spawnZ)
            if (level.isPositionEntityTicking(spawnPos)) return spawnPos
        }
        return null
    }

    /** Scatter the zombies across the center spawn area */
    private fun findClearSpawnPos(level: ServerLevel, zombie: PazZombie, origin: BlockPos, maxTries: Int): BlockPos? {
        for (attempt in 0 until maxTries) {
            val x = origin.x + random.nextInt(11) - 5
            val z = origin.z + random.nextInt(11) - 5
            findValidSpawnPos(level, zombie, x, z, origin.y)?.let { return it }
        }
        return null
    }

    private fun findPanicTeleportPos(level: ServerLevel, zombie: PazZombie, maxTries: Int): BlockPos? {
        val minDistanceSqr = MIN_PANIC_DISTANCE * MIN_PANIC_DISTANCE
        val maxDistanceSqr = MAX_PANIC_DISTANCE * MAX_PANIC_DISTANCE
        for (attempt in 0 until maxTries) {
            val offsetX = random.nextInt(-MAX_PANIC_DISTANCE, MAX_PANIC_DISTANCE + 1)
            val offsetZ = random.nextInt(-MAX_PANIC_DISTANCE, MAX_PANIC_DISTANCE + 1)
            val horizontalDistanceSqr = offsetX * offsetX + offsetZ * offsetZ
            if (horizontalDistanceSqr !in minDistanceSqr..maxDistanceSqr) continue

            val candidate = findValidSpawnPos(level, zombie, center.x + offsetX, center.z + offsetZ, center.y)
                ?: continue
            val distanceSqr = candidate.distSqr(center)
            if (distanceSqr >= minDistanceSqr.toLong() && distanceSqr <= maxDistanceSqr.toLong()) return candidate
        }
        return null
    }

    private fun findValidSpawnPos(level: ServerLevel, zombie: PazZombie, x: Int, z: Int, originY: Int): BlockPos? {
        val y = findSpawnSurfaceY(level, x, z)
        if (abs(y - center.y) > MAX_SPAWN_HEIGHT_DIFFERENCE || abs(y - originY) > MAX_SPAWN_HEIGHT_DIFFERENCE) return null
        if (level.getBlockState(BlockPos(x, y - 1, z)).`is`(INVALID_RAID_SPAWN)) return null

        val candidate = MutableBlockPos(x, y, z)
        return if (level.isPositionEntityTicking(candidate) && canZombieSpawnAt(level, zombie, candidate)) candidate else null
    }

    private fun findSpawnSurfaceY(level: ServerLevel, x: Int, z: Int): Int {
        var spawnY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)
        while (level.getFluidState(BlockPos(x, spawnY + 1, z)).`is`(FluidTags.WATER)) spawnY++
        return spawnY
    }

    private fun canZombieSpawnAt(level: ServerLevel, zombie: PazZombie, pos: BlockPos): Boolean {
        val originalX = zombie.x
        val originalY = zombie.y
        val originalZ = zombie.z
        return try {
            zombie.setPos(pos.x.toDouble() + 0.5, pos.y.toDouble(), pos.z.toDouble() + 0.5)
            level.noCollision(zombie)
        } finally {
            zombie.setPos(originalX, originalY, originalZ)
        }
    }

    fun absorbOmen(amount: Float) { zombieRaidOmenLevel += amount }

    /** The flag's chunk is unloaded: everyone is far away, so take the raid off their screens until it goes on. */
    fun pause() {
        players.forEach { PazNetwork.sendTo(it, ZombieRaidClientData(id = id, status = ZombieRaidStatus.TERMINATE)) }
        players.clear()
    }

    fun stop(level: ServerLevel) {
        val data = ZombieRaidClientData(id = id, status = ZombieRaidStatus.TERMINATE)
        status = ZombieRaidStatus.STOPPED
        players.forEach { player ->// terminate raid connection
            PazNetwork.sendTo(player, data)
        }
        players.clear()
        vanishAllZombies(level)
    }

}
