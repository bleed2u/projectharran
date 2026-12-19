package dev.parkour.client;

import dev.parkour.melee.MeleeProfile;

/**
 * Позы руки и оружия для каждого состояния боя, плюс качание камеры.
 * Всё чистая математика (без Minecraft), поэтому позы можно править и проверять отдельно.
 *
 * Координаты кисти, как в FirstPersonArms: x вправо, y вверх, z назад (вперёд = минус), в блоках.
 * Оружие: клинок смотрит вверх (+Y). pitch меньше нуля клонит его вперёд, roll больше нуля - влево.
 * Углы в градусах.
 */
public final class MeleeAnim {
    private MeleeAnim() {
    }

    public static final class Pose {
        public float hx, hy, hz;          // кисть
        public float pitch, roll, yaw;    // оружие
        public float camRoll, camPitch;   // качание камеры (pitch больше нуля опускает взгляд)
        public boolean weaponVisible = true;
        public float rate = 18;           // как быстро рисуемая поза догоняет расчётную

        public Pose set(float hx, float hy, float hz, float pitch, float roll, float yaw) {
            this.hx = hx; this.hy = hy; this.hz = hz;
            this.pitch = pitch; this.roll = roll; this.yaw = yaw;
            return this;
        }

        public Pose copyFrom(Pose o) {
            set(o.hx, o.hy, o.hz, o.pitch, o.roll, o.yaw);
            camRoll = o.camRoll; camPitch = o.camPitch; weaponVisible = o.weaponVisible; rate = o.rate;
            return this;
        }

        /** this = this + (o - this) * k по всем числам позы. */
        public void approach(Pose o, float k) {
            hx += (o.hx - hx) * k; hy += (o.hy - hy) * k; hz += (o.hz - hz) * k;
            pitch += (o.pitch - pitch) * k; roll += (o.roll - roll) * k; yaw += (o.yaw - yaw) * k;
            weaponVisible = o.weaponVisible;
        }
    }

    // ----------------------------------------------------------------- опорные позы {x, y, z, pitch, roll, yaw}
    private static final float[] IDLE_SLASH = {0.42f, -0.47f, -0.62f, -22f, 12f, 0f};
    private static final float[] IDLE_SMASH = {0.44f, -0.45f, -0.58f, -14f, 8f, 0f};

    private static final float[] BLOCK_SLASH = {0.04f, -0.26f, -0.62f, -10f, 64f, 0f};
    private static final float[] BLOCK_SMASH = {0.02f, -0.24f, -0.60f, -4f, 74f, 0f};
    private static final float[] SHOVE_THRUST = {0.10f, -0.22f, -1.00f, -8f, 84f, 0f};

    // Варианты лёгкого удара, серия идёт по кругу: {замах, конец удара}. Поза {x, y, z, pitch, roll, yaw}.
    // Мачете: 0 справа налево, 1 слева направо (бэкхенд), 2 косой рубящий сверху справа вниз налево, 3 выпад вперёд
    private static final float[][][] SLASH_VAR = {
            {{0.64f, -0.40f, -0.48f, -35f, -62f, 0f}, {-0.14f, -0.46f, -0.84f, -60f, 78f, 0f}},
            {{-0.12f, -0.40f, -0.52f, -35f, 70f, 0f}, {0.74f, -0.50f, -0.82f, -60f, -76f, 0f}},
            {{0.62f, 0.06f, -0.34f, -18f, -48f, 0f}, {-0.06f, -0.62f, -0.88f, -70f, 52f, 0f}},
            {{0.30f, -0.34f, -0.18f, -78f, -8f, 0f}, {0.10f, -0.30f, -1.08f, -84f, 0f, 0f}},
    };
    // Бита: 0 сверху вниз, 1 горизонтально справа налево, 2 горизонтально слева направо, 3 косой удар сверху справа
    // В горизонтальных битa лежит почти плашмя (roll около 100) и поворачивается yaw'ом вокруг вертикали.
    private static final float[][][] SMASH_VAR = {
            {{0.54f, -0.10f, -0.38f, 20f, -16f, 0f}, {0.22f, -0.62f, -0.96f, -105f, 6f, 0f}},
            {{0.62f, -0.20f, -0.28f, 0f, -100f, -40f}, {-0.22f, -0.34f, -0.82f, 0f, -100f, 150f}},
            {{-0.22f, -0.22f, -0.40f, 0f, 100f, 40f}, {0.60f, -0.34f, -0.80f, 0f, 100f, -150f}},
            {{0.58f, 0.00f, -0.34f, 15f, -35f, 0f}, {-0.05f, -0.62f, -0.92f, -95f, 40f, 0f}},
    };
    /** Куда качнуть камеру в ударе (знак roll) и сила наклона вперёд, по вариантам. */
    private static final float[] SLASH_SIDE = {1f, -1f, 1f, 0f}, SLASH_DIP = {3.6f, 3.6f, 4.4f, 5.0f};
    private static final float[] SMASH_SIDE = {0.4f, 1.4f, -1.4f, 1f}, SMASH_DIP = {5.2f, 2.2f, 2.2f, 4.8f};

    // замах на полном заряде и конец сильного удара
    private static final float[] SLASH_WIND = {0.76f, -0.18f, -0.22f, -22f, -94f, 0f};
    private static final float[] SLASH_HEAVY = {-0.40f, -0.52f, -0.90f, -62f, 108f, 0f};
    private static final float[] SMASH_WIND = {0.60f, 0.02f, -0.32f, 12f, -30f, 0f};
    private static final float[] SMASH_HEAVY = {0.18f, -0.72f, -1.06f, -118f, 4f, 0f};

    // бросок
    private static final float[] THROW_WIND = {0.62f, -0.05f, -0.12f, 50f, -20f, 0f};
    private static final float[] THROW_FLING = {0.16f, -0.20f, -1.00f, -95f, 0f, 0f};
    private static final float[] THROW_LOW = {0.46f, -0.80f, -0.50f, -30f, 5f, 0f};

    // ------------------------------------------------------------------- вспомогательное
    static float clamp01(float v) {
        return v < 0 ? 0 : Math.min(v, 1);
    }

    static float seg(float t, float a, float b) {
        return clamp01((t - a) / (b - a));
    }

    static float ease(float t) {
        return t * t * (3 - 2 * t);
    }

    static float easeOut(float t) {
        float u = 1 - t;
        return 1 - u * u * u;
    }

    private static void mix(Pose o, float[] to, float k) {
        o.hx += (to[0] - o.hx) * k; o.hy += (to[1] - o.hy) * k; o.hz += (to[2] - o.hz) * k;
        o.pitch += (to[3] - o.pitch) * k; o.roll += (to[4] - o.roll) * k; o.yaw += (to[5] - o.yaw) * k;
    }

    private static Pose from(Pose o, float[] p) {
        return o.set(p[0], p[1], p[2], p[3], p[4], p[5]);
    }

    // ---------------------------------------------------------------------------- расчёт
    /**
     * @param time секунды с запуска, для лёгкого дыхания руки
     * @param partial доля тика 0..1 для плавности между тиками
     */
    public static void compute(Pose o, MeleeProfile pr, MeleeMachine m, float partial, double time) {
        boolean slash = pr.style == MeleeProfile.Style.SLASH;
        float[] idle = slash ? IDLE_SLASH : IDLE_SMASH;
        float t = m.ticks + partial;
        o.camRoll = 0;
        o.camPitch = 0;
        o.weaponVisible = true;
        o.rate = 18;
        from(o, idle);

        switch (m.state) {
            case IDLE -> {
                o.hy += 0.012f * (float) Math.sin(time * 1.7);
                o.hx += 0.006f * (float) Math.sin(time * 0.9);
                o.roll += 0.8f * (float) Math.sin(time * 1.3);
                o.rate = 14;
            }
            case CHARGE -> {
                float c = clamp01((m.chargeTicks + partial) / pr.chargeFull);
                // даже у короткого клика рука чуть отводится: видно, что удар готовится
                float w = ease(seg(t, 0, 6)) * (0.5f + 0.5f * c);
                mix(o, slash ? SLASH_WIND : SMASH_WIND, w);
                if (c >= 1) { // полный заряд: оружие подрагивает
                    o.hy += 0.012f * (float) Math.sin(time * 38);
                    o.roll += 1.4f * (float) Math.sin(time * 33);
                    o.camPitch += 0.25f * (float) Math.sin(time * 28);
                }
                o.camRoll = -2.4f * w;
                o.camPitch += -0.9f * w;
                o.rate = 16;
            }
            case LIGHT -> light(o, pr, m, t, slash);
            case HEAVY -> heavy(o, pr, m, t, slash);
            case BLOCK -> {
                float k = ease(seg(t, 0, 4));
                mix(o, slash ? BLOCK_SLASH : BLOCK_SMASH, k);
                o.hx += 0.008f * (float) Math.sin(time * 1.4) * k;
                o.camRoll = 1.4f * k;
                o.camPitch = 0.8f * k;
                o.rate = 20;
            }
            case SHOVE -> shove(o, slash, t);
            case THROW -> thrown(o, slash, t);
        }
    }

    private static void light(Pose o, MeleeProfile pr, MeleeMachine m, float t, boolean slash) {
        float p = t / pr.lightTicks;
        float wind = ease(seg(p, 0, 0.22f));
        float strike = easeOut(seg(p, 0.22f, 0.55f));
        float back = ease(seg(p, 0.6f, 1f));
        int v = Math.floorMod(m.combo, MeleeMachine.COMBO);
        float[][] var = (slash ? SLASH_VAR : SMASH_VAR)[v];
        float[] a = var[0], b = var[1];
        float side = (slash ? SLASH_SIDE : SMASH_SIDE)[v];
        float dip = (slash ? SLASH_DIP : SMASH_DIP)[v];
        mix(o, a, wind);
        mix(o, b, strike);
        mix(o, slash ? IDLE_SLASH : IDLE_SMASH, back);
        float fade = 1 - back;
        o.camRoll = (-2.2f * wind + 5.6f * strike) * fade * side;
        o.camPitch = (-0.8f * wind + dip * strike) * fade;
        o.rate = 34;
    }

    private static void heavy(Pose o, MeleeProfile pr, MeleeMachine m, float t, boolean slash) {
        float p = t / pr.heavyTicks;
        float c = m.charge;
        float[] wind = slash ? SLASH_WIND : SMASH_WIND;
        float[] end = slash ? SLASH_HEAVY : SMASH_HEAVY;
        float pull = ease(seg(p, 0, 0.18f));      // последний рывок назад перед ударом
        float strike = easeOut(seg(p, 0.18f, 0.5f));
        float back = ease(seg(p, 0.55f, 1f));
        mix(o, wind, 0.55f + 0.45f * c);
        o.hx += 0.05f * pull;
        mix(o, end, strike);
        mix(o, slash ? IDLE_SLASH : IDLE_SMASH, back);
        float fade = 1 - back;
        float power = 0.6f + 0.4f * c;
        o.camRoll = (-2.4f * (1 - strike) + 7f * strike * power) * fade;
        o.camPitch = (-1f * (1 - strike) + 6.5f * strike * power) * fade;
        o.rate = 36;
    }

    private static void shove(Pose o, boolean slash, float t) {
        float p = t / MeleeProfile.SHOVE_TICKS;
        mix(o, slash ? BLOCK_SLASH : BLOCK_SMASH, 1);
        float out = easeOut(seg(p, 0, 0.3f));
        float back = ease(seg(p, 0.55f, 1f));
        mix(o, SHOVE_THRUST, out * (1 - back));
        o.camPitch = 3.2f * (float) Math.sin(clamp01(p / 0.7f) * Math.PI);
        o.camRoll = 0.6f * out * (1 - back);
        o.rate = 34;
    }

    private static void thrown(Pose o, boolean slash, float t) {
        float p = t / MeleeProfile.THROW_TICKS;
        float wind = ease(seg(p, 0, 0.45f));
        float fling = easeOut(seg(p, 0.45f, 0.7f));
        float low = ease(seg(p, 0.72f, 1f));
        mix(o, THROW_WIND, wind);
        mix(o, THROW_FLING, fling);
        mix(o, THROW_LOW, low);
        o.weaponVisible = t < MeleeProfile.THROW_RELEASE;
        o.camPitch = -1.4f * wind * (1 - fling) + 3.0f * fling * (1 - low);
        o.camRoll = -1.2f * wind * (1 - fling);
        o.rate = 30;
    }
}
