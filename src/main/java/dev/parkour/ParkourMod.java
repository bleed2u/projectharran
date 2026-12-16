package dev.parkour;

import dev.parkour.mixin.ServerPlayNetworkHandlerAccessor;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.util.Identifier;

public class ParkourMod implements ModInitializer {
    public static final Identifier STATE_PACKET = new Identifier("parkour", "state");

    @Override
    public void onInitialize() {
        ServerPlayNetworking.registerGlobalReceiver(STATE_PACKET, (server, player, handler, buf, sender) -> {
            int id = buf.readByte();
            server.execute(() -> {
                if (id < 0 || id >= ParkourState.values().length) return;
                ParkourState state = ParkourState.values()[id];
                ((ParkourHolder) player).parkour$setState(state);
                if (state.offGround()) {
                    player.fallDistance = 0;
                    // чтобы сервер не кикал за "полёт" во время виса
                    ((ServerPlayNetworkHandlerAccessor) handler).parkour$setFloatingTicks(0);
                }
            });
        });
    }
}
