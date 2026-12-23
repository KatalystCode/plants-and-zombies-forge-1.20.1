// Ported from upstream java/joshxviii/plantz/model/projectiles/MelonModel.java (MPL-2.0). Changes: Model base class (1.20.1).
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

public class MelonModel extends Model {
    private final ModelPart plantz$root;
    public static final ModelLayerLocation LAYER_LOCATION = new ModelLayerLocation(pazResource("melon"), "main");
    private final ModelPart body;

    public MelonModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        this.plantz$root = root;
        this.body = root.getChild("body");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition meshdefinition = new MeshDefinition();
        PartDefinition partdefinition = meshdefinition.getRoot();

        PartDefinition body = partdefinition.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 0).addBox(-6.0F, -6.0F, -7.0F, 12.0F, 11.0F, 14.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, 24.5F, 0.0F, 0.0F, -1.5708F, 0.0F));

        return LayerDefinition.create(meshdefinition, 64, 64);
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
        plantz$root.render(poseStack, buffer, light, overlay, r, g, b, a);
    }
}
