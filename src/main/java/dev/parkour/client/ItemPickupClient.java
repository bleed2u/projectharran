package dev.parkour.client;

import dev.parkour.item.ItemPickup;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

import java.util.Optional;

/** Находит предмет на земле под прицелом (до 3 блоков, за блоками не видно) и отправляет подбор по ПКМ. */
public final class ItemPickupClient {
    private ItemPickupClient() {
    }

    public static ItemEntity target;
    private static final double REACH = 3.0;

    public static void tick(MinecraftClient mc) {
        target = null;
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.world == null || mc.currentScreen != null || p.isSpectator()) return;
        Vec3d eye = p.getCameraPosVec(1f);
        Vec3d dir = p.getRotationVec(1f);
        double reach = REACH;
        if (mc.crosshairTarget != null && mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
            reach = Math.min(reach, mc.crosshairTarget.getPos().distanceTo(eye));
        }
        Vec3d end = eye.add(dir.multiply(reach));
        Box area = new Box(eye, end).expand(0.5);
        double best = Double.MAX_VALUE;
        for (ItemEntity e : mc.world.getEntitiesByClass(ItemEntity.class, area, i -> i.isAlive())) {
            Optional<Vec3d> hit = e.getBoundingBox().expand(0.2).raycast(eye, end);
            if (hit.isPresent()) {
                double d = hit.get().squaredDistanceTo(eye);
                if (d < best) {
                    best = d;
                    target = e;
                }
            }
        }
    }

    /** Вызывается из doItemUse: true, если нажатие потрачено на подбор. */
    public static boolean tryPickup() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (target == null || mc.player == null || !target.isAlive()) return false;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(target.getId());
        ClientPlayNetworking.send(ItemPickup.PICKUP, buf);
        mc.player.swingHand(Hand.MAIN_HAND);
        return true;
    }
}
