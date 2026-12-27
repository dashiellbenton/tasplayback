package dev.dbenton.tasplayback.fabric.mc1144.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Entity.class)
public interface EntityAccessor {
    @Accessor("DATA_SHARED_FLAGS_ID")
    static EntityDataAccessor<Byte> tasp$sharedFlagsId() { throw new AssertionError(); }
    /** Protected before 1.15. */
    @Invoker("setPose") void tasp$setPose(net.minecraft.world.entity.Pose pose);
}
