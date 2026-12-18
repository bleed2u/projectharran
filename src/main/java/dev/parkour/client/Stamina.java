package dev.parkour.client;

/**
 * Выносливость в стиле Dying Light 2. Тратится только на удары оружием, восстанавливается после паузы.
 * Когда падает до нуля, игрок «выдохся»: не может бить и бегать, пока не отдышится до порога RECOVER.
 * Класс не зависит от Minecraft, чтобы его можно было проверять обычным javac.
 */
public final class Stamina {
    public static final Stamina I = new Stamina();

    public static final float MAX = 100f;
    /** Сколько нужно набрать после полного истощения, чтобы снова бить и бегать. */
    public static final float RECOVER = 30f;
    /** Пауза после траты до начала восстановления, тики. */
    public static final int DELAY = 24;
    public static final float REGEN = 1.0f;
    /** Сколько тиков полоса остаётся видна после последней траты. */
    public static final int SHOW_TICKS = 20;

    public static final float COST_LIGHT = 10f, COST_SHOVE = 8f, COST_THROW = 14f, COST_LEAP = 15f, DRAIN_BOOST = 0.5f;

    public float value = MAX, prevValue = MAX;
    public boolean exhausted;
    /** 0..1: видимость полосы. */
    public float vis, prevVis;
    /** Растёт, пока игрок выдохся: для пульсации затемнения. */
    public int exhaustTicks;
    private int idle = 1000;

    public static float costHeavy(float charge) {
        return 12f + 18f * charge;
    }

    public void reset() {
        value = prevValue = MAX;
        exhausted = false;
        vis = prevVis = 0;
        exhaustTicks = 0;
        idle = 1000;
    }

    public boolean canAct() {
        return !exhausted && value > 0f;
    }

    public void spend(float amount) {
        value = Math.max(0f, value - amount);
        idle = 0;
        if (value <= 0.01f) exhausted = true;
    }

    /** Постоянный расход (ускорение), в отличие от разового spend. */
    public void drain(float amount) {
        spend(amount);
    }

    public void tick() {
        prevValue = value;
        prevVis = vis;
        if (idle < 1000) idle++;
        if (idle >= DELAY) value = Math.min(MAX, value + REGEN);
        if (exhausted && value >= RECOVER) exhausted = false;
        exhaustTicks = exhausted ? exhaustTicks + 1 : 0;
        boolean show = value < MAX - 0.5f || idle < SHOW_TICKS || exhausted;
        vis += ((show ? 1f : 0f) - vis) * (show ? 0.45f : 0.07f);
        if (vis < 0.01f) vis = 0f;
    }

    /** Сила затемнения по краям экрана 0..1: сильная при истощении, лёгкая при малом запасе. */
    public float vignette(float td) {
        float v = prevValue + (value - prevValue) * td;
        if (exhausted) {
            float pulse = 0.5f + 0.5f * (float) Math.sin((exhaustTicks + td) * 0.35f);
            float fade = Math.min(1f, exhaustTicks / 4f);
            return fade * (0.78f + 0.22f * pulse);
        }
        float low = Math.max(0f, (25f - v) / 25f);
        return low * 0.35f;
    }
}
