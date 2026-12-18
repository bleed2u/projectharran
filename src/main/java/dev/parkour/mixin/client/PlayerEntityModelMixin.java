package dev.parkour.mixin.client;

import dev.parkour.client.BodyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import dev.parkour.ParkourState;
import dev.parkour.client.ParkourController;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntityModel.class)
public abstract class PlayerEntityModelMixin {
    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void parkour$body(LivingEntity entity, float a, float b, float c, float d, float e, CallbackInfo ci) {
        PlayerEntityModel<?> m = (PlayerEntityModel<?>) (Object) this;
        if (!BodyRenderer.rendering) return;
        boolean slide = ParkourController.INSTANCE.state == ParkourState.SLIDE;
        boolean leap = ParkourController.INSTANCE.leaping;
        m.head.visible = m.hat.visible = false;
        if (slide || leap) {
            m.body.visible = m.jacket.visible = false;
            m.rightLeg.pitch = slide ? -1.5f : -1.2f;
            m.leftLeg.pitch = slide ? -1.3f : -0.7f;
            m.rightPants.copyTransform(m.rightLeg);
            m.leftPants.copyTransform(m.leftLeg);
        }
        if (BodyRenderer.hideRightArm || slide || leap) m.rightArm.visible = m.rightSleeve.visible = false;
        if (BodyRenderer.hideLeftArm || slide || leap) m.leftArm.visible = m.leftSleeve.visible = false;
    }
}
