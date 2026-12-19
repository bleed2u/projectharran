package dev.parkour.client;

import dev.parkour.ParkourHolder;
import dev.parkour.ParkourMod;
import dev.parkour.ParkourState;
import dev.parkour.melee.MeleeItems;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ParkourClient implements ClientModInitializer {
    public static KeyBinding slideKey, throwKey, boostKey;

    // Shift: быстрое нажатие включает постоянный бег (пока идёшь вперёд), удержание работает как раньше
    private static boolean keyDown, latched;
    private static long pressedAt;
    private static final long TAP_MS = 250;

    /** Бежим: Shift удерживается или бег включён нажатием. */
    public static boolean runHeld() {
        return keyDown || latched;
    }

    /** Физическое состояние клавиши Shift: для кувырка нужен именно момент нажатия. */
    public static boolean runKeyDown() {
        return keyDown;
    }

    public static boolean boostHeld() {
        return boostKey != null && boostKey.isPressed();
    }

    private static void tickRun(MinecraftClient mc) {
        boolean down = mc.options.sprintKey.isPressed();
        long now = System.currentTimeMillis();
        if (down && !keyDown) pressedAt = now;
        if (!down && keyDown && now - pressedAt < TAP_MS) latched = !latched;
        keyDown = down;
        // постоянный бег выключается, когда отпустили W, присели или открыли экран
        if (mc.player == null || mc.currentScreen != null || mc.player.input.movementForward <= 0 || mc.player.isSneaking()) {
            latched = false;
        }
    }

    @Override
    public void onInitializeClient() {
        slideKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.parkour.slide", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "category.parkour"));

        boostKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.parkour.boost", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_CONTROL, "category.parkour"));

        throwKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.parkour.throw", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.parkour"));
        EntityRendererRegistry.register(MeleeItems.THROWN, ThrownWeaponRenderer::new);

        BodyRenderer.register();
        PlayerAnimationAccess.REGISTER_ANIMATION_EVENT.register((player, stack) ->
                stack.addAnimLayer(1000, new ParkourAnimation(player)));
        ClientPlayNetworking.registerGlobalReceiver(ParkourMod.SYNC_PACKET, (mc, handler, buf, sender) -> {
            int entityId = buf.readInt();
            int state = buf.readByte();
            mc.execute(() -> {
                if (mc.world != null && mc.world.getEntityById(entityId) instanceof ParkourHolder holder
                        && state >= 0 && state < ParkourState.values().length) {
                    holder.parkour$setState(ParkourState.values()[state]);
                }
            });
        });

        HudRenderer.register();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            setupKeys(mc);
            tickRun(mc);
            ItemPickupClient.tick(mc);
            if (mc.player == null) Stamina.I.reset(); else if (!mc.isPaused()) Stamina.I.tick();
            MeleeController.tick(mc);
            if (mc.currentScreen instanceof TitleScreen) mc.setScreen(new HaranMenuScreen());
            if (mc.player != null && !mc.isPaused()) {
                CameraEffects.tick(mc.player);
                // в висе тело остаётся лицом к стене, куда бы мы ни смотрели
                ParkourController c = ParkourController.INSTANCE;
                if ((c.state == ParkourState.HANG || c.state == ParkourState.PULLUP) && c.ledge != null) {
                    mc.player.bodyYaw = mc.player.prevBodyYaw = c.ledge.dir().asRotation();
                }
            }
        });
    }

    private boolean checked;

    /** Один раз при первом запуске: Shift = бег, Ctrl = присесть. Потом можно переназначить. */
    private void setupKeys(MinecraftClient mc) {
        if (checked) return;
        checked = true;
        // Ctrl теперь ускорение, поэтому присед переезжает на C (один раз, если стоял на Ctrl)
        Path v2 = FabricLoader.getInstance().getConfigDir().resolve("parkour_keys_v2");
        if (!Files.exists(v2)) {
            if (mc.options.sneakKey.getBoundKeyTranslationKey().equals("key.keyboard.left.control")) {
                mc.options.sneakKey.setBoundKey(InputUtil.fromTranslationKey("key.keyboard.c"));
                KeyBinding.updateKeysByCode();
                mc.options.write();
            }
            try {
                Files.createFile(v2);
            } catch (IOException ignored) {
            }
        }
        Path marker = FabricLoader.getInstance().getConfigDir().resolve("parkour_keys_set");
        if (Files.exists(marker)) return;
        mc.options.sprintKey.setBoundKey(InputUtil.fromTranslationKey("key.keyboard.left.shift"));
        mc.options.sneakKey.setBoundKey(InputUtil.fromTranslationKey("key.keyboard.c"));
        mc.options.getAutoJump().setValue(false);
        KeyBinding.updateKeysByCode();
        mc.options.write();
        try {
            Files.createFile(marker);
        } catch (IOException ignored) {
        }
    }
}
