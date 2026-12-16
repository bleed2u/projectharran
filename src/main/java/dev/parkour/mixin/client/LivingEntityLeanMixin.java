package dev.parkour.mixin.client;

import dev.parkour.client.BodyRenderer;
import dev.parkour.ParkourHolder;
import dev.parkour.ParkourState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityLeanMixin {
    /** В подкате тело не должно ложиться лицом вниз, как при плавании. */
    @Inject(method = "getLeaningPitch", at = @At("HEAD"), cancellable = true)
    private void parkour$upright(float tickDelta, CallbackInfoReturnable<Float> cir) {
        boolean low = false;
        if ((Object) this instanceof ParkourHolder holder) {
            ParkourState state = holder.parkour$getState();
            low = state == ParkourState.SLIDE || state == ParkourState.ROLL;
        }
        if (BodyRenderer.rendering || low) cir.setReturnValue(0f);
    }
}
