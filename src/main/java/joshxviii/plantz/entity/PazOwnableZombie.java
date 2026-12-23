package joshxviii.plantz.entity;

import joshxviii.plantz.entity.zombie.PazZombie;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.Level;

/** Upstream PazOwnableZombie.java: in Java because Entity.level() and OwnableEntity.level() differ in return type. */
public abstract class PazOwnableZombie extends PazZombie implements OwnableEntity {
    public PazOwnableZombie(EntityType<? extends PazZombie> type, Level level) { super(type, level); }
}
