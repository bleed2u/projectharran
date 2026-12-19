package dev.parkour.mixin;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Предметы на земле: никакого автоподбора, зато отскок при падении (подбор по ПКМ, см. ItemPickup). */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin extends Entity {
    @Unique private double parkour$prevVy;
    @Unique private boolean parkour$wasGround;

    public ItemEntityMixin(EntityType<?> type, World world) {
        super(type, world);
    }

    @Inject(method = "onPlayerCollision", at = @At("HEAD"), cancellable = true)
    private void parkour$noAutoPickup(PlayerEntity player, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void parkour$before(CallbackInfo ci) {
        parkour$prevVy = getVelocity().y;
        parkour$wasGround = isOnGround();
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void parkour$bounce(CallbackInfo ci) {
        if (!parkour$wasGround && isOnGround() && parkour$prevVy < -0.22) {
            Vec3d v = getVelocity();
            setVelocity(v.x * 0.65, -parkour$prevVy * 0.38, v.z * 0.65);
            setOnGround(false);
            velocityModified = true;
        }
    }
}
