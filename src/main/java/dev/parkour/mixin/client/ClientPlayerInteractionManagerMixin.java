package dev.parkour.mixin.client;

import dev.parkour.client.MeleeController;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * С оружием ближнего боя в руке ЛКМ не бьёт сам по себе и не ломает блоки:
 * удары идут через замах (MeleeController), иначе нельзя было бы зажать кнопку и зарядить удар.
 */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("HEAD"), cancellable = true)
    private void parkour$noVanillaHit(PlayerEntity player, Entity target, CallbackInfo ci) {
        if (MeleeController.holding(player)) ci.cancel();
    }

    @Inject(method = "attackBlock", at = @At("HEAD"), cancellable = true)
    private void parkour$noVanillaBreak(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        if (MeleeController.holding(net.minecraft.client.MinecraftClient.getInstance().player)) cir.setReturnValue(false);
    }

    @Inject(method = "updateBlockBreakingProgress", at = @At("HEAD"), cancellable = true)
    private void parkour$noVanillaBreakHold(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        if (MeleeController.holding(net.minecraft.client.MinecraftClient.getInstance().player)) cir.setReturnValue(false);
    }
}
