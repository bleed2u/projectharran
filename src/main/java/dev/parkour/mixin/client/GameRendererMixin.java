package dev.parkour.mixin.client;

import dev.parkour.client.CameraEffects;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(method = "renderWorld", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/render/Camera;update(Lnet/minecraft/world/BlockView;Lnet/minecraft/entity/Entity;ZZF)V"))
    private void parkour$camera(float tickDelta, long limitTime, MatrixStack matrices, CallbackInfo ci) {
        if (!MinecraftClient.getInstance().options.getPerspective().isFirstPerson()) return;
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(CameraEffects.roll(tickDelta)));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(CameraEffects.pitch(tickDelta)));
    }

    /** Угол обзора растёт на бегу и в подкате. */
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true, require = 0)
    private void parkour$fov(net.minecraft.client.render.Camera camera, float tickDelta, boolean changingFov,
                             org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Double> cir) {
        if (changingFov) cir.setReturnValue(cir.getReturnValue() + CameraEffects.fovBonus(tickDelta));
    }

    /** Ванильное покачивание заменено своим. */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void parkour$noVanillaBob(MatrixStack matrices, float tickDelta, CallbackInfo ci) {
        ci.cancel();
    }
}
