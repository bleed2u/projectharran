package dev.parkour.mixin.client;

import dev.parkour.client.BodyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemFeatureRenderer.class)
public abstract class HeldItemFeatureRendererMixin {
    /** Предмет уже нарисован перед камерой, на теле он не нужен. */
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void parkour$noBodyItem(CallbackInfo ci) {
        if (BodyRenderer.rendering) ci.cancel();
    }
}
