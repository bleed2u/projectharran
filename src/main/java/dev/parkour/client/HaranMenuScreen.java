package dev.parkour.client;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.PressableWidget;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.util.DefaultSkinHelper;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.level.storage.LevelSummary;

import java.util.Random;

/** Главное меню Project Haran. */
public class HaranMenuScreen extends Screen {
    /** Если положить сюда свою картинку, она заменит нарисованный город. */
    private static final Identifier CUSTOM_BG = new Identifier("parkour", "textures/gui/menu_bg.png");

    private Identifier skin;
    private boolean slim, skinRequested, customBg;
    private PlayerEntityModel<LivingEntity> model;
    private Entry continueButton;
    private LevelSummary lastWorld;

    public HaranMenuScreen() {
        super(Text.literal("Project Haran"));
    }

    @Override
    protected void init() {
        customBg = client.getResourceManager().getResource(CUSTOM_BG).isPresent();
        requestSkin();

        int x = width / 12, y = height / 2 - 20, step = 18;
        continueButton = add("continue", x, y, () ->
                client.createIntegratedServerLoader().start(this, lastWorld.getName()));
        continueButton.active = lastWorld != null;
        add("single", x, y + step, () -> client.setScreen(new SelectWorldScreen(this)));
        add("multi", x, y + step * 2, () -> client.setScreen(new MultiplayerScreen(this)));
        add("options", x, y + step * 3, () -> client.setScreen(new OptionsScreen(this, client.options)));
        add("quit", x, y + step * 4, client::scheduleStop);
        findLastWorld();
    }

    private Entry add(String key, int x, int y, Runnable action) {
        return addDrawableChild(new Entry(x, y, Text.translatable("menu.parkour." + key), action));
    }

    private void findLastWorld() {
        try {
            var storage = client.getLevelStorage();
            storage.loadSummaries(storage.getLevelList()).thenAccept(list -> client.execute(() -> {
                lastWorld = list.stream().filter(s -> !s.isLocked())
                        .max((a, b) -> Long.compare(a.getLastPlayed(), b.getLastPlayed())).orElse(null);
                if (continueButton != null) continueButton.active = lastWorld != null;
            }));
        } catch (Exception e) {
            lastWorld = null;
        }
    }

    private void requestSkin() {
        if (skinRequested) return;
        skinRequested = true;
        GameProfile profile = client.getSession().getProfile();
        profile.getProperties().putAll(client.getSessionProperties());
        if (profile.getId() != null) {
            skin = DefaultSkinHelper.getTexture(profile.getId());
            slim = "slim".equals(DefaultSkinHelper.getModel(profile.getId()));
        } else {
            skin = DefaultSkinHelper.getTexture();
        }
        client.getSkinProvider().loadSkin(profile, (type, id, texture) -> {
            if (type == MinecraftProfileTexture.Type.SKIN) {
                skin = id;
                slim = "slim".equals(texture.getMetadata("model"));
                model = null; // пересоздать под тип рук
            }
        }, false);
    }

    @Override
    public void render(DrawContext g, int mouseX, int mouseY, float delta) {
        double time = System.currentTimeMillis() / 1000.0;
        if (customBg) g.drawTexture(CUSTOM_BG, 0, 0, 0, 0, width, height, width, height);
        else drawCity(g, time);
        g.fillGradient(0, 0, width, height, 0x22000000, 0x66000000);
        drawRoof(g);
        drawPlayer(g, time);
        drawTitle(g);
        super.render(g, mouseX, mouseY, delta);
    }

    private void drawCity(DrawContext g, double time) {
        g.fillGradient(0, 0, width, height, 0xFF38444F, 0xFFC4A882); // закатная дымка
        int[] colors = { 0xFF7D7A76, 0xFF4C5257, 0xFF252B31 };
        for (int layer = 0; layer < 3; layer++) {
            Random r = new Random(41 + layer);
            int base = height * (48 + layer * 14) / 100;
            for (int x = -8; x < width; ) {
                int w = 14 + r.nextInt(18 + layer * 12);
                int top = base - r.nextInt(height / 4);
                g.fill(x, top, x + w, height, colors[layer]);
                if (r.nextBoolean()) g.fill(x + w / 3, top - 8, x + w / 3 + 2, top, colors[layer]); // антенны
                if (layer > 0) {
                    for (int wy = top + 5; wy < height; wy += 9) {
                        for (int wx = x + 3; wx < x + w - 4; wx += 7) {
                            if (r.nextInt(14) == 0) g.fill(wx, wy, wx + 3, wy + 4, 0xAAE8B45A);
                        }
                    }
                }
                x += w + r.nextInt(6);
            }
            g.fillGradient(0, base - 20, width, height, 0x00B8AA98, 0x55B8AA98); // туман
        }
        for (int i = 0; i < 9; i++) { // птицы
            int x = (int) ((i * 97 + time * (8 + i % 3 * 4)) % (width + 20)) - 10;
            int y = height / 10 + (i * 37) % (height / 3);
            int wing = Math.sin(time * 6 + i) > 0 ? -1 : 1;
            g.fill(x - 3, y + wing, x, y + wing + 1, 0xFF1A1D20);
            g.fill(x, y, x + 2, y + 1, 0xFF1A1D20);
            g.fill(x + 2, y + wing, x + 5, y + wing + 1, 0xFF1A1D20);
        }
    }

    /** Край крыши из блоков под ногами персонажа. */
    private void drawRoof(DrawContext g) {
        int top = height * 88 / 100, size = Math.max(8, height / 18);
        Random r = new Random(7);
        for (int x = width * 64 / 100; x < width; x += size) {
            for (int y = top; y < height; y += size) {
                int shade = 0x40 + r.nextInt(20);
                g.fill(x, y, x + size, y + size, 0xFF000000 | shade << 16 | (shade - 6) << 8 | (shade - 12));
                g.fill(x, y, x + size, y + 1, 0x33FFFFFF);
                g.fill(x, y, x + 1, y + size, 0x55000000);
            }
        }
    }

    private void drawPlayer(DrawContext g, double time) {
        if (model == null) {
            var layer = slim ? EntityModelLayers.PLAYER_SLIM : EntityModelLayers.PLAYER;
            model = new PlayerEntityModel<>(client.getEntityModelLoader().getModelPart(layer), slim);
            model.child = false;
        }
        float breath = MathHelper.sin((float) time * 1.6f);
        model.rightArm.roll = 0.1f + breath * 0.02f;
        model.leftArm.roll = -0.1f - breath * 0.02f;
        model.rightArm.pitch = 0.05f;
        model.leftArm.pitch = -0.04f;
        model.rightLeg.roll = 0.07f;
        model.leftLeg.roll = -0.07f;
        model.head.yaw = MathHelper.sin((float) time * 0.35f) * 0.35f; // осматривает город
        model.hat.copyTransform(model.head);
        model.rightSleeve.copyTransform(model.rightArm);
        model.leftSleeve.copyTransform(model.leftArm);
        model.rightPants.copyTransform(model.rightLeg);
        model.leftPants.copyTransform(model.leftLeg);

        float scale = height * 0.36f;
        MatrixStack m = g.getMatrices();
        m.push();
        m.translate(width * 0.78f, height * 0.89f, 200);
        m.scale(-scale, scale, scale);       // спиной к зрителю
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(14));
        m.translate(0, -1.5f, 0);            // ступни в точке опоры
        DiffuseLighting.enableGuiDepthLighting();
        model.render(m, g.getVertexConsumers().getBuffer(RenderLayer.getEntityTranslucent(skin)),
                0xF000F0, OverlayTexture.DEFAULT_UV, 0.82f, 0.82f, 0.86f, 1f);
        g.draw();
        m.pop();
    }

    // Собственные блочные буквы 5x7
    private static final String[][] HARAN = {
            { "X...X", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X" },
            { ".XXX.", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X" },
            { "XXXX.", "X...X", "X...X", "XXXX.", "X.X..", "X..X.", "X...X" },
            { ".XXX.", "X...X", "X...X", "XXXXX", "X...X", "X...X", "X...X" },
            { "X...X", "XX..X", "XX..X", "X.X.X", "X..XX", "X..XX", "X...X" },
    };

    private void drawTitle(DrawContext g) {
        int px = Math.max(2, Math.min(width / 90, height / 45));
        int x = width / 12, y = height / 2 - 40 - px * 7;
        int cx = x;
        for (String[] letter : HARAN) {
            for (int row = 0; row < 7; row++) {
                int lean = (6 - row) * px / 3; // наклон вперёд, как на бегу
                for (int col = 0; col < 5; col++) {
                    if (letter[row].charAt(col) != 'X') continue;
                    int bx = cx + col * px + lean, by = y + row * px;
                    g.fill(bx + 2, by + 2, bx + px + 2, by + px + 2, 0x99000000);
                    g.fill(bx, by, bx + px, by + px, row < 3 ? 0xFFFFD27A : row < 5 ? 0xFFF2A93B : 0xFFD9861F);
                }
            }
            cx += px * 6;
        }
        g.drawTextWithShadow(textRenderer, "P  R  O  J  E  C  T", x + px * 2, y - 13, 0xFFF4EBDD);
        for (int i = 0; i < 3; i++) { // след движения
            g.fill(x + i * px * 3, y + px * 8 + i * 3, cx - px * (i + 1) * 3, y + px * 8 + i * 3 + 1, 0xAAF2A93B);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    /** Пункт меню: только текст, при наведении подсвечивается и сдвигается. */
    private class Entry extends PressableWidget {
        private final Runnable action;
        private float hover;

        Entry(int x, int y, Text text, Runnable action) {
            super(x, y, 140, 16, text);
            this.action = action;
        }

        @Override
        public void onPress() {
            action.run();
        }

        @Override
        protected void renderButton(DrawContext g, int mouseX, int mouseY, float delta) {
            hover += ((isSelected() && active ? 1 : 0) - hover) * Math.min(1, delta * 0.5f);
            int color = !active ? 0xFF77736C : isSelected() ? 0xFFFFD27A : 0xFFE4DED3;
            int shift = (int) (hover * 6);
            if (hover > 0.05f) g.fill(getX() - 8, getY() + 3, getX() - 6, getY() + 13, 0xFFF2A93B);
            g.drawTextWithShadow(textRenderer, getMessage(), getX() + shift, getY() + 4, color);
        }

        @Override
        protected void appendClickableNarrations(NarrationMessageBuilder builder) {
            appendDefaultNarrations(builder);
        }
    }
}
