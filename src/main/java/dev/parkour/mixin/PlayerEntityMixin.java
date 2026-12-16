package dev.parkour.mixin;

import dev.parkour.ParkourHolder;
import dev.parkour.ParkourState;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class PlayerEntityMixin implements ParkourHolder {
    @Unique private ParkourState parkour$state = ParkourState.NONE;

    @Override public ParkourState parkour$getState() { return parkour$state; }
    @Override public void parkour$setState(ParkourState state) { parkour$state = state; }

    @Unique private long parkour$rollTime = -100;

    @Override public void parkour$armRoll() {
        parkour$rollTime = ((PlayerEntity) (Object) this).getWorld().getTime();
    }

    @Inject(method = "handleFallDamage", at = @At("HEAD"), cancellable = true)
    private void parkour$rollLanding(float distance, float multiplier, DamageSource source,
                                     CallbackInfoReturnable<Boolean> cir) {
        if (((PlayerEntity) (Object) this).getWorld().getTime() - parkour$rollTime <= 10) {
            parkour$rollTime = -100;
            cir.setReturnValue(false);
        }
    }

    /** В подкате хитбокс низкий: можно проскользить под блоком. */
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void parkour$slidePose(CallbackInfo ci) {
        if (parkour$state == ParkourState.SLIDE || parkour$state == ParkourState.ROLL) {
            ((PlayerEntity) (Object) this).setPose(EntityPose.SWIMMING);
            ci.cancel();
        }
    }
}
