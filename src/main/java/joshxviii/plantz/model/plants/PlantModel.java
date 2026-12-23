// Ported from upstream java/joshxviii/plantz/model/plants/PlantModel.java (MPL-2.0).
// 1.20.1: extends HierarchicalModel<Plant>; the 26.x render state is filled from the entity in setupAnim.
package joshxviii.plantz.model.plants;

import joshxviii.plantz.ai.PlantState;
import joshxviii.plantz.animation.plants.PlantAnimations;
import joshxviii.plantz.client.renderer.entity.plant.PlantRenderState;
import joshxviii.plantz.compat.KeyframeAnimation;
import joshxviii.plantz.compat.PartLookup;
import joshxviii.plantz.entity.plant.Plant;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;

import java.util.function.Function;

public class PlantModel extends HierarchicalModel<Plant> {

    protected final ModelPart root;
    KeyframeAnimation initAnimation;
    KeyframeAnimation idleAnimation;
    KeyframeAnimation actionAnimation;
    KeyframeAnimation sleepAnimation;
    KeyframeAnimation walkAnimation;
    public ModelPart body;
    public ModelPart locator_hat;
    private java.util.List<ModelPart> locatorHatChain;
    final KeyframeAnimation bounceAnimation;
    final Function<String, ModelPart> partLookup;
    private final PlantRenderState scratch = new PlantRenderState();

    protected PlantModel(ModelPart root) {
        this.root = root;
        this.partLookup = PartLookup.create(root);
        bounceAnimation = KeyframeAnimation.bake(PlantAnimations.bounce, root);
        this.body = partLookup.apply("body");
        this.locator_hat = partLookup.apply("locator_hat");
        if (this.locator_hat != null) {
            java.util.List<ModelPart> chain = new java.util.ArrayList<>();
            for (ModelPart part : root.getAllParts().toList()) {
                if (part != locator_hat && part.getAllParts().anyMatch(c -> c == locator_hat)) chain.add(part);
            }
            chain.sort((a, b) -> Long.compare(b.getAllParts().count(), a.getAllParts().count()));
            chain.add(locator_hat);
            this.locatorHatChain = chain;
        }
    }

    @Override
    public ModelPart root() { return root; }

    public boolean applyLocatorHat(com.mojang.blaze3d.vertex.PoseStack poseStack) {
        if (locatorHatChain == null) return false;
        for (ModelPart part : locatorHatChain) part.translateAndRotate(poseStack);
        return true;
    }

    public KeyframeAnimation getProcessedInit(PlantRenderState state) { return this.initAnimation; }
    public KeyframeAnimation getProcessedIdle(PlantRenderState state) { return this.idleAnimation; }
    public KeyframeAnimation getProcessedSleep(PlantRenderState state) { return this.sleepAnimation; }
    public KeyframeAnimation getProcessedAction(PlantRenderState state) { return this.actionAnimation; }

    /** 1.20.1 entry point: build the render state from the entity, then run the upstream-style setupAnim. */
    @Override
    public void setupAnim(Plant entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        scratch.extract(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        setupAnim(scratch);
    }

    public void setupAnim(PlantRenderState state) {
        root().getAllParts().forEach(ModelPart::resetPose); // what 26.x EntityModel.setupAnim does first
        if (initAnimation != null) getProcessedInit(state).apply(state.getInitAnimationState(), state.ageInTicks);
        if (idleAnimation != null) getProcessedIdle(state).apply(state.getIdleAnimationState(), state.ageInTicks);
        if (actionAnimation != null && state.getPlantState() != PlantState.IDLE) getProcessedAction(state).apply(state.getActionAnimationState(), state.ageInTicks);
        if (sleepAnimation != null) getProcessedSleep(state).apply(state.getSleepAnimationState(), state.ageInTicks);
        this.bounceAnimation.apply(state.getBounceAnimationState(), state.ageInTicks);
        if (walkAnimation != null) walkAnimation.applyWalk(state.walkAnimationPos, state.walkAnimationSpeed, 4f, 4f);
    }
}
