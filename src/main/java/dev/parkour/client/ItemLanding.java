package dev.parkour.client;

import net.minecraft.entity.ItemEntity;

import java.util.Map;
import java.util.WeakHashMap;

/** Состояние приземления предмета для плавного перехода от кувырка к лежащему положению. */
public final class ItemLanding {
    public boolean ground;
    /** Возраст в момент приземления и углы кувырка в этот момент. */
    public float land, fx, fy, fz;

    private static final Map<ItemEntity, ItemLanding> STATE = new WeakHashMap<>();

    public static ItemLanding of(ItemEntity e) {
        return STATE.computeIfAbsent(e, k -> new ItemLanding());
    }
}
