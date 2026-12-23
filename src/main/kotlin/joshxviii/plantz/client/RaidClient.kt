package joshxviii.plantz.client

import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import com.mojang.blaze3d.vertex.PoseStack
import com.mojang.blaze3d.vertex.VertexConsumer
import com.mojang.math.Axis
import joshxviii.plantz.PazSounds
import joshxviii.plantz.entity.zombie.PazZombie
import joshxviii.plantz.item.PazItems
import joshxviii.plantz.pazResource
import joshxviii.plantz.raid.*
import joshxviii.plantz.tickTimeFormat
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.model.EntityModel
import net.minecraft.client.model.HierarchicalModel
import net.minecraft.client.model.HumanoidModel
import net.minecraft.client.model.geom.ModelPart
import net.minecraft.client.renderer.MultiBufferSource
import net.minecraft.client.renderer.RenderType
import net.minecraft.client.renderer.block.model.BakedQuad
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.client.renderer.entity.LivingEntityRenderer
import net.minecraft.client.renderer.texture.OverlayTexture
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance
import net.minecraft.client.resources.sounds.SoundInstance
import net.minecraft.resources.ResourceLocation
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.util.Mth
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3
import java.util.UUID

/** Client side of raids: upstream PazNetwork.ZombieRaidClientCache. */
object RaidClient {
    val config get() = joshxviii.plantz.PazConfig.client
    /** where the raid bar ends, for Jade; null without one */
    fun hudBottom(): Int? = if (!isActive() || !config.showRaidUi) null else if (current()?.bossIsAlive() == true) 47 else 42
    private val active = LinkedHashMap<UUID, ZombieRaidClientData>()
    fun isActive() = active.isNotEmpty()
    fun current(): ZombieRaidClientData? = active.values.lastOrNull()
    fun clear() = active.clear()
    fun receive(data: ZombieRaidClientData) {
        if (data.status == ZombieRaid.ZombieRaidStatus.TERMINATE) { active.remove(data.id); return }
        if (!isActive()) RaidMusic.restart()
        active[data.id] = data
    }
}

/** Port of upstream audio/RaidMusicManager.kt: every raid track plays at once, only the fitting one is audible. */
object RaidMusic {
    enum class Layer { LOW, MEDIUM, HIGH, BUCKET, HALFTIME, DISCO, WINTER, ZOMBOWEEN, PIRATE, ARMY, LEAGUE, ZOMBOSS; val sound: SoundEvent get() = PazSounds.get("music.raid." + name.lowercase()) }
    private const val FADE = 140
    private const val TRANSITION = 60
    private val mc get() = Minecraft.getInstance()
    private val layers = LinkedHashMap<Layer, Track>()
    private var target: Layer? = null
    private var pitch = 1f
    private var checkTimer = 0
    private var toastDue = false
    private val LOG = com.mojang.logging.LogUtils.getLogger()
    private fun source() = SoundSource.entries.firstOrNull { it.name.equals(RaidClient.config.raidMusicChannel, true) } ?: SoundSource.MUSIC

    class Track(sound: SoundEvent, source: SoundSource) : AbstractTickableSoundInstance(sound, source, SoundInstance.createUnseededRandom()) {
        init { volume = 0f; looping = true; delay = 0; attenuation = SoundInstance.Attenuation.NONE; relative = true }
        override fun canStartSilent(): Boolean = true
        override fun getPitch(): Float = RaidMusic.pitch
        var level: Float get() = volume; set(v) { volume = v.coerceIn(0f, 1f) }
        fun end() = stop()
        override fun tick() {}
    }

    fun tick() {
        val raid = RaidClient.current()
        if (raid == null) { // left the raid: fade out
            if (layers.isEmpty()) return
            layers.values.forEach { it.level -= 1f / FADE }
            if (layers.values.all { it.level <= 0f }) stop()
            return
        }
        if (raid.status != ZombieRaid.ZombieRaidStatus.ONGOING && raid.status != ZombieRaid.ZombieRaidStatus.NEXT_WAVE) { stop(); return }
        mc.musicManager.stopPlaying()
        if (layers.isEmpty()) start()
        val first = layers.values.none { it.level > 0f }
        val before = target
        target = layerFor(raid)
        if (toastDue) { toastDue = false; target?.let { NowPlayingToast.show(it.name.lowercase()) } }
        if (target != before) LOG.info("Raid music: {} (channel {}, volume {})", target, source(), mc.options.getSoundSourceVolume(source()))
        // port safety net: the sound engine can drop sounds (device change, resource reload); start again instead of staying silent
        if (++checkTimer >= 100) {
            checkTimer = 0
            val t = layers[target]
            if (t != null && !mc.soundManager.isActive(t) && mc.options.getSoundSourceVolume(source()) > 0f && mc.options.getSoundSourceVolume(SoundSource.MASTER) > 0f) {
                LOG.warn("Raid music {} was dropped by the sound engine, starting it again", target)
                restart(); return
            }
        }
        for ((l, t) in layers) t.level += if (l == target) 1f / (if (first || layers.values.count { it.level > 0f } <= 1) FADE else TRANSITION) else -1f / TRANSITION
        val wanted = if (!raid.isFinalWave() && !raid.bossIsAlive()) 1f else when (raid.waveTimer) { in -1..600 -> 1.26f; in 601..1200 -> 1.12f; else -> 1f }
        pitch += (wanted - pitch) / TRANSITION
    }
    fun restart() { stop(); start() }
    fun onChannelChanged() { if (layers.isNotEmpty()) restart() }
    private fun start() {
        pitch = 1f
        for (l in Layer.entries) { val t = Track(l.sound, source()); layers[l] = t; mc.soundManager.play(t) }
        toastDue = mc.options.getSoundSourceVolume(source()) > 0f
    }
    private fun stop() { layers.values.forEach { it.end() }; layers.clear(); target = null }

    private fun layerFor(raid: ZombieRaidClientData): Layer {
        val wave = raid.currentWaveType()
        if (raid.bossIsAlive()) return if (wave?.boss == BossType.BARON_VON_BATS) Layer.ZOMBOWEEN else Layer.HIGH
        val n = raid.currentWaveNumber()
        return when (wave?.type) {
            WaveType.DEFAULT -> if (n == raid.numWaves || n == 10 || n >= 12) Layer.HIGH else if (n >= 6) Layer.MEDIUM else Layer.LOW
            WaveType.BUCKET_BRIGADE -> Layer.BUCKET; WaveType.HALFTIME_SHOWDOWN -> Layer.HALFTIME; WaveType.WINTER_WONDERLAND -> Layer.WINTER
            WaveType.DISCO_PARTY -> Layer.DISCO; WaveType.ZOMBOWEEN -> Layer.ZOMBOWEEN; WaveType.PIRATE_INVASION -> Layer.PIRATE
            WaveType.ROBO_ARMY -> Layer.ARMY; WaveType.LEAGUE_OF_AWESOME -> Layer.LEAGUE; WaveType.ZOMBOSS -> Layer.ZOMBOSS
            null -> Layer.LOW
        }
    }
}

/** Port of upstream client/gui/ZombieRaidOverlay.kt: the tombstone with flag health, zombie health, boss bar, timer and wave count. */
object ZombieRaidOverlay {
    private fun tex(name: String) = pazResource("textures/gui/raid/$name.png")
    private val BACKGROUND = tex("background"); private val BACKGROUND_CREDITS = tex("background_after_credits"); private val BOSS_BACK = tex("boss_bar_background")
    private val PLANT_FLAG = tex("plant_flag"); private val HEAD = tex("zombie_head"); private val HEAD_CREDITS = tex("zombie_head_after_credits"); private val REMAINING = tex("zombies_remaining")
    private val BOSS_HEAD = tex("boss_head"); private val BOSS_CHANCE = tex("boss_chance"); private val FLAG_BAR = tex("flag_health"); private val FLAG_FLASH = tex("flag_health_flash")
    private val ZOMBIE_BAR = tex("zombie_health"); private val BOSS_BAR = tex("boss_bar"); private val BOSS_FLASH = tex("boss_bar_flash")
    private const val BG_W = 256; private const val BG_H = 32; private const val BAR_W = 98; private const val BAR_H = 5
    private val mc get() = Minecraft.getInstance()
    private var lastId: UUID? = null
    private var lastFlag = 0f; private var flagFlash = 0; private var lastBoss = 0f; private var bossFlash = 0

    fun render(g: GuiGraphics, partialTick: Float) {
        if (!RaidClient.config.showRaidUi || mc.options.hideGui) return
        val raid = RaidClient.current() ?: return
        ZombieHudMarkers.render(g, partialTick)
        RenderSystem.enableBlend()
        val now = mc.gui.guiTicks; val more = mc.options.keyPlayerList.isDown
        flashes(raid, now)
        val mid = g.guiWidth() / 2; val x = mid - BG_W / 2; val boss = raid.bossIsAlive(); val between = raid.status == ZombieRaid.ZombieRaidStatus.NEXT_WAVE
        g.blit(if (raid.seenCredits) BACKGROUND_CREDITS else BACKGROUND, x, 0, 0f, 0f, BG_W, BG_H, BG_W, BG_H)
        // flag health
        val fw = Mth.floor(BAR_W * raid.plantProgressBar); val fx = x + 17 + BAR_W - fw
        g.blit(if (now < flagFlash) FLAG_FLASH else FLAG_BAR, fx, 15, 0f, 0f, fw, BAR_H, BAR_W, BAR_H)
        g.blit(PLANT_FLAG, fx - 7, 10, 7f * (Mth.ceil(now / 10.0) % 2), 0f, 7, 10, 14, 10)
        if (more) g.drawString(mc.font, "${Mth.floor(raid.details.flagHealth / raid.details.flagMaxHealth.coerceAtLeast(1f) * 100)}%", x + 17, 22, -1)
        // zombie health (between waves: time to the next one)
        val zw = Mth.floor(BAR_W * raid.zombieProgressBar); val zx = x - 17 + BG_W - BAR_W
        if (raid.zombieProgressBar > 0f) {
            g.blit(ZOMBIE_BAR, zx, 15, 0f, 0f, zw, BAR_H, BAR_W, BAR_H)
            if (!between) for (i in 0..zw / 8) g.blit(if (raid.seenCredits) HEAD_CREDITS else HEAD, zx + i * 8, 15 - (if (i % 2 == 0) 3 else 0), 10f * (i % 4), 0f, 10, 11, 40, 11)
        }
        if (more) {
            val left = "${raid.details.remainingRaiders}"; val lx = x + BG_W - 16 - mc.font.width(left)
            g.blit(REMAINING, lx - 13, 20, 0f, 0f, 12, 12, 12, 12); g.drawString(mc.font, left, lx, 22, -1)
        }
        if (boss) {
            val bx = (g.guiWidth() - 132) / 2; val by = 31; val bw = Mth.floor(126 * raid.bossProgressBar)
            g.blit(BOSS_BACK, bx, by, 0f, 0f, 132, 14, 132, 14)
            g.blit(if (now < bossFlash) BOSS_FLASH else BOSS_BAR, bx + 3, by + 3, 0f, 0f, bw, 8, 126, 8)
            g.blit(BOSS_HEAD, bx + bw - 10, by - 1, 0f, 0f, 16, 16, 16, 16)
            if (more) "${Mth.floor(raid.details.remainingBossHealth)}/${Mth.floor(raid.details.totalBossHealth)}".let { g.drawString(mc.font, it, mid - mc.font.width(it) / 2, by + 4, 0xFFA050B3.toInt()) }
        }
        if (between || more) {
            val t = "${Mth.floor(raid.bossChance * 100f)}%"; val cx = x + BG_W + 8 - (mc.font.width(t) + 12) / 2
            g.drawString(mc.font, t, cx, 14, -1, false); g.blit(BOSS_CHANCE, cx + mc.font.width(t), 12, 0f, 0f, 12, 12, 12, 12)
        }
        val ty = if (boss) 17 else 18
        if (!between) outlined(g, raid.waveTimer.tickTimeFormat(), mid, ty, when (raid.waveTimer) { in -1..600 -> 0xFF5555; in 601..1200 -> 0xFFFF55; else -> 0xFFFFFF }, 0)
        outlined(g, "${raid.currentWaveNumber()} / ${raid.numWaves}", mid, ty + if (boss) 10 else 14, 0xDDDDDD, 0x444444)
        RenderSystem.disableBlend()
    }
    private fun outlined(g: GuiGraphics, text: String, mid: Int, y: Int, color: Int, outline: Int) {
        val x = (mid - mc.font.width(text) / 2).toFloat()
        g.pose().pushPose(); g.pose().translate(0f, 0f, 1f)
        mc.font.drawInBatch8xOutline(net.minecraft.network.chat.Component.literal(text).visualOrderText, x, y.toFloat(), color or (0xFF shl 24), outline or (0xFF shl 24), g.pose().last().pose(), g.bufferSource(), 0xF000F0)
        g.flush(); g.pose().popPose()
    }
    private fun flashes(raid: ZombieRaidClientData, now: Int) {
        if (lastId != raid.id) { lastId = raid.id; flagFlash = now; bossFlash = now }
        else { if (raid.plantProgressBar < lastFlag) flagFlash = now + 4; if (raid.bossProgressBar < lastBoss) bossFlash = now + 4 }
        lastFlag = raid.plantProgressBar; lastBoss = raid.bossProgressBar
    }
}

/** everything in one colour, whatever the item's own tints */
private class FlatColor(private val to: VertexConsumer, private val red: Int) : VertexConsumer by to {
    override fun vertex(x: Double, y: Double, z: Double): VertexConsumer { to.vertex(x, y, z); return this }
    override fun color(r: Int, g: Int, b: Int, a: Int): VertexConsumer { to.color(red, 0, 0, 255); return this }
    override fun uv(u: Float, v: Float): VertexConsumer { to.uv(u, v); return this }
    override fun overlayCoords(u: Int, v: Int): VertexConsumer { to.overlayCoords(u, v); return this }
    override fun uv2(u: Int, v: Int): VertexConsumer { to.uv2(u, v); return this }
    override fun normal(x: Float, y: Float, z: Float): VertexConsumer { to.normal(x, y, z); return this }
    // the delegate would send these straight on, past our colour
    override fun vertex(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float, u: Float, v: Float, overlay: Int, light: Int, nx: Float, ny: Float, nz: Float) =
        to.vertex(x, y, z, red / 255f, 0f, 0f, 1f, u, v, overlay, light, nx, ny, nz)
    override fun putBulkData(pose: PoseStack.Pose, quad: BakedQuad, r: Float, g: Float, b: Float, light: Int, overlay: Int) = to.putBulkData(pose, quad, red / 255f, 0f, 0f, light, overlay)
    override fun putBulkData(pose: PoseStack.Pose, quad: BakedQuad, r: Float, g: Float, b: Float, a: Float, light: Int, overlay: Int, readColor: Boolean) = to.putBulkData(pose, quad, red / 255f, 0f, 0f, 1f, light, overlay, false)
    override fun putBulkData(pose: PoseStack.Pose, quad: BakedQuad, light4: FloatArray, r: Float, g: Float, b: Float, light: IntArray, overlay: Int, readColor: Boolean) = to.putBulkData(pose, quad, light4, red / 255f, 0f, 0f, light, overlay, false)
}

/** Port of upstream client/gui/{ZombieHudMarkers, HeadHudMarker}.kt: little heads where raid zombies are, when they are far off or hidden. */
object ZombieHudMarkers {
    private const val MIN_DISTANCE = 6.0
    private const val FORCED_DISTANCE = 50.0
    private val mc get() = Minecraft.getInstance()
    /** scale of the world projection, taken while the world is drawn */
    @JvmField var projX = 1f
    @JvmField var projY = 1f

    fun render(g: GuiGraphics, partialTick: Float) {
        val level = mc.level ?: return
        val cam = mc.gameRenderer.mainCamera.position
        val zombies = level.entitiesForRendering().filterIsInstance<PazZombie>().filter { z ->
            if (!z.isActiveInRaid() || z.isInvisible) return@filter false
            val d = z.eyePosition.distanceTo(cam)
            d in MIN_DISTANCE..ZombieRaid.RAID_DISTANCE.toDouble() && (d >= FORCED_DISTANCE || hidden(z, cam))
        }.sortedByDescending { it.distanceToSqr(cam) * if (it.isBoss()) 0.01 else 1.0 } // bosses on top
        if (zombies.isEmpty()) return
        Lighting.setupForFlatItems()
        for (z in zombies) project(z.getEyePosition(partialTick), g.guiWidth(), g.guiHeight())?.let { head(g, z, it) }
        g.flush()
        Lighting.setupFor3DItems()
    }
    private fun hidden(z: PazZombie, cam: Vec3): Boolean =
        z.level().clip(ClipContext(z.eyePosition, cam, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, z)).type != HitResult.Type.MISS

    private fun project(at: Vec3, w: Int, h: Int): Vec2? {
        val cam = mc.gameRenderer.mainCamera
        val rel = at.subtract(cam.position).toVector3f()
        val z = rel.dot(cam.lookVector)
        if (z <= 0.05f) return null
        val x = (-rel.dot(cam.leftVector) * projX / z * 0.5f + 0.5f) * w
        val y = (0.5f - rel.dot(cam.upVector) * projY / z * 0.5f) * h
        return if (x in -32f..w + 32f && y in -32f..h + 32f) Vec2(x, y) else null
    }

    private fun headOf(model: EntityModel<*>): ModelPart? = when (model) {
        is HumanoidModel<*> -> model.head
        is HierarchicalModel<*> -> model.getAnyDescendantWithName("head").orElse(null)
        is joshxviii.plantz.model.blueprint_machines.RobotModel -> model.root().let { r -> if (r.hasChild("head")) r.getChild("head") else r.allParts.skip(1).findFirst().orElse(null) }
        else -> null
    }

    private fun head(g: GuiGraphics, zombie: PazZombie, at: Vec2) {
        val renderer = mc.entityRenderDispatcher.getRenderer(zombie) as? LivingEntityRenderer<PazZombie, *> ?: return
        val head = headOf(renderer.model) ?: return
        val texture = renderer.getTextureLocation(zombie)
        val boss = zombie.isBoss()
        val saved = head.storePose()
        head.resetPose(); head.setPos(0f, 0f, 0f); head.visible = true
        for (outline in listOf(true, false)) {
            val p = g.pose(); p.pushPose()
            p.translate(at.x, at.y + 4f, if (outline) -40f else 0f)
            val s = 16f * (if (boss) 1.25f else 1f) * (if (outline) 1.15f else 1f)
            p.scale(s, s, if (outline) -1f else -s) // the face looks along -z, the screen's front is +z
            val (r, gr, b) = if (outline) Triple(if (boss) 1f else 0f, 0f, 0f) else if (boss) Triple(1f, 0.73f, 0.73f) else Triple(1f, 1f, 1f)
            head.render(p, g.bufferSource().getBuffer(if (outline) joshxviii.plantz.client.renderer.PazRenderTypes.outline(texture) else RenderType.entityCutoutNoCull(texture)), 0xF000F0, OverlayTexture.NO_OVERLAY, r, gr, b, 1f)
            val hat = zombie.getItemBySlot(EquipmentSlot.HEAD)
            if (!hat.isEmpty) {
                p.scale(0.6f, 0.6f, 0.6f); p.mulPose(Axis.ZP.rotationDegrees(180f)); p.translate(0f, 0.4f, 0f)
                mc.itemRenderer.renderStatic(hat, ItemDisplayContext.HEAD, 0xF000F0, OverlayTexture.NO_OVERLAY, p, if (outline) MultiBufferSource { FlatColor(g.bufferSource().getBuffer(joshxviii.plantz.client.renderer.PazRenderTypes.outline(InventoryMenu.BLOCK_ATLAS)), if (boss) 255 else 0) } else g.bufferSource(), mc.level, 0)
            }
            p.popPose()
        }
        head.loadPose(saved)
        if (zombie.isHolding(PazItems.BRAINZ_FLAG_ITEM.get())) {
            g.pose().pushPose(); g.pose().translate(at.x, at.y, 40f); g.pose().scale(0.67f, 0.67f, 0.67f); g.renderItem(PazItems.BRAINZ_FLAG_ITEM.get().defaultInstance, -4, -4); g.pose().popPose()
        }
    }
}
