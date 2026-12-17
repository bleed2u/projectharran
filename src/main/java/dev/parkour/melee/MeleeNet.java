package dev.parkour.melee;

import net.minecraft.util.Identifier;

/** Пакеты клиент -> сервер для ближнего боя. */
public final class MeleeNet {
    private MeleeNet() {
    }

    /** byte kind (KIND_*), float заряд 0..1. */
    public static final Identifier MELEE = new Identifier("parkour", "melee");
    /** Без данных: бросить оружие из главной руки. */
    public static final Identifier THROW = new Identifier("parkour", "throw_weapon");

    public static final int KIND_LIGHT = 0, KIND_HEAVY = 1, KIND_SHOVE = 2;
}
