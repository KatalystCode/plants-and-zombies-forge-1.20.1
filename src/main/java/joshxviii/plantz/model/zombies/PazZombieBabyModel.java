// Baby P&Z zombie model for 1.20.1. Upstream renders babies with vanilla 26.x's dedicated baby zombie model
// (ModelLayers.ZOMBIE_BABY = net.minecraft.client.model.monster.zombie.BabyZombieModel), and the *_baby.png textures are
// UV-mapped for it. 1.20.1 has no such model (it shrinks the adult), so its geometry is reproduced here, copied from the
// 26.3 class. Vanilla 1.20.1 humanoid code would shrink it again ("young") and reset limb positions to adult values every
// frame, so both are undone below.
package joshxviii.plantz.model.zombies;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import joshxviii.plantz.client.renderer.entity.zombie.PazZombieRenderState;
import joshxviii.plantz.entity.zombie.PazZombie;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

import static joshxviii.plantz.UtilsKt.pazResource;

public class PazZombieBabyModel<T extends PazZombie> extends PazZombieModel<T> {
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(pazResource("paz_zombie_baby"), "main");

    public PazZombieBabyModel(ModelPart root) { super(null, root); }

    /** 26.3 BabyZombieModel.createBodyLayer(CubeDeformation.NONE), verbatim numbers. */
    public static LayerDefinition createBodyLayer() {
        CubeDeformation d = CubeDeformation.NONE;
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-2.0F, -2.5F, -1.0F, 4.0F, 5.0F, 2.0F, d), PartPose.offset(0.0F, 17.5F, 0.0F));
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(3, 3).addBox(-3.0F, -6.25F, -3.0F, 6.0F, 6.0F, 6.0F, new CubeDeformation(0.0F))
                .texOffs(35, 3).addBox(-3.0F, -6.15F, -3.0F, 6.0F, 6.0F, 6.0F, new CubeDeformation(0.25F)), PartPose.offset(0.0F, 15.25F, 0.0F));
        root.addOrReplaceChild("hat", CubeListBuilder.create(), PartPose.ZERO);
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(36, 16).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 5.0F, 2.0F, d), PartPose.offset(-3.0F, 15.5F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().texOffs(28, 16).addBox(-1.0F, -0.5F, -1.0F, 2.0F, 5.0F, 2.0F, d), PartPose.offset(3.0F, 15.5F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(8, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, d), PartPose.offset(-1.0F, 20.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F, d), PartPose.offset(1.0F, 20.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void setupAnim(final PazZombieRenderState state) {
        super.setupAnim(state);
        // 1.20.1 HumanoidModel.setupAnim puts head/body/arms/legs back at adult positions; keep its rotations only.
        for (ModelPart p : new ModelPart[]{head, hat, body, rightArm, leftArm, rightLeg, leftLeg}) {
            PartPose init = p.getInitialPose();
            p.x = init.x; p.y = init.y; p.z = init.z;
        }
        hat.copyFrom(head);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
        this.young = false; // already baby-sized; don't let 1.20.1 shrink it a second time
        super.renderToBuffer(poseStack, buffer, light, overlay, r, g, b, a);
    }
}
