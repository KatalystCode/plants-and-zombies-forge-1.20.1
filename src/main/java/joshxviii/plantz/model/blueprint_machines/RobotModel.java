package joshxviii.plantz.model.blueprint_machines;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import joshxviii.plantz.entity.blueprint_machines.ZombieRobot;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.AnimationState;

/** 1.20.1 base for the robot models: upstream's BlueprintMachineRenderState filled from the entity. */
public abstract class RobotModel extends EntityModel<ZombieRobot> {
	public static final class State {
		public float ageInTicks, xRot, yRot;
		public AnimationState initAnimationState, idleAnimationState, actionAnimationState;
	}
	protected final ModelPart root;
	public ModelPart root() { return root; }
	private final State state = new State();
	protected RobotModel(ModelPart root) { this.root = root; }
	public abstract void setupAnim(State state);
	@Override public void setupAnim(ZombieRobot robot, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		root.getAllParts().forEach(ModelPart::resetPose);
		state.ageInTicks = ageInTicks; state.xRot = headPitch; state.yRot = netHeadYaw;
		state.initAnimationState = robot.getInitAnimation(); state.idleAnimationState = robot.getIdleAnimation(); state.actionAnimationState = robot.getRobotActionAnimation();
		setupAnim(state);
	}
	@Override public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, float r, float g, float b, float a) {
		root.render(pose, buffer, light, overlay, r, g, b, a);
	}
}
