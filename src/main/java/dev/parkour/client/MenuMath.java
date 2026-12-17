package dev.parkour.client;

/** Мелкая математика для анимации главного меню (без зависимостей от Minecraft). */
final class MenuMath {
    private MenuMath() {
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    /** Плавный переход 0..1 с нулевой скоростью на обоих концах. */
    static float smoother(float t) {
        t = clamp(t, 0f, 1f);
        return t * t * t * (t * (t * 6f - 15f) + 10f);
    }

    /** Порыв ветра 0..1: большую часть времени около нуля, иногда налетает волной. */
    static float gust(double t) {
        double a = 0.5 + 0.5 * Math.sin(t * 0.31);
        double b = 0.5 + 0.5 * Math.sin(t * 0.83 + 2.0);
        float v = clamp((float) ((a * b - 0.5) / 0.4), 0f, 1f);   // порог: ветер налетает только когда обе волны сошлись
        return v * v * (3f - 2f * v);
    }

    /** Множитель скорости всего, что несёт ветер: 0.8 в штиль, до ~3 в порыве. */
    static float windSpeed(float gust) {
        return 0.8f + 2.2f * gust;
    }

    /** Яркость окна 0..1: ровное тление и редкие моргания. */
    static float flicker(double t, float seed) {
        float base = 0.82f + 0.12f * (float) Math.sin(t * 0.9 + seed);
        float n = (float) (Math.sin(t * 5.3 + seed * 3.1) * Math.sin(t * 2.1 + seed));
        if (n > 0.82f) base *= 0.35f + (1f - n) * 2f;
        return clamp(base, 0f, 1f);
    }
}
