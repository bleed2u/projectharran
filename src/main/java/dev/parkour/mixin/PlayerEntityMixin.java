package dev.parkour.mixin;

import dev.parkour.ParkourHolder;
import dev.parkour.ParkourState;
import net.minecraft.entity.EntityPose;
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

    /** В подкате хитбокс низкий: можно проскользить под блоком. */
    @Inject(method = "updatePose", at = @At("HEAD"), cancellable = true)
    private void parkour$slidePose(CallbackInfo ci) {
        if (parkour$state == ParkourState.SLIDE) {
            ((PlayerEntity) (Object) this).setPose(EntityPose.SWIMMING);
            ci.cancel();
        }
    }
}
