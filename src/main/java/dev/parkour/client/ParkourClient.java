package dev.parkour.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class ParkourClient implements ClientModInitializer {
    public static KeyBinding slideKey;

    public static boolean runHeld() {
        return MinecraftClient.getInstance().options.sprintKey.isPressed();
    }

    @Override
    public void onInitializeClient() {
        slideKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.parkour.slide", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "category.parkour"));

        BodyRenderer.register();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            setupKeys(mc);
            if (mc.player != null && !mc.isPaused()) CameraEffects.tick(mc.player);
        });
    }

    private boolean checked;

    /** Один раз при первом запуске: Shift = бег, Ctrl = присесть. Потом можно переназначить. */
    private void setupKeys(MinecraftClient mc) {
        if (checked) return;
        checked = true;
        Path marker = FabricLoader.getInstance().getConfigDir().resolve("parkour_keys_set");
        if (Files.exists(marker)) return;
        mc.options.sprintKey.setBoundKey(InputUtil.fromTranslationKey("key.keyboard.left.shift"));
        mc.options.sneakKey.setBoundKey(InputUtil.fromTranslationKey("key.keyboard.left.control"));
        mc.options.getAutoJump().setValue(false);
        KeyBinding.updateKeysByCode();
        mc.options.write();
        try {
            Files.createFile(marker);
        } catch (IOException ignored) {
        }
    }
}
