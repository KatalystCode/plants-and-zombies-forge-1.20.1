// From upstream java/joshxviii/plantz/mixin/client/LivingEntityRendererMixin.java: hypnotized, chilled/frozen and buttered mobs are tinted.
package joshxviii.plantz.forge.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import joshxviii.plantz.client.EffectTint;
import joshxviii.plantz.client.FrozenPose;
import joshxviii.plantz.forge.EffectLookHolder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Unique private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    @Unique private static final String DRAW = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIFFFF)V";
    @Unique private int plantz$look;

    @Inject(method = RENDER, at = @At("HEAD"))
    private void plantz$readLook(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        plantz$holder = (EffectLookHolder) entity;
        plantz$look = plantz$holder.getPlantz$effectLook();
    }
    // a frozen mob keeps its pose
    @Unique private EffectLookHolder plantz$holder;
    @Unique private static final String TURN = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFF)V";
    @Unique private static final String POSE = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V";
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = TURN), index = 3)
    private float plantz$holdBody(float v) { return FrozenPose.hold(plantz$holder, 0, v); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = POSE), index = 1)
    private float plantz$holdWalk(float v) { return FrozenPose.hold(plantz$holder, 1, v); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = POSE), index = 2)
    private float plantz$holdSpeed(float v) { return FrozenPose.hold(plantz$holder, 2, v); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = POSE), index = 3)
    private float plantz$holdAge(float v) { return FrozenPose.hold(plantz$holder, 3, v); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = POSE), index = 4)
    private float plantz$holdYaw(float v) { return FrozenPose.hold(plantz$holder, 4, v); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = POSE), index = 5)
    private float plantz$holdPitch(float v) { return FrozenPose.hold(plantz$holder, 5, v); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = DRAW), index = 4)
    private float plantz$tintRed(float value) { return value * EffectTint.part(plantz$look, 16); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = DRAW), index = 5)
    private float plantz$tintGreen(float value) { return value * EffectTint.part(plantz$look, 8); }
    @ModifyArg(method = RENDER, at = @At(value = "INVOKE", target = DRAW), index = 6)
    private float plantz$tintBlue(float value) { return value * EffectTint.part(plantz$look, 0); }
}
