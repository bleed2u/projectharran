package dev.parkour.item;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;

/** Подбор предметов с земли только по правой кнопке мыши (автоподбор отключён в ItemEntityMixin). */
public final class ItemPickup {
    private ItemPickup() {
    }

    public static final Identifier PICKUP = new Identifier("parkour", "pickup");

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(PICKUP, (server, player, handler, buf, sender) -> {
            int id = buf.readVarInt();
            server.execute(() -> pickup(player, id));
        });
    }

    private static void pickup(ServerPlayerEntity p, int id) {
        if (p.isSpectator() || !p.isAlive()) return;
        Entity e = p.getServerWorld().getEntityById(id);
        if (!(e instanceof ItemEntity ie) || !ie.isAlive()) return;
        if (p.getEyePos().squaredDistanceTo(ie.getPos()) > 4.5 * 4.5) return;   // дальше вытянутой руки нельзя
        ItemStack stack = ie.getStack();
        int before = stack.getCount();
        ItemStack rest = stack.copy();
        p.getInventory().insertStack(rest);
        int taken = before - rest.getCount();
        if (taken <= 0) return;
        p.sendPickup(ie, taken);
        p.getServerWorld().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_ITEM_PICKUP,
                SoundCategory.PLAYERS, 0.2f, 1.4f + p.getRandom().nextFloat() * 0.6f);
        if (rest.isEmpty()) ie.discard();
        else ie.setStack(rest);
    }
}
