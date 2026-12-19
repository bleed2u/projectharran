package dev.parkour.mixin.client;

import dev.parkour.client.ItemPickupClient;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Правая кнопка на предмете, лежащем на земле, подбирает его вместо обычного использования. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Inject(method = "doItemUse", at = @At("HEAD"), cancellable = true)
    private void parkour$pickup(CallbackInfo ci) {
        if (ItemPickupClient.tryPickup()) ci.cancel();
    }
}
