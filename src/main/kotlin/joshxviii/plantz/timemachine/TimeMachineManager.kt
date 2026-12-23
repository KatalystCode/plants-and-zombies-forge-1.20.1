package joshxviii.plantz.timemachine

import joshxviii.plantz.PazConfig
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.item.SunStorage
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtUtils
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.resources.ResourceKey
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.saveddata.SavedData

fun ServerLevel.timeMachines(): TimeMachineManager = server.timeMachines()
fun MinecraftServer.timeMachines(): TimeMachineManager = overworld().dataStorage.computeIfAbsent(TimeMachineManager::load, ::TimeMachineManager, "plantz_time_machines")

/** Port of upstream api/TimeMachineManager.kt: a machine and its twin in the other dimension share one state. */
class TimeMachineManager : SavedData() {
    companion object {
        /** one Sun lasts this many ticks */
        private const val BURN_FUEL_TICK = 38
        private const val PORTAL_ROOM_SIZE = 2.5
        fun load(tag: CompoundTag): TimeMachineManager = TimeMachineManager().also { m ->
            for (e in tag.getList("machines", Tag.TAG_COMPOUND.toInt()).map { it as CompoundTag }) {
                val pos = NbtUtils.readBlockPos(e.getCompound("pos"))
                val members = e.getCompound("members")
                m.links[pos] = Link(pos, ItemStack.of(e.getCompound("battery")), Direction.byName(e.getString("facing")) ?: Direction.NORTH,
                    members.allKeys.associateTo(mutableMapOf()) { ResourceKey.create(Registries.DIMENSION, ResourceLocation(it)) to members.getBoolean(it) }, e.getInt("use_fuel_ticks"))
            }
        }
    }
    /** [powered]: every dimension it stands in, and whether it gets redstone there */
    class Link(val pos: BlockPos, var battery: ItemStack, val facing: Direction, val powered: MutableMap<ResourceKey<Level>, Boolean>, var useFuelTicks: Int = 0)
    private val links = LinkedHashMap<BlockPos, Link>()
    private val removing = mutableSetOf<BlockPos>()

    override fun save(tag: CompoundTag): CompoundTag {
        tag.put("machines", links.values.mapTo(ListTag()) { l -> CompoundTag().apply {
            put("pos", NbtUtils.writeBlockPos(l.pos))
            putString("facing", l.facing.serializedName)
            put("battery", l.battery.save(CompoundTag()))
            put("members", CompoundTag().also { t -> l.powered.forEach { (d, on) -> t.putBoolean(d.location().toString(), on) } })
            putInt("use_fuel_ticks", l.useFuelTicks)
        } })
        return tag
    }

    fun register(machine: TimeMachineBlockEntity): Link {
        val level = machine.level as ServerLevel
        val link = links.getOrPut(machine.blockPos) { setDirty(); Link(machine.blockPos.immutable(), ItemStack.EMPTY, machine.blockState.getValue(TimeMachineBlock.FACING), mutableMapOf()) }
        if (level.dimension() !in link.powered) { link.powered[level.dimension()] = level.hasNeighborSignal(machine.blockPos); setDirty() }
        return link
    }
    fun tick(server: MinecraftServer) {
        if (links.isEmpty() || !PazConfig.EXPERIMENTAL_FEATURES_ENABLED) return
        for (link in links.values.toList()) {
            val loaded = loadedMachines(server, link)
            if (loaded.isEmpty()) continue
            for (machine in loaded) {
                val level = machine.level as ServerLevel
                val on = level.hasNeighborSignal(link.pos)
                if (link.powered.put(level.dimension(), on) != on) setDirty()
            }
            val sun = SunStorage.stored(link.battery)
            if (sun > 0 && link.powered.containsValue(true)) {
                if (++link.useFuelTicks >= BURN_FUEL_TICK) { link.useFuelTicks = 0; SunStorage.set(link.battery, sun - 1) }
                setDirty()
            } else if (link.useFuelTicks != 0) { link.useFuelTicks = 0; setDirty() }
            loaded.forEach { applyState(it, link) }
        }
    }
    private fun loadedMachines(server: MinecraftServer, link: Link): List<TimeMachineBlockEntity> = link.powered.keys.toList().mapNotNull { dimension ->
        val chunk = server.getLevel(dimension)?.chunkSource?.getChunkNow(link.pos.x shr 4, link.pos.z shr 4)
        (chunk?.getBlockEntity(link.pos) as? TimeMachineBlockEntity)?.takeUnless { it.isRemoved }
    }
    private fun applyState(machine: TimeMachineBlockEntity, link: Link) = machine.applySharedState(when {
        !link.battery.`is`(PazItems.SUN_BATTERY.get()) -> TimeMachineState.INACTIVE
        SunStorage.stored(link.battery) > 0 && link.powered.containsValue(true) -> TimeMachineState.ACTIVE
        else -> TimeMachineState.BATTERY
    }, SunStorage.level(link.battery), link.facing)

    /** puts the twin machine and its portal in the other dimension, digging out a little room if there is something in the way */
    fun createDestination(source: TimeMachineBlockEntity, destination: ServerLevel): Boolean {
        val link = register(source)
        val pos = link.pos
        val portalPos = pos.above(2)
        if (!destination.isInWorldBounds(pos) || !destination.isInWorldBounds(portalPos) || !destination.worldBorder.isWithinBounds(pos)) return false
        destination.getChunkAt(pos)
        val portal = destination.getBlockState(portalPos)
        if (portal.block !is TimePortalBlock && !portal.canBeReplaced()) carvePortalRoom(destination, portalPos, pos)
        if (destination.getBlockState(pos).block !is TimeMachineBlock && !destination.setBlockAndUpdate(pos, source.blockState)) return false
        val machine = destination.getBlockEntity(pos) as? TimeMachineBlockEntity ?: return false
        register(machine)
        applyState(machine, link)
        val sourcePortal = source.level!!.getBlockState(portalPos)
        if (sourcePortal.block !is TimePortalBlock) return false
        destination.setBlockAndUpdate(portalPos, sourcePortal.setValue(TimePortalBlock.FACING, link.facing))
        return destination.getBlockState(portalPos).block is TimePortalBlock
    }
    private fun carvePortalRoom(level: ServerLevel, center: BlockPos, machinePos: BlockPos) {
        for (x in -3..3) for (y in -3..3) for (z in -3..3) {
            if (x * x + y * y + z * z > PORTAL_ROOM_SIZE * PORTAL_ROOM_SIZE) continue
            val target = center.offset(x, y, z)
            val state = level.getBlockState(target)
            if (state.isAir || (target == machinePos && state.block is TimeMachineBlock)) continue
            level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState())
        }
    }
    /** returns the battery that was in it */
    fun remove(machine: TimeMachineBlockEntity): ItemStack {
        val level = machine.level as ServerLevel
        val pos = machine.blockPos
        if (pos in removing) return ItemStack.EMPTY
        val link = register(machine)
        removing.add(pos)
        try {
            removePortal(level, pos)
            link.powered.remove(level.dimension())
            var drop = ItemStack.EMPTY
            if (!TimeTravel.isTimeDimension(level.dimension())) { drop = link.battery; link.battery = ItemStack.EMPTY }
            if (level.dimension() == Level.OVERWORLD) for (dimension in link.powered.keys.filter { TimeTravel.isTimeDimension(it) }) {
                val target = level.server.getLevel(dimension) ?: continue
                target.getChunkAt(pos)
                if (target.getBlockState(pos).block is TimeMachineBlock) target.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState())
                removePortal(target, pos)
                link.powered.remove(dimension)
            }
            if (link.powered.isEmpty()) links.remove(pos)
            setDirty()
            return drop
        } finally { removing.remove(pos) }
    }
    private fun removePortal(level: ServerLevel, pos: BlockPos) {
        if (level.getBlockState(pos.above(2)).block is TimePortalBlock) level.setBlockAndUpdate(pos.above(2), Blocks.AIR.defaultBlockState())
    }
}
