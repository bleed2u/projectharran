package dev.parkour.client;

/** Все числа для настройки ощущений. Скорости в блоках за тик (x20 = блоков в секунду). */
public final class ParkourConfig {
    public static final double WALK_SPEED = 0.13;
    public static final double RUN_SPEED = 0.29;
    public static final double ACCEL = 0.012;      // разгон: по видео DL2 до полного бега ~1,2 с
    public static final double BRAKE = 0.026;      // торможение: ~0,55 с до остановки (по видео)
    public static final double AIR_CONTROL = 0.008;
    public static final double MAX_SPEED = 0.7;
    public static final double BOOST_SPEED = 0.40;  // ускорение на Ctrl
    public static final double LEAP_SPEED = 0.58, LEAP_UP = 0.50;   // усиленный прыжок

    public static final double SLIDE_MIN_SPEED = 0.18;
    public static final double SLIDE_BOOST = 0.44;
    public static final double SLIDE_FRICTION = 0.955;
    public static final int SLIDE_MAX_TICKS = 28;

    public static final double CLIMB_SPEED = 0.26;
    public static final int CLIMB_TICKS = 14;
    public static final double SHIMMY_SPEED = 0.07;
    public static final int WALLRUN_TICKS = 40;

    public static final int ROLL_WINDOW = 8;       // тайминг в тиках (0.4 с)
    public static final int ROLL_TICKS = 12;
    public static final boolean ROLL_CAMERA_SPIN = true; // false, если укачивает
    // направление сгиба: поменяйте знак, если локти или колени гнутся не туда
    public static final float ELBOW = -1f;
    public static final float KNEE = 1f;
    public static final float FOV_RUN = 8f, FOV_SLIDE = 4f, FOV_BOOST = 6f, FOV_LEAP = 4f;   // прибавка угла обзора на скорости, градусы
    public static final float CAMERA_SHAKE = 1.0f; // 0 = выключить тряску
    public static final float CAMERA_TILT = 1.0f;  // 0 = выключить наклоны
}
