package joshxviii.plantz.client.gui

import com.mojang.blaze3d.platform.Lighting
import com.mojang.blaze3d.systems.RenderSystem
import joshxviii.plantz.PazConfig
import joshxviii.plantz.client.renderer.entity.plant.PlantRenderer
import joshxviii.plantz.entity.plant.Plant
import joshxviii.plantz.item.SeedPacketItem
import joshxviii.plantz.overlayData
import joshxviii.plantz.pazResource
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.locale.Language
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.entity.EntityType
import net.minecraft.world.item.ItemStack
import net.minecraftforge.registries.ForgeRegistries
import org.joml.Matrix4f
import org.joml.Quaternionf
import kotlin.math.max

/** Port of upstream gui/almanac/PlantProfile.kt: the right-hand page, with the selected plant, its Sun cost and health, or its description. */
object PlantProfile {
    private const val TEXT_COLOR = 0xFF3F2A14.toInt()
    private const val DETAIL_LEFT = 104
    private const val DETAIL_TOP = 68
    private const val DETAIL_MARGIN = 14
    private const val THUMB_W = 6
    private const val THUMB_H = 12
    private fun t(n: String) = pazResource("textures/gui/almanac/$n.png")
    private val ICON_SUN = t("info_icon_sun"); private val ICON_HEALTH = t("info_icon_health")
    private val PLATFORM = t("model_platform"); private val NAMEPLATE = t("info_box_name"); private val SCROLL_THUMB = t("scroll_thumb")
    private val font get() = Minecraft.getInstance().font

    var scroll = 0f
    private var contentHeight = 0
    private var viewHeight = 1
    private var trackX = 0
    private var trackY = 0
    private val maxScroll: Float get() = max(0, contentHeight - viewHeight).toFloat()

    private val plants = HashMap<EntityType<*>, Pair<CompoundTag?, Plant?>>()
    /** The plants belong to a world, so forget them with the screen. */
    fun clear() = plants.clear()

    fun extractProfile(g: GuiGraphics, type: EntityType<*>, stack: ItemStack, x: Int, y: Int, width: Int, height: Int, detailed: Boolean) {
        val level = Minecraft.getInstance().level ?: return
        val known = !stack.isEmpty
        val data = if (known) stack.tag else null
        val cached = plants[type]
        val plant = if (cached != null && cached.first == data) cached.second else (type.create(level) as? Plant).also { p ->
            if (known) {
                p?.overlayData(SeedPacketItem.dataOf(stack))
                if (stack.hasCustomHoverName()) p?.customName = stack.hoverName
            }
            plants[type] = data?.copy() to p
        }
        if (detailed) {
            val left = x + DETAIL_LEFT
            renderPlant(g, plant, left, y + 12, left + 44, y + 64, known)
            renderDetails(g, type, known, x + 4, y, width, height)
        } else {
            val mx = x + width / 2 + 5; val my = y + 20
            val mx2 = mx + (width - 30) / 2; val my2 = my + height
            g.picture(PLATFORM, (mx + mx2 - 83) / 2, (my + my2 - 21) / 2, 83, 21)
            renderPlant(g, plant, mx, my, mx2, my2, known)
            g.pose().pushPose(); g.pose().translate(0f, 0f, 150f) // over the model
            renderInformation(g, type, plant, known, x, y, width)
            g.pose().popPose()
        }
    }

    private fun renderInformation(g: GuiGraphics, type: EntityType<*>, plant: Plant?, known: Boolean, x: Int, y: Int, width: Int) {
        val centerX = x + width / 2 + 48
        val name = if (known) type.description else Component.literal("???")
        g.picture(NAMEPLATE, centerX - 44, y + 13, 88, 10)
        g.drawString(font, name, centerX - font.width(name) / 2, y + 14, TEXT_COLOR, false)
        stat(g, if (known) "${PazConfig.getSunCost(type)}" else "???", ICON_SUN, x + 10 + width / 2, y + 105)
        stat(g, if (known) "${plant?.maxHealth ?: 0f}" else "???", ICON_HEALTH, x + 10 + width / 2, y + 117)
    }
    private fun stat(g: GuiGraphics, text: String, icon: ResourceLocation, x: Int, y: Int) {
        g.picture(icon, x, y - 1, 10, 10)
        g.drawString(font, text, x + 10, y, TEXT_COLOR, false)
    }

    private fun renderDetails(g: GuiGraphics, type: EntityType<*>, known: Boolean, x: Int, y: Int, width: Int, height: Int) {
        val left = x + DETAIL_LEFT; val right = x + width - DETAIL_MARGIN
        val top = y + DETAIL_TOP; val bottom = y + height - DETAIL_MARGIN
        val key = "almanac.plantz.details.${ForgeRegistries.ENTITY_TYPES.getKey(type)?.path}"
        val lines = if (!known) font.split(Component.literal("???"), right - left)
            else if (Language.getInstance().has(key)) font.split(Component.translatable(key), right - left - THUMB_W - 2) else emptyList()
        viewHeight = bottom - top
        contentHeight = lines.size * 9
        scroll = scroll.coerceIn(0f, maxScroll)
        trackX = right - THUMB_W; trackY = top
        g.enableScissor(left, top, right, bottom)
        lines.forEachIndexed { i, line -> g.drawString(font, line, left, top + i * 9 - scroll.toInt(), TEXT_COLOR, false) }
        g.disableScissor()
        if (maxScroll > 0) g.picture(SCROLL_THUMB, trackX, top + ((viewHeight - THUMB_H) * (scroll / maxScroll)).toInt(), THUMB_W, THUMB_H)
    }
    fun scrollBy(amount: Float) { scroll = (scroll + amount).coerceIn(0f, maxScroll) }
    fun scrollToMouse(mouseY: Double) {
        if (maxScroll <= 0) return
        scroll = (((mouseY - trackY - THUMB_H / 2) / (viewHeight - THUMB_H).coerceAtLeast(1)).toFloat() * maxScroll).coerceIn(0f, maxScroll)
    }
    fun overScrollTrack(mx: Double, my: Double): Boolean = maxScroll > 0 && mx >= trackX && mx < trackX + THUMB_W && my >= trackY && my < trackY + viewHeight

    /** Plants that aren't in the book yet are only a dark shape. */
    private fun renderPlant(g: GuiGraphics, plant: Plant?, x: Int, y: Int, x2: Int, y2: Int, known: Boolean) {
        if (plant == null) return
        val mc = Minecraft.getInstance()
        plant.tickCount = if (known) mc.gui.guiTicks else 1
        plant.idleAnimationState.startIfStopped(0)
        plant.yRot = 0f; plant.yBodyRot = 0f; plant.yBodyRotO = 0f; plant.yHeadRot = 0f; plant.yHeadRotO = 0f; plant.xRot = 0f; plant.xRotO = 0f
        val scale = (y2 - y) * 0.7f / max(max(plant.bbHeight, plant.bbWidth), 0.1f) * 0.45f
        val pose = g.pose()
        g.flush()
        g.enableScissor(x, y, x2, y2)
        if (!known) RenderSystem.setShaderColor(0f, 0f, 0f, 1f)
        pose.pushPose()
        pose.translate((x + x2) / 2f, (y + y2) / 2f, 60f)
        pose.mulPoseMatrix(Matrix4f().scaling(scale, scale, -scale))
        pose.mulPose(Quaternionf().rotateX(Math.PI.toFloat() * 0.15f).rotateY(Math.PI.toFloat() * -0.75f).rotateZ(Math.PI.toFloat()))
        Lighting.setupForEntityInInventory()
        val dispatcher = mc.entityRenderDispatcher
        dispatcher.setRenderShadow(false)
        PlantRenderer.silhouette = !known
        RenderSystem.runAsFancy { dispatcher.render(plant, 0.0, 0.0, 0.0, 0f, if (known) mc.frameTime else 0f, pose, g.bufferSource(), 0xF000F0) }
        g.flush()
        PlantRenderer.silhouette = false
        dispatcher.setRenderShadow(true)
        pose.popPose()
        Lighting.setupFor3DItems()
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f)
        g.disableScissor()
    }
}
