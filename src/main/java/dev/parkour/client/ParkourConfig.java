package dev.parkour.client;

/** Все числа для настройки ощущений. Скорости в блоках за тик (x20 = блоков в секунду). */
public final class ParkourConfig {
    public static final double WALK_SPEED = 0.13;
    public static final double RUN_SPEED = 0.29;
    public static final double ACCEL = 0.022;      // разгон
    public static final double BRAKE = 0.035;      // торможение
    public static final double AIR_CONTROL = 0.008;
    public static final double MAX_SPEED = 0.6;

    public static final double SLIDE_MIN_SPEED = 0.18;
    public static final double SLIDE_BOOST = 0.44;
    public static final double SLIDE_FRICTION = 0.955;
    public static final int SLIDE_MAX_TICKS = 28;

    public static final double CLIMB_SPEED = 0.26;
    public static final int CLIMB_TICKS = 14;
    public static final double SHIMMY_SPEED = 0.07;
    public static final int WALLRUN_TICKS = 32;

    public static final int ROLL_WINDOW = 8;       // тайминг в тиках (0.4 с)
    public static final int ROLL_TICKS = 12;
    public static final boolean ROLL_CAMERA_SPIN = true; // false, если укачивает
    // направление сгиба: поменяйте знак, если локти или колени гнутся не туда
    public static final float ELBOW = -1f;
    public static final float KNEE = 1f;
    public static final float CAMERA_SHAKE = 1.0f; // 0 = выключить тряску
    public static final float CAMERA_TILT = 1.0f;  // 0 = выключить наклоны
}
