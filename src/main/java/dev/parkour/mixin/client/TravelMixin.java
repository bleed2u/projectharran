package dev.parkour.mixin.client;

import dev.parkour.client.ParkourController;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
public abstract class TravelMixin {
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void parkour$travel(Vec3d input, CallbackInfo ci) {
        if ((Object) this instanceof ClientPlayerEntity player && ParkourController.INSTANCE.travel(player)) {
            ci.cancel();
        }
    }
}
