package dev.parkour.client;

/**
 * Поза персонажа в главном меню: стоит на крыше, дышит, переносит вес и осматривается.
 * Голова ведёт взгляд, торс чуть запаздывает и доворачивается следом, ноги остаются на месте.
 * Все углы в радианах, считаются от времени, без накопления состояния.
 */
final class IdlePose {
    /** Куда смотрит: {поворот головы, наклон головы (минус = вверх), сколько держит взгляд, сек}. */
    private static final float[][] LOOK = {
            {0.00f, 0.00f, 2.0f},   // прямо, на город
            {-0.55f, -0.04f, 2.6f}, // налево
            {-0.22f, -0.34f, 1.7f}, // вверх: небо, птицы
            {0.10f, -0.10f, 0.8f},  // быстрый взгляд вперёд
            {0.52f, 0.02f, 2.4f},   // направо
            {0.18f, 0.22f, 1.5f},   // вниз, на улицу
            {-0.32f, -0.06f, 3.0f}, // снова налево, долго
    };
    private static final float MOVE = 1.15f;   // длительность поворота головы
    private static final float TORSO_LAG = 0.45f;
    private static final float TORSO_FOLLOW = 0.42f;
    private static final float CYCLE;

    static {
        float sum = 0;
        for (float[] k : LOOK) sum += k[2] + MOVE;
        CYCLE = sum;
    }

    float headYaw, headPitch, torsoYaw;
    /** -1..1, вдох и выдох. */
    float breath;
    /** -1..1, перенос веса с ноги на ногу. */
    float sway;
    /** 0..1, насколько сейчас дует ветер. */
    float gust;

    void update(double t, float gust) {
        float[] look = lookAt(t);
        float[] lag = lookAt(t - TORSO_LAG);
        breath = (float) Math.sin(t * 1.7);
        sway = (float) Math.sin(t * 0.45);
        this.gust = gust;
        // мелкая «живость», чтобы взгляд не замирал мёртво
        headYaw = look[0] + 0.02f * (float) Math.sin(t * 1.3) + 0.012f * (float) Math.sin(t * 2.9 + 1.0);
        headPitch = look[1] + 0.015f * breath;
        torsoYaw = lag[0] * TORSO_FOLLOW + 0.01f * (float) Math.sin(t * 0.7);
    }

    /** Направление взгляда {yaw, pitch} в момент t по циклическому расписанию. */
    static float[] lookAt(double t) {
        float c = (float) (((t % CYCLE) + CYCLE) % CYCLE);
        for (int i = 0; i < LOOK.length; i++) {
            float[] a = LOOK[i], b = LOOK[(i + 1) % LOOK.length];
            if (c < a[2]) return new float[]{a[0], a[1]};
            c -= a[2];
            if (c < MOVE) {
                float k = MenuMath.smoother(c / MOVE);
                return new float[]{a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k};
            }
            c -= MOVE;
        }
        return new float[]{LOOK[0][0], LOOK[0][1]};
    }

    static float cycleSeconds() {
        return CYCLE;
    }
}
