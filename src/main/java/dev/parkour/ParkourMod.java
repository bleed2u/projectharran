package dev.parkour;

import dev.parkour.melee.MeleeItems;
import dev.parkour.melee.MeleeServer;
import dev.parkour.mixin.ServerPlayNetworkHandlerAccessor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.util.Identifier;

public class ParkourMod implements ModInitializer {
    public static final Identifier STATE_PACKET = new Identifier("parkour", "state");

    public static final Identifier ROLL_PACKET = new Identifier("parkour", "roll");
    public static final Identifier SYNC_PACKET = new Identifier("parkour", "sync");

    @Override
    public void onInitialize() {
        dev.parkour.block.SwingBarBlock.register();
        dev.parkour.item.ItemPickup.register();
        MeleeItems.register();
        MeleeServer.register();
        ServerPlayNetworking.registerGlobalReceiver(ROLL_PACKET, (server, player, handler, buf, sender) ->
                server.execute(() -> ((ParkourHolder) player).parkour$armRoll()));

        ServerPlayNetworking.registerGlobalReceiver(STATE_PACKET, (server, player, handler, buf, sender) -> {
            int id = buf.readByte();
            server.execute(() -> {
                if (id < 0 || id >= ParkourState.values().length) return;
                ParkourState state = ParkourState.values()[id];
                ParkourHolder holder = (ParkourHolder) player;
                if (holder.parkour$getState() != state) { // другие игроки тоже видят анимацию
                    for (var other : PlayerLookup.tracking(player)) {
                        var out = PacketByteBufs.create();
                        out.writeInt(player.getId());
                        out.writeByte(id);
                        ServerPlayNetworking.send(other, SYNC_PACKET, out);
                    }
                }
                holder.parkour$setState(state);
                if (state.offGround()) {
                    player.fallDistance = 0;
                    // чтобы сервер не кикал за "полёт" во время виса
                    ((ServerPlayNetworkHandlerAccessor) handler).parkour$setFloatingTicks(0);
                }
            });
        });
    }
}
