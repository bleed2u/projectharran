package dev.parkour.melee;

/**
 * Числа оружия ближнего боя: тайминги (в тиках, 20 тиков = 1 секунда), сила, отбрасывание.
 * Это единственное место, где настраивается "ощущение" оружия. Без зависимостей от Minecraft.
 */
public final class MeleeProfile {
    /** SLASH: широкий рубящий взмах сбоку (мачете). SMASH: удар сверху вниз (бита). */
    public enum Style { SLASH, SMASH }

    public final Style style;
    /** Лёгкий удар: сколько длится и на каком тике попадает. */
    public final int lightTicks, lightHit;
    /** Сильный удар после замаха. */
    public final int heavyTicks, heavyHit;
    /** Держим ЛКМ дольше этого - начинается замах, раньше - обычный удар. */
    public final int holdThreshold;
    /** Сколько тиков держать ЛКМ до полного заряда. */
    public final int chargeFull;
    /** Множители урона сильного удара: при минимальном и полном заряде. */
    public final float heavyMin, heavyMax;
    /** Отбрасывание: лёгкий удар, сильный при минимальном и полном заряде. */
    public final float lightKb, heavyKbMin, heavyKbMax;
    /** Дальность удара, блоков. */
    public final float reach;
    /** Размер модели в руке (1.0 = исходный размер 3D-модели). */
    public final float scale;
    /** Урон брошенного оружия относительно обычного удара. */
    public final float throwMult;

    // общее для всех видов оружия
    public static final int SHOVE_TICKS = 10, SHOVE_HIT = 3, SHOVE_COOLDOWN = 14;
    public static final int THROW_TICKS = 9, THROW_RELEASE = 4;
    public static final float SHOVE_REACH = 2.8f, SHOVE_KB = 0.55f;
    /** Оглушение сильного удара, тики: при минимальном и полном заряде. Отбрасывания нет. */
    public static final int STUN_MIN = 15, STUN_MAX = 45;

    private MeleeProfile(Style style, int lightTicks, int lightHit, int heavyTicks, int heavyHit, int holdThreshold,
                         int chargeFull, float heavyMin, float heavyMax, float lightKb, float heavyKbMin,
                         float heavyKbMax, float reach, float scale, float throwMult) {
        this.style = style;
        this.lightTicks = lightTicks;
        this.lightHit = lightHit;
        this.heavyTicks = heavyTicks;
        this.heavyHit = heavyHit;
        this.holdThreshold = holdThreshold;
        this.chargeFull = chargeFull;
        this.heavyMin = heavyMin;
        this.heavyMax = heavyMax;
        this.lightKb = lightKb;
        this.heavyKbMin = heavyKbMin;
        this.heavyKbMax = heavyKbMax;
        this.reach = reach;
        this.scale = scale;
        this.throwMult = throwMult;
    }

    /** Мачете: быстрое, лёгкое, широкая дуга. */
    public static final MeleeProfile MACHETE = new MeleeProfile(Style.SLASH,
            7, 3, 11, 4, 6, 18, 1.4f, 2.0f, 0.4f, 0.0f, 0.0f, 3.4f, 0.48f, 0.9f);

    /** Бита: медленнее, тяжелее, сильно отбрасывает. */
    public static final MeleeProfile BAT = new MeleeProfile(Style.SMASH,
            9, 4, 14, 6, 7, 22, 1.5f, 2.3f, 0.7f, 0.0f, 0.0f, 3.5f, 0.85f, 0.8f);

    /** Множитель урона сильного удара при заряде 0..1. */
    public float heavyMult(float charge) {
        return heavyMin + (heavyMax - heavyMin) * charge;
    }

    public static int stunTicks(float charge) {
        return STUN_MIN + Math.round((STUN_MAX - STUN_MIN) * charge);
    }

    public float heavyKnockback(float charge) {
        return heavyKbMin + (heavyKbMax - heavyKbMin) * charge;
    }
}
