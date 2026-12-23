package joshxviii.plantz.compat;

import net.minecraft.client.model.geom.ModelPart;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 1.20.1 stand-ins for 26.x ModelPart helpers. */
public final class PartCompat {
    private PartCompat() {}

    /** 26.x ModelPart.rotateBy(Quaternionf): compose a rotation onto the part's current Euler pose. */
    public static void rotateBy(ModelPart part, Quaternionf q) {
        Quaternionf current = new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
        current.mul(q);
        Vector3f e = current.getEulerAnglesZYX(new Vector3f());
        part.xRot = e.x; part.yRot = e.y; part.zRot = e.z;
    }
}
