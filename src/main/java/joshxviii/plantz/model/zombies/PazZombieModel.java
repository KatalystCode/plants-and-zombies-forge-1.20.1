// Ported from upstream java/joshxviii/plantz/model/zombies/PazZombieModel.java (MPL-2.0).
// 1.20.1 changes: ZombieModel<T extends Zombie> takes the entity; upstream's setupAnim(state) is kept as an overload that
// subclasses override, and it calls vanilla's humanoid setupAnim with the stashed entity args. Layer layout: 1.20.1
// HumanoidModel needs "hat" beside "head" (26.x has it under head), so the bake root gets an empty hat there.
package joshxviii.plantz.model.zombies;

import joshxviii.plantz.animation.zombies.PazZombieAnimations;
import joshxviii.plantz.client.renderer.entity.zombie.PazZombieRenderState;
import joshxviii.plantz.compat.KeyframeAnimation;
import joshxviii.plantz.entity.zombie.PazZombie;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.model.ZombieModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

import static joshxviii.plantz.UtilsKt.pazResource;

public class PazZombieModel<T extends PazZombie> extends ZombieModel<T> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(pazResource("paz_zombie"), "main");

    final KeyframeAnimation emergeAnimation;
    final KeyframeAnimation retreatAnimation;
    final KeyframeAnimation floatAnimation;
    ModelPart propeller;
    protected final ModelPart mainRoot;
    private final ModelPart layerRoot;
    private final PazZombieRenderState scratch = new PazZombieRenderState();
    private T curEntity;
    private float curLimbSwing, curLimbSwingAmount, curAge, curHeadYaw, curHeadPitch;

    public PazZombieModel(@Nullable AnimationDefinition initAnimationOverride, final ModelPart root) {
        super(root.hasChild("root") ? root.getChild("root") : root);
        this.mainRoot = root.hasChild("root") ? root.getChild("root") : root;
        this.layerRoot = root;
        this.propeller = this.head.hasChild("propeller") ? this.head.getChild("propeller") : null;
        this.emergeAnimation = KeyframeAnimation.bake(Objects.requireNonNullElse(initAnimationOverride, PazZombieAnimations.emerge), mainRoot);
        this.retreatAnimation = KeyframeAnimation.bake(PazZombieAnimations.retreat, mainRoot);
        this.floatAnimation = KeyframeAnimation.bake(PazZombieAnimations.balloon_float, mainRoot);
    }

    public PazZombieModel(final ModelPart root) { this(null, root); }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition root = partdefinition.addOrReplaceChild("root", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));

        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.0F))
                .texOffs(32, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, new CubeDeformation(0.5F)), PartPose.offset(0.0F, 0.0F, 0.0F));

        head.addOrReplaceChild("propeller", CubeListBuilder.create().texOffs(17, 1).addBox(-3.5F, -1.925F, -3.5375F, 7.0F, 0.0F, 7.0F, new CubeDeformation(0.0F))
                .texOffs(0, -1).addBox(0.0F, -1.925F, -0.4625F, 0.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -8.075F, 3.9625F));

        // 1.20.1: HumanoidModel looks for "hat" next to "head" (empty here; the hat overlay cubes live in head, as upstream)
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));

        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.0F))
                .texOffs(16, 32).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)), PartPose.offset(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F))
                .texOffs(40, 32).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)), PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(32, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F))
                .texOffs(48, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F))
                .texOffs(0, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(16, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.0F))
                .texOffs(0, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, new CubeDeformation(0.25F)), PartPose.offset(1.9F, 12.0F, 0.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    /** Upstream renders the whole "root" part (models may offset it); vanilla would render the parts one by one. */
    @Override
    public void renderToBuffer(com.mojang.blaze3d.vertex.PoseStack poseStack, com.mojang.blaze3d.vertex.VertexConsumer buffer,
                               int light, int overlay, float r, float g, float b, float a) {
        if (mainRoot != root()) { mainRoot.render(poseStack, buffer, light, overlay, r, g, b, a); return; }
        super.renderToBuffer(poseStack, buffer, light, overlay, r, g, b, a);
    }

    private ModelPart root() { return layerRoot; }

    /** For RootPoseLayer: same transform renderToBuffer applies around all parts. */
    public void applyRootPose(com.mojang.blaze3d.vertex.PoseStack poseStack) {
        if (mainRoot != layerRoot) mainRoot.translateAndRotate(poseStack);
    }

    /** 1.20.1 entry point. */
    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        curEntity = entity; curLimbSwing = limbSwing; curLimbSwingAmount = limbSwingAmount; curAge = ageInTicks; curHeadYaw = netHeadYaw; curHeadPitch = headPitch;
        scratch.extract(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
        setupAnim(scratch);
    }

    /** Upstream-shaped setupAnim; subclasses override this one and call super. */
    public void setupAnim(final PazZombieRenderState state) {
        mainRoot.getAllParts().forEach(ModelPart::resetPose);
        this.head.visible = true; this.body.visible = !state.getHeadOnly(); this.hat.visible = !state.getHeadOnly();
        this.leftArm.visible = !state.getHeadOnly(); this.rightArm.visible = !state.getHeadOnly();
        this.leftLeg.visible = !state.getHeadOnly(); this.rightLeg.visible = !state.getHeadOnly();
        if (curEntity != null) super.setupAnim(curEntity, curLimbSwing, curLimbSwingAmount, curAge, curHeadYaw, curHeadPitch);
        // 1.20.1 HumanoidModel.setupAnim moves head/body/limbs to vanilla spots; upstream models keep their own layout
        for (ModelPart p : new ModelPart[]{head, body, leftArm, rightArm, leftLeg, rightLeg}) {
            PartPose init = p.getInitialPose();
            p.x = init.x; p.y = init.y; p.z = init.z;
        }
        if (this.propeller != null) this.propeller.visible = state.getHeadEmpty();
        if (state.isFlying()) {
            float animationPos = state.walkAnimationPos;
            float animationSpeed = state.walkAnimationSpeed + 0.2f;
            floatAnimation.applyWalk(animationPos, animationSpeed, 1f, 2f);
            if (this.propeller != null) propeller.yRot = animationPos;
        }
        emergeAnimation.apply(state.getEmergeAnimationState(), state.ageInTicks);
        retreatAnimation.apply(state.getRetreatAnimationState(), state.ageInTicks);
    }
}
