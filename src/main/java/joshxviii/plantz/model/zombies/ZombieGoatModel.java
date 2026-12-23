// Ported from upstream java/joshxviii/plantz/model/zombies/ZombieGoatModel.java (MPL-2.0). 1.20.1: QuadrupedModel<ZombieGoat>, only the walk animation moves it.
package joshxviii.plantz.model.zombies;

import joshxviii.plantz.animation.zombies.ZombieGoatAnimation;
import joshxviii.plantz.compat.KeyframeAnimation;
import joshxviii.plantz.entity.zombie.ZombieGoat;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;

import static joshxviii.plantz.UtilsKt.pazResource;

public class ZombieGoatModel extends HierarchicalModel<ZombieGoat> {
	public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(pazResource("zombie_goat"), "main");
	private final ModelPart root;
	private final KeyframeAnimation walkAnimation;

	public ZombieGoatModel(ModelPart root) {
		this.root = root;
		this.walkAnimation = KeyframeAnimation.bake(ZombieGoatAnimation.walk, root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition root = meshdefinition.getRoot();

		PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(12, 16).addBox(0.0F, 2.0F, -5.0F, 0.0F, 5.0F, 4.0F, new CubeDeformation(0.0F))
				.texOffs(0, 30).addBox(-4.5F, -3.25F, -1.25F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(6, 30).addBox(2.5F, -3.25F, -1.25F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(28, 39).addBox(0.49F, -4.25F, -1.25F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(28, 7).addBox(0.49F, -7.25F, -1.25F, 2.0F, 3.0F, 4.0F, new CubeDeformation(0.0F))
				.texOffs(36, 39).addBox(-2.49F, -4.25F, -1.25F, 2.0F, 2.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(32, 25).addBox(-2.49F, -7.25F, -1.25F, 2.0F, 3.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 14.0F, -5.0F));

		PartDefinition cube_r1 = head.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(20, 15).addBox(-3.0F, -3.0F, -2.0F, 5.0F, 5.0F, 5.0F, new CubeDeformation(0.0F))
				.texOffs(28, 0).addBox(-2.0F, -2.0F, -5.0F, 3.0F, 4.0F, 3.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.5F, -0.25F, -1.25F, 0.7854F, 0.0F, 0.0F));

		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-2.0F, 0.0F, 0.0F, 4.0F, 5.0F, 10.0F, new CubeDeformation(0.0F))
				.texOffs(0, 5).addBox(0.0F, 5.0F, 0.0F, 0.0F, 2.0F, 10.0F, new CubeDeformation(0.0F))
				.texOffs(0, 33).addBox(-1.0F, 1.5F, -1.0F, 2.0F, 2.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 14.0F, -5.0F));

		PartDefinition right_hind_leg = root.addOrReplaceChild("right_hind_leg", CubeListBuilder.create().texOffs(0, 25).addBox(0.5F, 2.0F, 0.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(0, 17).addBox(0.5F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(-3.5F, 19.0F, 4.0F));

		PartDefinition left_hind_leg = root.addOrReplaceChild("left_hind_leg", CubeListBuilder.create().texOffs(8, 25).addBox(0.5F, 2.0F, 0.0F, 2.0F, 3.0F, 2.0F, new CubeDeformation(0.0F))
				.texOffs(20, 25).addBox(0.5F, -2.0F, -2.0F, 2.0F, 4.0F, 4.0F, new CubeDeformation(0.0F)), PartPose.offset(0.5F, 19.0F, 4.0F));

		PartDefinition right_front_leg = root.addOrReplaceChild("right_front_leg", CubeListBuilder.create().texOffs(32, 32).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(-1.0F, 19.0F, -4.0F));

		PartDefinition left_front_leg = root.addOrReplaceChild("left_front_leg", CubeListBuilder.create().texOffs(20, 33).addBox(-0.5F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.5F, 19.0F, -4.0F));

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override public ModelPart root() { return root; }
	@Override
	public void setupAnim(ZombieGoat entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		root.getAllParts().forEach(ModelPart::resetPose);
		walkAnimation.applyWalk(limbSwing, limbSwingAmount, 3.0F, 3.0F);
	}
}
