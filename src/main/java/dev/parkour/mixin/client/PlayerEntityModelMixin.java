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
        if (!BodyRenderer.rendering) return;
        PlayerEntityModel<?> m = (PlayerEntityModel<?>) (Object) this;
        boolean slide = ParkourController.INSTANCE.state == ParkourState.SLIDE;
        m.head.visible = m.hat.visible = false;
        if (slide) {
            m.body.visible = m.jacket.visible = false;
            m.rightLeg.pitch = -1.5f;
            m.leftLeg.pitch = -1.3f;
            m.rightPants.copyTransform(m.rightLeg);
            m.leftPants.copyTransform(m.leftLeg);
        }
        if (BodyRenderer.hideRightArm || slide) m.rightArm.visible = m.rightSleeve.visible = false;
        if (BodyRenderer.hideLeftArm || slide) m.leftArm.visible = m.leftSleeve.visible = false;
    }
}
