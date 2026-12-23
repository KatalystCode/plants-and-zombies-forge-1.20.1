// Ported from upstream java/joshxviii/plantz/model/projectiles/MissileModel.java (MPL-2.0). Changes: Model base class (1.20.1).
package joshxviii.plantz.model.projectiles;

import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import org.jetbrains.annotations.NotNull;

import static joshxviii.plantz.UtilsKt.pazResource;

public class MissileModel extends Model {
    private final ModelPart plantz$root;
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(pazResource("missle"), "main");
    private final ModelPart rocket;

    public MissileModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.plantz$root = root;
        this.rocket = root.getChild("rocket");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition rocket = partdefinition.addOrReplaceChild("rocket", CubeListBuilder.create().texOffs(0, 0).addBox(-1.5F, -5.0F, -1.5F, 3.0F, 8.0F, 3.0F, new CubeDeformation(0.0F))
                .texOffs(12, 0).addBox(-3.0F, -2.0F, 0.0F, 6.0F, 5.0F, 0.0F, new CubeDeformation(0.0F))
                .texOffs(0, 11).addBox(0.0F, -2.0F, -3.0F, 0.0F, 5.0F, 6.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 24.0F, 0.0F, 0.0F, -1.5708F, 1.5708F));

        return LayerDefinition.create(meshdefinition, 32, 32);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
        plantz$root.render(poseStack, buffer, light, overlay, r, g, b, a);
    }
}
