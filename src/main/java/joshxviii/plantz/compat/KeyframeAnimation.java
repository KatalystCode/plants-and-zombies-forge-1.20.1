package joshxviii.plantz.compat;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.AnimationState;
import org.joml.Vector3f;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 1.20.1 stand-in for 26.x's net.minecraft.client.animation.KeyframeAnimation (an AnimationDefinition baked to a part tree).
 * Works on ANY model (1.20.1's KeyframeAnimations only takes HierarchicalModel; humanoid zombie models aren't one).
 * Same maths as 1.20.1 KeyframeAnimations.animate, with bones looked up by name under the baked root.
 */
public final class KeyframeAnimation {
    private static final Vector3f CACHE = new Vector3f();
    private final AnimationDefinition definition;
    private final Function<String, ModelPart> lookup;

    private KeyframeAnimation(AnimationDefinition definition, Function<String, ModelPart> lookup) {
        this.definition = definition;
        this.lookup = lookup;
    }

    /** Upstream: definition.bake(root). The root itself also answers to "root". */
    public static KeyframeAnimation bake(AnimationDefinition definition, ModelPart root) {
        return new KeyframeAnimation(definition, PartLookup.create(root));
    }

    public AnimationDefinition definition() { return definition; }

    public void apply(AnimationState state, float ageInTicks) { apply(state, ageInTicks, 1.0F); }

    public void apply(AnimationState state, float ageInTicks, float speed) {
        state.updateTime(ageInTicks, speed);
        state.ifStarted(s -> animate(s.getAccumulatedTime(), 1.0F));
    }

    /** Same maths as 1.20.1 HierarchicalModel.animateWalk. */
    public void applyWalk(float walkPos, float walkSpeed, float timeMultiplier, float speedMultiplier) {
        long t = (long) (walkPos * 50.0F * timeMultiplier);
        float scale = Math.min(walkSpeed * speedMultiplier, 1.0F);
        animate(t, scale);
    }

    public void applyStatic() { animate(0L, 1.0F); }

    private void animate(long elapsedMs, float scale) {
        float seconds = (float) elapsedMs / 1000.0F;
        float t = definition.looping() ? seconds % definition.lengthInSeconds() : seconds;
        for (Map.Entry<String, List<AnimationChannel>> e : definition.boneAnimations().entrySet()) {
            ModelPart part = lookup.apply(e.getKey());
            if (part == null) continue;
            for (AnimationChannel ch : e.getValue()) {
                Keyframe[] kfs = ch.keyframes();
                int i = Math.max(0, Mth.binarySearch(0, kfs.length, idx -> t <= kfs[idx].timestamp()) - 1);
                int j = Math.min(kfs.length - 1, i + 1);
                Keyframe a = kfs[i];
                Keyframe b = kfs[j];
                float dt = t - a.timestamp();
                float alpha = j != i ? Mth.clamp(dt / (b.timestamp() - a.timestamp()), 0.0F, 1.0F) : 0.0F;
                b.interpolation().apply(CACHE, alpha, kfs, i, j, scale);
                ch.target().apply(part, CACHE);
            }
        }
    }
}
