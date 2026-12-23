package joshxviii.plantz.client.renderer

import net.minecraft.client.model.geom.ModelPart

// From upstream client/renderer/RenderingUtils.kt (the model helpers; 1.20.1 ModelPart has the same scale fields).

fun ModelPart?.scale(scale: Float) {
    this?.xScale = scale
    this?.yScale = scale
    this?.zScale = scale
}

fun ModelPart.scaleDownRotation(scale: Float) {
    xRot *= scale
    yRot *= scale
    zRot *= scale
}

/** upstream RenderingUtils.getChildOrNull */
fun getChildOrNull(part: net.minecraft.client.model.geom.ModelPart, name: String): net.minecraft.client.model.geom.ModelPart? =
    if (part.hasChild(name)) part.getChild(name) else null
