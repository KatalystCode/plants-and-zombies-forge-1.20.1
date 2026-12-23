package joshxviii.plantz.client.renderer.entity.zombie

import joshxviii.plantz.entity.zombie.Zombat
import joshxviii.plantz.model.zombies.ZombatModel
import joshxviii.plantz.pazResource
import net.minecraft.client.renderer.entity.EntityRendererProvider
import net.minecraft.client.renderer.entity.MobRenderer
import net.minecraft.resources.ResourceLocation

/** Port of upstream ZombatRenderer. */
class ZombatRenderer(context: EntityRendererProvider.Context) :
    MobRenderer<Zombat, ZombatModel>(context, ZombatModel(context.bakeLayer(ZombatModel.LAYER_LOCATION)), 0.25f) {
    override fun getTextureLocation(entity: Zombat): ResourceLocation = if (entity.isBaronBat) BARON else TEXTURE
    companion object { private val TEXTURE = pazResource("textures/entity/zombie/zombat/zombat.png"); private val BARON = pazResource("textures/entity/zombie/zombat/zombat_baron.png") }
}
