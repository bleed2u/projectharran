package dev.parkour.client;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.systems.RenderSystem;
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

/** Главное меню Project Haran. */
public class HaranMenuScreen extends Screen {
    /** Если положить сюда свою картинку, она заменит нарисованный город. */
    private static final Identifier CUSTOM_BG = new Identifier("parkour", "textures/gui/menu_bg.png");

    private Identifier skin;
    private boolean slim, skinRequested, customBg;
    private PlayerEntityModel<LivingEntity> model;
    private Entry continueButton;
    private LevelSummary lastWorld;

    private final HaranBackdrop backdrop = new HaranBackdrop();
    private final IdlePose pose = new IdlePose();
    /** Исходные точки крепления рук: из них считаем доворот торса. */
    private float rightArmX, rightArmZ, leftArmX, leftArmZ;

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
        backdrop.render(g, width, height, mouseX, customBg, CUSTOM_BG);
        g.fillGradient(0, 0, width, height, 0x10000000, 0x30000000);
        drawPlayer(g, backdrop.time());
        drawTitle(g);
        super.render(g, mouseX, mouseY, delta);
    }

    /** Персонаж стоит на крыше спиной к зрителю: дышит, переносит вес, осматривает город. */
    private void drawPlayer(DrawContext g, double time) {
        if (model == null) {
            var layer = slim ? EntityModelLayers.PLAYER_SLIM : EntityModelLayers.PLAYER;
            model = new PlayerEntityModel<>(client.getEntityModelLoader().getModelPart(layer), slim);
            model.child = false;
            rightArmX = model.rightArm.pivotX;
            rightArmZ = model.rightArm.pivotZ;
            leftArmX = model.leftArm.pivotX;
            leftArmZ = model.leftArm.pivotZ;
        }
        pose.update(time, backdrop.gust());

        // торс доворачивается вслед за взглядом: поворачиваем и руки вокруг оси тела
        float twist = pose.torsoYaw, cos = MathHelper.cos(twist), sin = MathHelper.sin(twist);
        model.body.yaw = twist;
        model.body.pitch = pose.breath * 0.012f;
        model.body.roll = pose.sway * 0.012f;
        model.rightArm.pivotX = rightArmX * cos + rightArmZ * sin;
        model.rightArm.pivotZ = -rightArmX * sin + rightArmZ * cos;
        model.leftArm.pivotX = leftArmX * cos + leftArmZ * sin;
        model.leftArm.pivotZ = -leftArmX * sin + leftArmZ * cos;
        model.rightArm.yaw = twist;
        model.leftArm.yaw = twist;

        // руки: дыхание, лёгкое колыхание от порывов ветра, вес на одну ногу
        float flutter = pose.gust * 0.05f;
        model.rightArm.roll = 0.09f + pose.breath * 0.02f + flutter + pose.sway * 0.01f;
        model.leftArm.roll = -0.09f - pose.breath * 0.02f - flutter + pose.sway * 0.01f;
        model.rightArm.pitch = 0.04f + pose.breath * 0.015f;
        model.leftArm.pitch = -0.03f - pose.breath * 0.015f;
        model.rightLeg.roll = 0.06f + pose.sway * 0.02f;
        model.leftLeg.roll = -0.06f + pose.sway * 0.02f;

        model.head.yaw = pose.headYaw;
        model.head.pitch = pose.headPitch;
        model.hat.copyTransform(model.head);
        model.jacket.copyTransform(model.body);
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

    /** Логотип: PROJECT / HARRAN (текстура рисуется tools/gen_menu_art.py). */
    private static final Identifier LOGO = new Identifier("parkour", "textures/gui/menu/logo.png");
    private static final int LOGO_W = 370, LOGO_H = 131;

    private void drawTitle(DrawContext g) {
        // ширина логотипа ~ треть экрана, но не выше доступного места над пунктами меню
        float k = Math.min(width * 0.36f / LOGO_W, (height / 2f - 34) / LOGO_H);
        float x = width / 12f - 14 * k;                  // в текстуре есть поле 14 px, выравниваем буквы по пунктам меню
        float y = height / 2f - 24 - LOGO_H * k;
        MatrixStack m = g.getMatrices();
        m.push();
        m.translate(x, y, 0f);
        m.scale(k, k, 1f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.drawTexture(LOGO, 0, 0, 0, 0, LOGO_W, LOGO_H, LOGO_W, LOGO_H);
        m.pop();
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
