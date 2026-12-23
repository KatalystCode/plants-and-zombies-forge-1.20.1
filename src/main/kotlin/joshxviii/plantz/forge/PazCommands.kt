package joshxviii.plantz.forge

import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.raid.*
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.network.chat.Component

/** Port of upstream command/PazCommands.kt: /pz raid start|stop|wave_start (operators only) and /pz options. */
object PazCommands {
    private fun error(key: String) = SimpleCommandExceptionType(Component.translatable("commands.plantz.$key"))
    private val NO_FLAG = error("raid.start.no_flag")
    private val RAID_NOT_STARTED = error("raid.start.failed")
    private val RAID_ALREADY_ACTIVE = error("raid.start.already_active")
    private val NO_RAID = error("raid.no_raid_nearby")
    private val RAID_INACTIVE = error("raid.wave_start.not_ongoing")
    private val FINAL_WAVE = error("raid.wave_start.final_wave")
    private val WAVE_FAILED = error("raid.wave_start.failed")
    private val UNKNOWN_WAVE = DynamicCommandExceptionType { Component.translatable("commands.plantz.raid.wave_start.unknown_wave_type", it) }
    private val UNKNOWN_BOSS = DynamicCommandExceptionType { Component.translatable("commands.plantz.raid.wave_start.unknown_boss_type", it) }

    fun register(d: CommandDispatcher<CommandSourceStack>) {
        d.register(Commands.literal("pz")
            .then(Commands.literal("help").executes(::help))
            .then(Commands.literal("options").executes { PazNetwork.sendTo(it.source.playerOrException, PazNetwork.OpenOptions); 1 })
            .then(Commands.literal("raid").requires { it.hasPermission(2) }
                .then(Commands.literal("start").executes { start(it, 0) }
                    .then(Commands.argument("wave_count", IntegerArgumentType.integer(1, 99)).executes { start(it, IntegerArgumentType.getInteger(it, "wave_count")) }))
                .then(Commands.literal("stop").executes(::stop))
                .then(Commands.literal("wave_start").executes { wave(it, null, null) }
                    .then(Commands.argument("wave_type", StringArgumentType.word()).suggests { _, b -> SharedSuggestionProvider.suggest(WaveType.entries.map { it.serializedName }, b) }
                        .executes { wave(it, waveType(it), null) }
                        .then(Commands.argument("boss_type", StringArgumentType.word()).suggests { _, b -> SharedSuggestionProvider.suggest(BossType.entries.map { it.serializedName }, b) }
                            .executes { wave(it, waveType(it), bossType(it)) })))))
    }

    private fun help(ctx: CommandContext<CommandSourceStack>): Int {
        val url = Component.translatable("commands.plantz.help.url")
        val link = url.copy().withStyle { it.withColor(net.minecraft.ChatFormatting.AQUA).withUnderlined(true).withClickEvent(net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.OPEN_URL, url.string)) }
        ctx.source.sendSuccess({ Component.translatable("commands.plantz.help", link) }, false)
        return 1
    }
    private fun near(ctx: CommandContext<CommandSourceStack>): ZombieRaid? =
        ctx.source.playerOrException.let { it.serverLevel().getZombieRaids().getNearbyRaid(it.blockPosition(), ZombieRaid.RAID_DISTANCE) }

    private fun start(ctx: CommandContext<CommandSourceStack>, waves: Int): Int {
        val player = ctx.source.playerOrException
        if (near(ctx) != null) throw RAID_ALREADY_ACTIVE.create()
        val raid = player.serverLevel().getZombieRaids().createOrExtendZombieRaid(player, waves)
            ?: throw (if (ZombieRaids.findFlag(player.serverLevel(), player.blockPosition()) != null) RAID_NOT_STARTED else NO_FLAG).create()
        ctx.source.sendSuccess({ Component.translatable("commands.plantz.raid.start.success", raid.center.x, raid.center.y, raid.center.z) }, true)
        return 1
    }
    private fun stop(ctx: CommandContext<CommandSourceStack>): Int {
        val raid = near(ctx) ?: throw NO_RAID.create()
        raid.stop(ctx.source.level); ctx.source.level.getZombieRaids().setDirty()
        ctx.source.sendSuccess({ Component.translatable("commands.plantz.raid.stop.success", raid.center.x, raid.center.y, raid.center.z) }, true)
        return 1
    }
    private fun wave(ctx: CommandContext<CommandSourceStack>, wave: WaveType?, boss: BossType?): Int {
        val raid = near(ctx) ?: throw NO_RAID.create()
        if (!raid.isActive()) throw RAID_INACTIVE.create()
        if (raid.isFinalWave()) throw FINAL_WAVE.create()
        raid.status = ZombieRaid.ZombieRaidStatus.ONGOING // a wave only spawns while ongoing: skip the pause before it
        raid.raidCooldownTicks = ZombieRaid.PRE_RAID_TICKS
        val before = raid.currentWaveNumber()
        raid.spawnNextWave(ctx.source.level, wave, boss)
        if (raid.currentWaveNumber() == before) throw WAVE_FAILED.create()
        ctx.source.level.getZombieRaids().setDirty()
        return raid.currentWaveNumber()
    }
    private fun waveType(ctx: CommandContext<CommandSourceStack>) = StringArgumentType.getString(ctx, "wave_type").let { WaveType.byName(it) ?: throw UNKNOWN_WAVE.create(it) }
    private fun bossType(ctx: CommandContext<CommandSourceStack>) = StringArgumentType.getString(ctx, "boss_type").let { BossType.byName(it) ?: throw UNKNOWN_BOSS.create(it) }
}
