// Ported from upstream java/joshxviii/plantz/model/GnomeModel.java (MPL-2.0): used by the garden gnome blocks (setPose) and the Gnome mob (setupAnim).
package joshxviii.plantz.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import joshxviii.plantz.animation.GnomeAnimation;
import joshxviii.plantz.block.GardenGnomePose;
import joshxviii.plantz.compat.KeyframeAnimation;
import joshxviii.plantz.entity.gnome.Gnome;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;

import static joshxviii.plantz.UtilsKt.pazResource;

public class GnomeModel extends EntityModel<Gnome> implements ArmedModel, HeadedModel {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(pazResource("gnome"), "main");
	private final ModelPart root;
	private final ModelPart body, torso, head, hat, arms, arm_L, arm_R, leg_L, leg_R;
	public ArmPose rightArmPose = ArmPose.EMPTY, leftArmPose = ArmPose.EMPTY;
	private final KeyframeAnimation wave, relax, sit, think;

	public GnomeModel(ModelPart root) {
		super(RenderType::entityCutoutNoCull);
		this.root = root;
		body = root.getChild("body"); torso = body.getChild("torso"); head = torso.getChild("head"); hat = head.getChild("hat");
		arms = torso.getChild("arms"); arm_L = arms.getChild("arm_L"); arm_R = arms.getChild("arm_R");
		ModelPart legs = torso.getChild("legs"); leg_L = legs.getChild("leg_L"); leg_R = legs.getChild("leg_R");
		wave = KeyframeAnimation.bake(GnomeAnimation.hello, root);
		relax = KeyframeAnimation.bake(GnomeAnimation.relax, root);
		sit = KeyframeAnimation.bake(GnomeAnimation.sit, root);
		think = KeyframeAnimation.bake(GnomeAnimation.thinker, root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition body = partdefinition.addOrReplaceChild("body", CubeListBuilder.create(), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition torso = body.addOrReplaceChild("torso", CubeListBuilder.create().texOffs(0, 13).addBox(-2.0F, -4.0F, -1.0F, 4.0F, 4.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -3.0F, 0.0F));

		PartDefinition head = torso.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-2.0F, -4.0F, -2.0F, 4.0F, 4.0F, 4.0F, new CubeDeformation(0.0F))
				.texOffs(12, 2).addBox(-0.5F, -2.0F, -3.0F, 1.0F, 1.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, -4.0F, 0.0F));

		PartDefinition cube_r1 = head.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(0, 8).addBox(-2.5F, -1.5F, -1.0F, 5.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 0.25F, -2.0F, -0.5236F, 0.0F, 0.0F));

		PartDefinition hat = head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(24, 14).addBox(0.0F, -1.0F, -2.0F, 1.0F, 1.0F, 3.0F, new CubeDeformation(0.0F))
				.texOffs(12, 13).addBox(-1.0F, 0.0F, -3.0F, 3.0F, 2.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offset(-0.5F, -6.0F, 1.5F));

		PartDefinition eyebrows = head.addOrReplaceChild("eyebrows", CubeListBuilder.create(), PartPose.offset(0.0F, -3.0F, -2.05F));

		PartDefinition eyebrow_L = eyebrows.addOrReplaceChild("eyebrow_L", CubeListBuilder.create().texOffs(14, 12).addBox(-1.0F, -0.5F, 0.0F, 2.0F, 1.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offset(1.5F, 0.0F, -0.05F));

		PartDefinition eyebrow_R = eyebrows.addOrReplaceChild("eyebrow_R", CubeListBuilder.create().texOffs(18, 12).addBox(-1.0F, -0.5F, 0.0F, 2.0F, 1.0F, 0.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.5F, 0.0F, -0.05F));

		PartDefinition arms = torso.addOrReplaceChild("arms", CubeListBuilder.create(), PartPose.offset(0.0F, -3.0F, 0.0F));

		PartDefinition arm_L = arms.addOrReplaceChild("arm_L", CubeListBuilder.create().texOffs(16, 0).addBox(0.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(2.0F, -1.0F, 0.0F));

		PartDefinition arm_R = arms.addOrReplaceChild("arm_R", CubeListBuilder.create().texOffs(24, 0).addBox(-2.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(-2.0F, -1.0F, 0.0F));

		PartDefinition legs = torso.addOrReplaceChild("legs", CubeListBuilder.create(), PartPose.offset(0.0F, 0.0F, 0.0F));

		PartDefinition leg_L = legs.addOrReplaceChild("leg_L", CubeListBuilder.create().texOffs(0, 19).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(1.0F, 0.0F, 0.0F));

		PartDefinition leg_R = legs.addOrReplaceChild("leg_R", CubeListBuilder.create().texOffs(0, 24).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.0F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 32, 32);
	}

	@Override
	public void setupAnim(Gnome gnome, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		root.getAllParts().forEach(ModelPart::resetPose);
		this.hat.visible = gnome.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
		head.xRot = headPitch * (float) (Math.PI / 180.0);
		head.yRot = netHeadYaw * (float) (Math.PI / 180.0);
		arm_L.xRot = Mth.cos(limbSwing * 0.6662F) * 1.4F * limbSwingAmount;
		arm_R.xRot = Mth.cos(limbSwing * 0.6662F + (float) Math.PI) * 1.4F * limbSwingAmount;
		if (gnome.isPassenger()) {
			this.leg_R.xRot = -1.4137167F;
			this.leg_R.yRot = (float) (Math.PI / 10);
			this.leg_R.zRot = 0.07853982F;
			this.leg_L.xRot = -1.4137167F;
			this.leg_L.yRot = (float) (-Math.PI / 10);
			this.leg_L.zRot = -0.07853982F;
		}
		switch (rightArmPose) {
			case EMPTY:
				this.arm_R.yRot = 0.0F;
				break;
			case BOW_AND_ARROW:
				this.arm_R.yRot = -0.1F + this.head.yRot;
				this.arm_L.yRot = 0.1F + this.head.yRot + 0.4F;
				this.arm_R.xRot = (float) (-Math.PI / 2) + this.head.xRot;
				this.arm_L.xRot = (float) (-Math.PI / 2) + this.head.xRot;
				break;
			case THROW_SPEAR:
				this.arm_R.yRot = (float) (Math.PI / 180.0) * Mth.clamp((180.0F / (float)Math.PI) * arm_R.yRot, -60.0F, 60.0F);
				this.arm_R.xRot = (float) (Math.PI / 180.0) * Mth.clamp((180.0F / (float)Math.PI) * arm_R.xRot, -120.0F, 30.0F);
				break;
		}

		switch (leftArmPose) {
			case EMPTY:
				this.arm_L.yRot = 0.0F;
				break;
			case BOW_AND_ARROW:
				this.arm_L.yRot = -0.1F + this.head.yRot;
				this.arm_R.yRot = 0.1F + this.head.yRot + 0.4F;
				this.arm_L.xRot = (float) (-Math.PI / 2) + this.head.xRot;
				this.arm_R.xRot = (float) (-Math.PI / 2) + this.head.xRot;
				break;
			case THROW_SPEAR:
				this.arm_L.yRot = (float) (Math.PI / 180.0) * Mth.clamp((180.0F / (float)Math.PI) * arm_L.yRot, -60.0F, 60.0F);
				this.arm_L.xRot = (float) (Math.PI / 180.0) * Mth.clamp((180.0F / (float)Math.PI) * arm_L.xRot, -120.0F, 30.0F);
				break;
		}
		}

	@Override
	public void translateToHand(HumanoidArm arm, PoseStack poseStack) {
		root.translateAndRotate(poseStack);
		body.translateAndRotate(poseStack);
		torso.translateAndRotate(poseStack);
		arms.translateAndRotate(poseStack);
		(arm == HumanoidArm.LEFT ? arm_L : arm_R).translateAndRotate(poseStack);
		poseStack.scale(0.55F, 0.55F, 0.55F);
		poseStack.translate(0.046875 * (arm == HumanoidArm.LEFT ? 1f : -1f), -0.12, 0.078125);
	}

	/** 26.x HeadedModel.translateToHead: the way to the head through its parents, at the gnome's size. */
	public void translateToHead(PoseStack poseStack) {
		root.translateAndRotate(poseStack);
		body.translateAndRotate(poseStack);
		torso.translateAndRotate(poseStack);
		head.translateAndRotate(poseStack);
		poseStack.scale(0.55F, 0.55F, 0.55F);
	}

	@Override
	public ModelPart getHead() { return head; }

	public void setPose(GardenGnomePose pose) {
		root.getAllParts().forEach(ModelPart::resetPose);
		hat.visible = true;
		switch (pose) {
			case WAVE -> wave.applyStatic();
			case RELAX -> relax.applyStatic();
			case SIT -> sit.applyStatic();
			case THINK -> think.applyStatic();
			default -> { }
		}
	}

	@Override
	public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
		root.render(pose, buffer, light, overlay, r, g, b, a);
	}
}
