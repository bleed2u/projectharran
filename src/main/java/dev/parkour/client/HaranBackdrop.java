package dev.parkour.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Живой фон главного меню: закатный город из PNG-слоёв (tools/gen_menu_art.py) плюс анимация поверх.
 * Что движется: слои города слегка плывут и реагируют на мышь (параллакс), облака и туман дрейфуют,
 * время от времени налетают порывы ветра (всё ускоряется, ткань и трава клонятся),
 * мерцают окна, пролетают птицы (одиночки и стаи), летит пыль и листья.
 *
 * Все размеры считаются в «координатах сцены» 960x540 и масштабируются под экран.
 * Рисуем через матрицу, а не через целые координаты, поэтому движение плавное, без рывков по пикселям GUI.
 */
final class HaranBackdrop {
    private static final int SCENE_W = 960, SCENE_H = 540, CITY_W = 1024, CITY_PAD = 32;
    private static final float SUN_X = 610, SUN_Y = 135;

    private static Identifier tex(String name) {
        return new Identifier("parkour", "textures/gui/menu/" + name + ".png");
    }

    private static final Identifier SKY = tex("sky"), SUN_GLOW = tex("sun_glow"),
            CLOUDS_FAR = tex("clouds_far"), CLOUDS_NEAR = tex("clouds_near"), FOG = tex("fog"),
            CITY0 = tex("city0"), CITY1 = tex("city1"), CITY2 = tex("city2"), CITY3 = tex("city3"),
            WIN2A = tex("city2_wina"), WIN2B = tex("city2_winb"),
            WIN3A = tex("city3_wina"), WIN3B = tex("city3_winb"),
            TOWER = tex("tower_left"), ROOF = tex("roof"), SHADE = tex("shade_left");

    // Кадры птицы: ряды пикселей, 'X' - тело/крыло. Центр - в середине верхнего ряда тела.
    private static final String[][] BIRD = {
            {"X.........X", "XX.......XX", ".XXX...XXX.", "...XXXXX...", ".....X....."},  // крылья вверх
            {"XXX.....XXX", "..XXXXXXX..", "....XXX...."},                                // середина
            {".....X.....", "...XXXXX...", ".XXX...XXX.", "XX.......XX", "X.........X"},  // крылья вниз
            {"XXXXXXXXXXX", "...XXXXX...", ".....X....."},                               // планирует
    };
    private static final int[] FLAP = {0, 1, 2, 1};
    private static final int[][][] FRAMES = buildFrames();

    private static int[][][] buildFrames() {
        int[][][] out = new int[BIRD.length][][];
        for (int f = 0; f < BIRD.length; f++) {
            List<int[]> runs = new ArrayList<>();
            for (int y = 0; y < BIRD[f].length; y++) {
                String row = BIRD[f][y];
                int x = 0;
                while (x < row.length()) {
                    if (row.charAt(x) != 'X') {
                        x++;
                        continue;
                    }
                    int x0 = x;
                    while (x < row.length() && row.charAt(x) == 'X') x++;
                    runs.add(new int[]{x0 - 5, y - 2, x - x0}); // {x, y, ширина}, центр по x = 5
                }
            }
            out[f] = runs.toArray(new int[0][]);
        }
        return out;
    }

    // ---- состояние анимации
    private final Random rnd = new Random();
    private long lastNano;
    private double clock;
    private float gust, wind = 1f;
    private float parallax;           // сглаженное положение мыши, -0.5..0.5
    private float cloudFar, cloudNear, fogA, fogB, fogC;
    private final Flock[] flocks = new Flock[5];
    private static final int DUST = 56;
    private final float[] dx = new float[DUST], dy = new float[DUST], dv = new float[DUST],
            ds = new float[DUST], dp = new float[DUST];
    private final int[] dk = new int[DUST];
    private final float[][] tufts;    // x, y, высота, фаза травинки
    private boolean seeded;

    HaranBackdrop() {
        Random r = new Random(3);
        tufts = new float[30][];
        for (int i = 0; i < tufts.length; i++) {
            tufts[i] = new float[]{96 + r.nextFloat() * 520, 47 + r.nextFloat() * 17, 5 + r.nextInt(6), r.nextFloat() * 6.28f};
        }
        for (int i = 0; i < flocks.length; i++) flocks[i] = new Flock();
    }

    /** Секунды с открытия меню. Нужны и персонажу, чтобы всё шло в одном ритме. */
    double time() {
        return clock;
    }

    float gust() {
        return gust;
    }

    // ------------------------------------------------------------------ кадр
    void render(DrawContext g, int w, int h, int mouseX, boolean customBg, Identifier customTexture) {
        advance(w, h, mouseX);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float s = Math.max(h / (float) SCENE_H, w / (float) SCENE_W);       // «cover»: заполняем экран целиком
        float ox = (w - SCENE_W * s) / 2f, oy = (h - SCENE_H * s) / 2f;
        float extra = Math.max(0f, (w / s - SCENE_W) / 2f);                  // сколько сцены видно за краями
        float sh = h / (float) SCENE_H;                                      // масштаб «по высоте» для башни и крыши

        if (customBg) {
            tile(g, customTexture, w, h, 0, 0, 1f, 1f, 1f);
            drawBirds(g, ox, oy, s, false);
            drawBirds(g, ox, oy, s, true);
        } else {
            tile(g, SKY, SCENE_W, SCENE_H, ox, oy, s, s, 1f);
            sun(g, ox, oy, s);
            scroll(g, CLOUDS_FAR, 264, cloudFar, ox, oy, s, extra, 1f);
            scroll(g, CLOUDS_NEAR, 264, cloudNear, ox, oy + 10 * s, s, extra, 1f);
            drawBirds(g, ox, oy, s, false);                                  // дальние птицы - за городом
            city(g, CITY0, ox, oy, s, 1.0f, 0f);
            city(g, CITY1, ox, oy, s, 2.0f, 1.3f);
            scroll(g, FOG, 200, fogA, ox, oy + 235 * s, s, extra, 0.5f * (0.85f + 0.15f * (float) Math.sin(clock * 0.2)));
            city(g, CITY2, ox, oy, s, 3.5f, 2.1f);
            windows(g, WIN2A, ox, oy, s, 3.5f, 2.1f, 1f);
            windows(g, WIN2B, ox, oy, s, 3.5f, 2.1f, 2f);
            scroll(g, FOG, 200, fogB, ox, oy + 300 * s, s, extra, 0.55f * (0.85f + 0.15f * (float) Math.sin(clock * 0.27 + 1)));
            city(g, CITY3, ox, oy, s, 6.0f, 3.4f);
            windows(g, WIN3A, ox, oy, s, 6.0f, 3.4f, 3f);
            windows(g, WIN3B, ox, oy, s, 6.0f, 3.4f, 4f);
            scroll(g, FOG, 200, fogC, ox, oy + 365 * s, s, extra, 0.42f * (0.85f + 0.15f * (float) Math.sin(clock * 0.31 + 2)));
            drawBirds(g, ox, oy, s, true);                                   // ближние - поверх города
            tile(g, TOWER, 224, SCENE_H, 0, 0, sh, sh, 1f);
            cloth(g, 6 * sh, 104 * sh, sh, 28, 70, 1.3f);                    // красная ткань на башне (левее логотипа)
            cloth(g, 40 * sh, 462 * sh, sh, 50, 70, 4.1f);
        }

        // тень слева под меню, чтобы пункты читались на любом фоне
        tile(g, SHADE, 160, 4, 0, 0, w * 0.45f / 160f, h / 4f, 1f);

        float rx = w - 640 * sh, ry = h - 120 * sh;
        tile(g, ROOF, 640, 120, rx, ry, sh, sh, 1f);
        grass(g, rx, ry, sh);
        cloth(g, rx + 250 * sh, ry + 50 * sh, sh, 34, 46, 2.7f);            // ткань на краю крыши
        dust(g, ox, oy, s, extra);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private void advance(int w, int h, int mouseX) {
        long now = System.nanoTime();
        float dt = lastNano == 0 ? 0f : MenuMath.clamp((now - lastNano) / 1e9f, 0f, 0.1f);
        lastNano = now;
        clock += dt;
        gust = MenuMath.gust(clock);
        wind = MenuMath.windSpeed(gust);
        float target = w > 0 ? mouseX / (float) w - 0.5f : 0f;
        parallax += (target - parallax) * Math.min(1f, dt * 2.5f);
        cloudFar += 4f * wind * dt;
        cloudNear += 9f * wind * dt;
        fogA += 5f * wind * dt;
        fogB += 9f * wind * dt;
        fogC += 14f * wind * dt;

        float s = Math.max(h / (float) SCENE_H, w / (float) SCENE_W);
        float extra = Math.max(0f, (w / s - SCENE_W) / 2f);
        float left = -extra - 40, right = SCENE_W + extra + 40;
        if (!seeded) {
            seeded = true;
            for (Flock f : flocks) f.respawn(left, right, true);
            for (int i = 0; i < DUST; i++) {
                dx[i] = left + rnd.nextFloat() * (right - left);
                resetDust(i);
            }
        }
        for (Flock f : flocks) f.update(dt, left, right);
        for (int i = 0; i < DUST; i++) {
            dx[i] += dv[i] * wind * dt;
            dy[i] += (float) Math.sin(clock * 1.3 + dp[i]) * 9f * dt + 2f * dt;
            if (dx[i] > right + 20 || dy[i] > SCENE_H) {
                dx[i] = left - 20 - rnd.nextFloat() * 60;
                resetDust(i);
            }
        }
    }

    private void resetDust(int i) {
        dy[i] = 30 + rnd.nextFloat() * 460;
        dv[i] = 35 + rnd.nextFloat() * 85;
        ds[i] = 1f + rnd.nextFloat() * 1.6f;
        dp[i] = rnd.nextFloat() * 6.28f;
        float r = rnd.nextFloat();
        dk[i] = r < 0.72f ? 0 : r < 0.88f ? 1 : 2;     // пыль, зелёный лист, бурый лист
    }

    // ------------------------------------------------------------------ слои
    private void sun(DrawContext g, float ox, float oy, float s) {
        float pulse = 0.5f + 0.5f * (float) Math.sin(clock * 0.6);
        float cx = ox + SUN_X * s, cy = oy + SUN_Y * s, r = 256f * s * (1f + 0.05f * pulse);
        tile(g, SUN_GLOW, 512, 512, cx - r, cy - r, r / 256f, r / 256f, 0.55f + 0.25f * pulse);
        float half = 20f * s;
        rect(g, cx - half, cy - half, half * 2, half * 2, 0xFFFFE9B8);
        rect(g, cx - half * 0.7f, cy - half * 0.7f, half * 1.4f, half * 1.4f, 0xFFFFFBEA);
    }

    private void city(DrawContext g, Identifier id, float ox, float oy, float s, float amp, float phase) {
        tile(g, id, CITY_W, SCENE_H, ox + (drift(amp, phase) - CITY_PAD) * s, oy, s, s, 1f);
    }

    private void windows(DrawContext g, Identifier id, float ox, float oy, float s, float amp, float phase, float seed) {
        tile(g, id, CITY_W, SCENE_H, ox + (drift(amp, phase) - CITY_PAD) * s, oy, s, s, MenuMath.flicker(clock, seed));
    }

    /** Лёгкое покачивание слоя + смещение от мыши: чем ближе слой, тем сильнее. */
    private float drift(float amp, float phase) {
        return (float) Math.sin(clock * 0.16 + phase) * amp - parallax * amp * 3f;
    }

    /** Бесконечно прокручиваемая полоса (облака, туман). */
    private void scroll(DrawContext g, Identifier id, int th, float pos, float ox, float oy, float s, float extra, float alpha) {
        float base = -(pos % SCENE_W);
        for (int k = -1; k <= 2; k++) {
            float x = base + k * SCENE_W;
            if (x + SCENE_W < -extra || x > SCENE_W + extra) continue;
            tile(g, id, SCENE_W, th, ox + x * s, oy, s, s, alpha);
        }
    }

    // ----------------------------------------------------------------- птицы
    private final class Flock {
        float x, y, speed, size, rate, phase, bobAmp, bobSpd, wait;
        int dir, n;
        boolean near;
        final float[] offX = new float[4], offY = new float[4], offPh = new float[4];

        void respawn(float left, float right, boolean initial) {
            near = rnd.nextFloat() < 0.4f;
            size = near ? 2.6f + rnd.nextFloat() : 1.3f + rnd.nextFloat() * 0.7f;
            speed = near ? 50 + rnd.nextFloat() * 30 : 22 + rnd.nextFloat() * 16;
            dir = rnd.nextFloat() < 0.65f ? 1 : -1;                         // чаще по ветру
            y = near ? 40 + rnd.nextFloat() * 150 : 60 + rnd.nextFloat() * 170;
            n = 1 + rnd.nextInt(4);
            rate = 4.5f + rnd.nextFloat() * 2.5f;
            phase = rnd.nextFloat() * 6.28f;
            bobAmp = 2 + rnd.nextFloat() * 4;
            bobSpd = 0.6f + rnd.nextFloat() * 0.8f;
            for (int k = 0; k < n; k++) {                                   // клин: ведущий + пары позади
                int row = (k + 1) / 2;
                float side = (k % 2 == 1) ? 1 : -1;
                offX[k] = k == 0 ? 0 : -dir * size * 8.5f * row;
                offY[k] = k == 0 ? 0 : side * size * 4.5f * row;
                offPh[k] = rnd.nextFloat() * 6.28f;
            }
            if (initial) {
                x = left + rnd.nextFloat() * (right - left);
                wait = 0;
            } else {
                x = dir > 0 ? left - 70 : right + 70;
                wait = rnd.nextFloat() * 9f;
            }
        }

        void update(float dt, float left, float right) {
            if (wait > 0) {
                wait -= dt;
                return;
            }
            x += dir * speed * (dir > 0 ? wind : 1f + 0.15f * (wind - 1f)) * dt;
            if ((dir > 0 && x > right + 90) || (dir < 0 && x < left - 90)) respawn(left, right, false);
        }
    }

    private void drawBirds(DrawContext g, float ox, float oy, float s, boolean near) {
        int color = near ? 0xFF14171C : 0xCC222831;
        for (Flock f : flocks) {
            if (f.near != near || f.wait > 0) continue;
            for (int k = 0; k < f.n; k++) {
                float bob = (float) Math.sin(clock * f.bobSpd + f.phase + f.offPh[k]) * f.bobAmp;
                float cx = ox + (f.x + f.offX[k]) * s;
                float cy = oy + (f.y + f.offY[k] + bob) * s;
                boolean glide = Math.sin(clock * 0.35 + f.phase * 2 + f.offPh[k]) > 0.6;
                int frame = glide ? 3 : FLAP[(int) Math.floor(clock * f.rate + f.offPh[k]) & 3];
                MatrixStack m = g.getMatrices();
                m.push();
                m.translate(cx, cy, 0f);
                m.scale(f.size * s, f.size * s, 1f);
                for (int[] run : FRAMES[frame]) g.fill(run[0], run[1], run[0] + run[2], run[1] + 1, color);
                m.pop();
            }
        }
    }

    // ------------------------------------------------------- ветер: пыль и листья
    private void dust(DrawContext g, float ox, float oy, float s, float extra) {
        float stretch = 1f + (wind - 0.8f) * 1.1f;                          // в порыве частицы вытягиваются в штрихи
        for (int i = 0; i < DUST; i++) {
            int color = dk[i] == 0 ? 0x88FFF1D2 : dk[i] == 1 ? 0xCC7B8E3C : 0xCC8E6B3A;
            float size = dk[i] == 0 ? ds[i] : ds[i] * 1.6f;
            rect(g, ox + dx[i] * s, oy + dy[i] * s, size * stretch * s, size * 0.8f * s, color);
        }
    }

    // ----------------------------------------------------------- ткань и трава
    /** Ткань, подвешенная за верхний край: низ полощется по ветру. (ax, ay) - левый верхний угол в пикселях GUI. */
    private void cloth(DrawContext g, float ax, float ay, float s, int w, int h, float seed) {
        int step = 3, rows = h / step;
        for (int j = 0; j < rows; j++) {
            float t = j / (float) (rows - 1);
            float lean = wind * 1.6f * t * t;                                // ветер сдувает вправо
            float wave = (float) Math.sin(clock * 2.6 + j * 0.3 + seed) * (0.7f + 0.9f * wind) * t;
            float x = ax + (lean + wave) * s;
            float width = w * (1f - 0.22f * t) - (((j * 7 + (int) (seed * 10)) % 5 == 0) ? 2 : 0);
            float shade = 0.74f + 0.26f * (float) Math.sin(j * 0.85 + clock * 2.2 + seed);
            int c = 0xFF000000 | (int) (158 * shade) << 16 | (int) (30 * shade) << 8 | (int) (36 * shade);
            rect(g, x, ay + j * step * s, width * s, step * s, c);
            rect(g, x + width * 0.34f * s, ay + j * step * s, 1.5f * s, step * s, 0x55000000); // складка
        }
    }

    private void grass(DrawContext g, float rx, float ry, float s) {
        for (float[] t : tufts) {
            for (int b = 0; b < 3; b++) {
                float x = rx + (t[0] + b * 2f - 2f) * s, y = ry + t[1] * s;
                float h = t[2] - b;
                float bend = (0.6f + wind * 1.4f) * (0.8f + 0.35f * (float) Math.sin(clock * 3.0 + t[3] + b));
                int c = b == 0 ? 0xFF8A9A3E : b == 1 ? 0xFFB0AE52 : 0xFF6A7C32;
                rect(g, x, y - h * 0.5f * s, 1f * s, h * 0.5f * s, c);                      // нижняя половина стоит прямо
                rect(g, x + bend * 0.5f * s, y - h * s, 1f * s, h * 0.5f * s + 0.5f * s, c); // верхняя клонится по ветру
            }
        }
    }

    // ------------------------------------------------------------- примитивы
    private void tile(DrawContext g, Identifier id, int tw, int th, float x, float y, float sx, float sy, float alpha) {
        MatrixStack m = g.getMatrices();
        m.push();
        m.translate(x, y, 0f);
        m.scale(sx, sy, 1f);
        // Блендинг включаем каждый раз: после любого g.fill() Minecraft сам его выключает,
        // а drawTexture в 1.20.1 обратно не включает - полупрозрачные слои стали бы сплошными.
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        g.drawTexture(id, 0, 0, 0, 0, tw, th, tw, th);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        m.pop();
    }

    private void rect(DrawContext g, float x, float y, float w, float h, int argb) {
        MatrixStack m = g.getMatrices();
        m.push();
        m.translate(x, y, 0f);
        m.scale(w, h, 1f);
        g.fill(0, 0, 1, 1, argb);
        m.pop();
    }
}
