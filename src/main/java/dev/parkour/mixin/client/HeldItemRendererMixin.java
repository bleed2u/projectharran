package dev.parkour.mixin.client;

import dev.parkour.client.CameraEffects;
import dev.parkour.client.FirstPersonArms;
import dev.parkour.client.MeleeController;
import dev.parkour.client.MeleeRenderer;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
    @Inject(method = "renderItem(FLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider$Immediate;Lnet/minecraft/client/network/ClientPlayerEntity;I)V",
            at = @At("HEAD"), cancellable = true)
    private void parkour$arms(float tickDelta, MatrixStack matrices, VertexConsumerProvider.Immediate consumers,
                              ClientPlayerEntity player, int light, CallbackInfo ci) {
        if (MeleeController.active(player)) { // оружие ближнего боя: своя рука и свои анимации
            MeleeRenderer.render(tickDelta, matrices, consumers, player, light);
            ci.cancel();
            return;
        }
        if (FirstPersonArms.shouldReplaceHands(player)) {
            FirstPersonArms.render(tickDelta, matrices, consumers, player, light);
            ci.cancel();
            return;
        }
        if (FirstPersonArms.shouldHideHands(player)) {
            ci.cancel();
            return;
        }
        // предмет в руке тоже покачивается в такт шагам
        float phase = MathHelper.lerp(tickDelta, CameraEffects.prevPhase, CameraEffects.phase);
        float a = MathHelper.lerp(tickDelta, CameraEffects.prevAmount, CameraEffects.amount);
        matrices.translate(MathHelper.sin(phase) * a * 0.04f, -Math.abs(MathHelper.cos(phase)) * a * 0.05f, 0);
    }
}
