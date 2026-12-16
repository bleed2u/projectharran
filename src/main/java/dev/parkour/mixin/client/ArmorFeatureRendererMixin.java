package dev.parkour.mixin.client;

import dev.parkour.client.BodyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.client.render.entity.feature.ArmorFeatureRenderer;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.EquipmentSlot;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ArmorFeatureRenderer.class)
public abstract class ArmorFeatureRendererMixin {
    @Inject(method = "setVisible", at = @At("TAIL"))
    private void parkour$armor(BipedEntityModel<?> model, EquipmentSlot slot, CallbackInfo ci) {
        if (!BodyRenderer.rendering) return;
        model.head.visible = model.hat.visible = false;
        if (BodyRenderer.hideRightArm) model.rightArm.visible = false;
        if (BodyRenderer.hideLeftArm) model.leftArm.visible = false;
    }
}
