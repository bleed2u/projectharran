package dev.parkour.client;

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;

/**
 * Худ в стиле Dying Light 2: здоровье слева сверху, компас сверху по центру, быстрые слоты слева снизу,
 * выносливость у центра внизу (показывается только когда её тратят) и затемнение краёв при истощении.
 * Всё рисуется заливками и текстом, текстур не нужно.
 */
public final class HudRenderer {
    private HudRenderer() {
    }

    private static final int WHITE = 0xFFFFFFFF;

    public static void register() {
        HudRenderCallback.EVENT.register(HudRenderer::render);
    }

    private static int argb(float a, int rgb) {
        return (MathHelper.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    public static void render(DrawContext g, float td) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || mc.options.hudHidden) return;
        int w = g.getScaledWindowWidth(), h = g.getScaledWindowHeight();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();

        vignette(g, w, h, Stamina.I.vignette(td));
        if (p.isSpectator()) return;
        health(g, mc, p, 10, 10);
        compass(g, mc, p, w / 2, 8, td);
        slots(g, mc, p, 10, h - 34);
        stamina(g, w / 2, h - 52, td);
        pickupHint(g, mc, w, h);
    }

    /** Тёмные края: градиенты от краёв к центру. */
    private static void vignette(DrawContext g, int w, int h, float k) {
        if (k <= 0.01f) return;
        int sx = (int) (w * 0.30f), sy = (int) (h * 0.34f);
        int dark = argb(k * 0.92f, 0x000000), clear = 0x00000000;
        g.fillGradient(0, 0, w, sy, dark, clear);
        g.fillGradient(0, h - sy, w, h, clear, dark);
        // боковые градиенты по горизонтали: fillGradient только вертикальный, поэтому режем полосками
        int steps = Math.max(8, sx / 3);
        for (int i = 0; i < steps; i++) {
            float t = 1f - i / (float) steps;
            int c = argb(k * 0.85f * t * t, 0x000000);
            int x0 = (int) (sx * i / (float) steps), x1 = (int) (sx * (i + 1) / (float) steps);
            g.fill(x0, 0, x1, h, c);
            g.fill(w - x1, 0, w - x0, h, c);
        }
        if (k > 0.5f) { // красноватый оттенок на пике
            g.fill(0, 0, w, h, argb((k - 0.5f) * 0.18f, 0x300000));
        }
    }

    private static void health(DrawContext g, MinecraftClient mc, ClientPlayerEntity p, int x, int y) {
        float max = Math.max(1f, p.getMaxHealth());
        float hp = MathHelper.clamp(p.getHealth() / max, 0f, 1f);
        int bw = 110, bh = 5;
        g.fill(x - 1, y - 1, x + bw + 1, y + bh + 1, 0xAA000000);
        g.fill(x, y, x + bw, y + bh, 0xFF2A1212);
        boolean low = hp < 0.3f;
        float pulse = low ? 0.6f + 0.4f * (float) Math.sin(System.currentTimeMillis() * 0.012) : 1f;
        int fill = (int) (bw * hp);
        int red = low ? argb(1f, scale(0xE23B3B, pulse)) : 0xFFD43A32;
        g.fill(x, y, x + fill, y + bh, red);
        g.fill(x, y, x + fill, y + 1, 0x55FFFFFF);
        if (p.getAbsorptionAmount() > 0) {
            int ab = (int) (bw * MathHelper.clamp(p.getAbsorptionAmount() / max, 0f, 1f));
            g.fill(x, y + bh - 1, x + ab, y + bh, 0xFFF2C94C);
        }
        for (int i = 1; i < 5; i++) { // деления
            int sx = x + bw * i / 5;
            g.fill(sx, y, sx + 1, y + bh, 0x66000000);
        }
        TextRenderer tr = mc.textRenderer;
        g.drawText(tr, String.valueOf((int) Math.ceil(p.getHealth())), x, y + bh + 3, 0xFFE8E8E8, true);
        // тонкие полоски еды и воздуха под здоровьем
        int yy = y + bh + 14;
        int food = p.getHungerManager().getFoodLevel();
        g.fill(x, yy, x + 70, yy + 2, 0x88000000);
        g.fill(x, yy, x + 70 * food / 20, yy + 2, food <= 6 ? 0xFFE07A3A : 0xFFC9A66B);
        if (p.isSubmergedInWater() || p.getAir() < p.getMaxAir()) {
            yy += 5;
            g.fill(x, yy, x + 70, yy + 2, 0x88000000);
            g.fill(x, yy, x + 70 * Math.max(0, p.getAir()) / p.getMaxAir(), yy + 2, 0xFF5AB4E8);
        }
        if (p.hasStatusEffect(StatusEffects.POISON) || p.hasStatusEffect(StatusEffects.WITHER)) {
            g.fill(x + bw + 4, y, x + bw + 9, y + bh, 0xFF6BBF3A);
        }
    }

    /** Подсказка под прицелом, когда смотришь на предмет на земле. */
    private static void pickupHint(DrawContext g, MinecraftClient mc, int w, int h) {
        net.minecraft.entity.ItemEntity ie = ItemPickupClient.target;
        if (ie == null) return;
        net.minecraft.item.ItemStack st = ie.getStack();
        net.minecraft.text.Text line = net.minecraft.text.Text.translatable("hud.parkour.pickup",
                st.getName(), st.getCount());
        TextRenderer tr = mc.textRenderer;
        int tw = tr.getWidth(line);
        int x = w / 2 - tw / 2, y = h / 2 + 12;
        g.fill(x - 3, y - 2, x + tw + 3, y + 10, 0x88000000);
        g.drawText(tr, line, x, y, 0xFFFFFFFF, false);
    }

    private static int scale(int rgb, float k) {
        int r = (int) (((rgb >> 16) & 255) * k), gg = (int) (((rgb >> 8) & 255) * k), b = (int) ((rgb & 255) * k);
        return (r << 16) | (gg << 8) | b;
    }

    /** Компас: лента делений с буквами сторон света, метка мировой точки возрождения и расстояние до неё. */
    private static void compass(DrawContext g, MinecraftClient mc, ClientPlayerEntity p, int cx, int y, float td) {
        float yaw = MathHelper.wrapDegrees(MathHelper.lerp(td, p.prevYaw, p.getYaw()));
        int halfW = 130;   // половина ширины ленты; масштаб 2.2 пикселя на градус
        int x0 = cx - halfW, x1 = cx + halfW;
        g.fillGradient(x0, y, x1, y + 14, 0x55000000, 0x00000000);
        TextRenderer tr = mc.textRenderer;
        String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
        // yaw 0 = юг, 90 = запад, 180/-180 = север, -90 = восток
        for (int d = -180; d < 180; d += 15) {
            float rel = MathHelper.wrapDegrees(d - yaw);
            if (Math.abs(rel) > halfW / 2.2f) continue;
            float px = cx + rel * 2.2f;
            float edge = 1f - Math.abs(px - cx) / halfW;
            boolean major = d % 45 == 0;
            int a = (int) (255 * MathHelper.clamp(edge * 1.4f, 0f, 1f));
            int top = y + (major ? 1 : 3);
            g.fill((int) px, top, (int) px + 1, y + 7, (a << 24) | 0xE0E0E0);
            if (major) {
                int idx = Math.floorMod(Math.round(d / 45f), 8);
                String s = names[idx];
                int tw = tr.getWidth(s);
                int col = (a << 24) | (s.equals("N") ? 0xFF6A5A : 0xFFFFFF);
                if (a > 16) g.drawText(tr, s, (int) px - tw / 2, y + 8, col, false);
            }
        }
        // метка спавна
        BlockPos sp = mc.world.getSpawnPos();
        double dx = sp.getX() + 0.5 - p.getX(), dz = sp.getZ() + 0.5 - p.getZ();
        float brg = (float) (MathHelper.atan2(dz, dx) * 57.29578) - 90f;   // направление в системе yaw
        float rel = MathHelper.wrapDegrees(brg - yaw);
        float lim = halfW / 2.2f - 4;
        float px = cx + MathHelper.clamp(rel, -lim, lim) * 2.2f;
        int dist = (int) Math.sqrt(dx * dx + dz * dz);
        int mx = (int) px, my = y + 18;
        g.fill(mx - 2, my, mx + 3, my + 1, 0xFFF2C94C);
        g.fill(mx - 1, my - 1, mx + 2, my + 2, 0xFFF2C94C);
        g.fill(mx, my - 2, mx + 1, my + 3, 0xFFF2C94C);
        String ds = dist + "m";
        g.drawText(tr, ds, mx - tr.getWidth(ds) / 2, my + 5, 0xFFF2C94C, true);
        // указатель по центру
        g.fill(cx - 3, y - 2, cx + 4, y - 1, WHITE);
        g.fill(cx - 2, y - 1, cx + 3, y, WHITE);
        g.fill(cx - 1, y, cx + 2, y + 1, WHITE);
    }

    /** Быстрые слоты слева снизу: девять ячеек, выбранная крупнее и подсвечена, над ней название. */
    private static void slots(DrawContext g, MinecraftClient mc, ClientPlayerEntity p, int x, int y) {
        TextRenderer tr = mc.textRenderer;
        int sel = p.getInventory().selectedSlot;
        int cell = 18, gap = 2;
        int cx = x;
        for (int i = 0; i < 9; i++) {
            ItemStack st = p.getInventory().getStack(i);
            boolean s = i == sel;
            int sw = s ? 28 : cell;
            int top = y + (cell + 6 - sw) / 2 + 3;
            int bg = s ? 0xCC101418 : 0x88101418;
            g.fill(cx, top, cx + sw, top + sw, bg);
            int fr = s ? 0xFFF2F2F2 : 0x44FFFFFF;
            g.fill(cx, top, cx + sw, top + 1, fr);
            g.fill(cx, top + sw - 1, cx + sw, top + sw, fr);
            g.fill(cx, top, cx + 1, top + sw, fr);
            g.fill(cx + sw - 1, top, cx + sw, top + sw, fr);
            if (!st.isEmpty()) {
                float sc = s ? 1.3f : 0.9f;
                g.getMatrices().push();
                g.getMatrices().translate(cx + sw / 2f, top + sw / 2f, 0);
                g.getMatrices().scale(sc, sc, 1);
                g.drawItem(st, -8, -8);
                g.getMatrices().pop();
                if (st.getCount() > 1) {
                    String c = String.valueOf(st.getCount());
                    g.drawText(tr, c, cx + sw - tr.getWidth(c) - 1, top + sw - 8, 0xFFFFFFFF, true);
                }
                if (st.isDamageable() && st.isItemBarVisible()) {
                    int bw = st.getItemBarStep() * (sw - 4) / 13;
                    g.fill(cx + 2, top + sw - 3, cx + sw - 2, top + sw - 2, 0xFF000000);
                    g.fill(cx + 2, top + sw - 3, cx + 2 + bw, top + sw - 2, st.getItemBarColor() | 0xFF000000);
                }
            }
            if (s) {
                ItemStack cur = st;
                if (!cur.isEmpty()) g.drawText(tr, cur.getName(), cx, top - 11, 0xFFFFFFFF, true);
            }
            cx += sw + gap;
        }
    }

    /** Полоса выносливости: голубая, появляется при тратах, при истощении мигает красным. */
    private static void stamina(DrawContext g, int cx, int y, float td) {
        Stamina s = Stamina.I;
        float vis = MathHelper.lerp(td, s.prevVis, s.vis);
        if (vis <= 0.02f) return;
        float v = MathHelper.lerp(td, s.prevValue, s.value) / Stamina.MAX;
        int bw = 120, bh = 3;
        int x = cx - bw / 2;
        g.fill(x - 1, y - 1, x + bw + 1, y + bh + 1, argb(0.55f * vis, 0x000000));
        int base = 0x32C8F0;
        if (s.exhausted) {
            float pulse = 0.5f + 0.5f * (float) Math.sin((s.exhaustTicks + td) * 0.5f);
            base = 0xE03030;
            vis *= 0.7f + 0.3f * pulse;
        }
        // полоса сжимается к центру по мере траты (как в DL2)
        int fill = (int) (bw * v);
        int fx = cx - fill / 2;
        g.fill(fx, y, fx + fill, y + bh, argb(vis, base));
        g.fill(fx, y, fx + fill, y + 1, argb(vis * 0.5f, 0xFFFFFF));
    }
}
