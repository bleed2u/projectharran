package dev.parkour.client;

import dev.parkour.ParkourState;
import dev.parkour.melee.MeleeNet;
import dev.parkour.melee.MeleeProfile;
import dev.parkour.melee.MeleeWeaponItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.MathHelper;

/**
 * Читает кнопки мыши и V, ведёт автомат боя (MeleeMachine) и отправляет серверу удары.
 * ЛКМ клик: удар. ЛКМ держать: замах и сильный удар. ПКМ держать: блок. ПКМ + ЛКМ: толчок. V: бросок.
 * Само попадание считает сервер (MeleeServer).
 */
public final class MeleeController {
    private MeleeController() {
    }

    public static final MeleeMachine MACHINE = new MeleeMachine();
    /** Тиков на то, чтобы рука с оружием поднялась при выборе предмета. */
    public static final int EQUIP_TICKS = 7;

    public static int equip = EQUIP_TICKS;
    /** Оружие, по которому идут тайминги, и последний показанный предмет (нужен, пока летит бросок). */
    public static MeleeProfile profile = MeleeProfile.MACHETE;
    public static net.minecraft.item.ItemStack shownStack = net.minecraft.item.ItemStack.EMPTY;

    private static Item lastItem;
    private static float roll, prevRoll, pitch, prevPitch;
    private static final MeleeAnim.Pose camPose = new MeleeAnim.Pose();

    public static boolean holding(net.minecraft.entity.player.PlayerEntity p) {
        return p != null && p.getMainHandStack().getItem() instanceof MeleeWeaponItem;
    }

    /** Нужно ли рисовать руку с оружием: оружие в руке или ещё идёт анимация броска. */
    public static boolean active(ClientPlayerEntity p) {
        if (p == null || p.isInvisible() || p.isSpectator() || ParkourController.INSTANCE.state != ParkourState.NONE) return false;
        return holding(p) || MACHINE.state == MeleeMachine.State.THROW;
    }

    public static void tick(MinecraftClient mc) {
        prevRoll = roll;
        prevPitch = pitch;
        ClientPlayerEntity p = mc.player;

        boolean throwPressed = false;
        while (ParkourClient.throwKey.wasPressed()) throwPressed = true;

        boolean canFight = p != null && mc.currentScreen == null && !p.isSpectator() && !p.hasVehicle()
                && ParkourController.INSTANCE.state == ParkourState.NONE;
        boolean has = canFight && holding(p);
        boolean finishingThrow = p != null && !has && MACHINE.state == MeleeMachine.State.THROW;

        if (!has && !finishingThrow) {
            MACHINE.reset();
            lastItem = null;
            roll *= 0.6f;
            pitch *= 0.6f;
            return;
        }

        if (has) {
            MeleeWeaponItem w = (MeleeWeaponItem) p.getMainHandStack().getItem();
            profile = w.profile;
            shownStack = p.getMainHandStack();
            if (lastItem != w) { // только что взяли оружие в руку
                lastItem = w;
                equip = 0;
                MACHINE.reset();
            }
        }
        if (equip < EQUIP_TICKS) equip++;

        boolean attack = has && mc.options.attackKey.isPressed();
        boolean use = has && mc.options.useKey.isPressed();
        if (equip < EQUIP_TICKS - 2) { // пока рука поднимается, бить нельзя
            attack = false;
            use = false;
            throwPressed = false;
        }
        if (!Stamina.I.canAct() && MACHINE.state != MeleeMachine.State.CHARGE) { // выдохся: бить и бросать нельзя, блок можно
            attack = false;
            throwPressed = false;
        }
        MACHINE.tick(profile, attack, use, throwPressed);

        switch (MACHINE.event) {
            case MeleeMachine.E_LIGHT -> { sendHit(MeleeNet.KIND_LIGHT, 0f); Stamina.I.spend(Stamina.COST_LIGHT); }
            case MeleeMachine.E_HEAVY -> { sendHit(MeleeNet.KIND_HEAVY, MACHINE.charge); Stamina.I.spend(Stamina.costHeavy(MACHINE.charge)); }
            case MeleeMachine.E_SHOVE -> { sendHit(MeleeNet.KIND_SHOVE, 0f); Stamina.I.spend(Stamina.COST_SHOVE); }
            case MeleeMachine.E_THROW -> {
                Stamina.I.spend(Stamina.COST_THROW);
                if (ClientPlayNetworking.canSend(MeleeNet.THROW)) {
                    ClientPlayNetworking.send(MeleeNet.THROW, PacketByteBufs.create());
                }
            }
            default -> { }
        }

        // качание камеры: к расчётному значению подходим плавно, чтобы смена состояний не дёргала экран
        MeleeAnim.compute(camPose, profile, MACHINE, 0f, p != null ? p.age * 0.05 : 0);
        roll += (camPose.camRoll - roll) * 0.5f;
        pitch += (camPose.camPitch - pitch) * 0.5f;
    }

    private static void sendHit(int kind, float charge) {
        if (!ClientPlayNetworking.canSend(MeleeNet.MELEE)) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeByte(kind);
        buf.writeFloat(charge);
        ClientPlayNetworking.send(MeleeNet.MELEE, buf);
    }

    public static float cameraRoll(float td) {
        return MathHelper.lerp(td, prevRoll, roll);
    }

    public static float cameraPitch(float td) {
        return MathHelper.lerp(td, prevPitch, pitch);
    }
}
