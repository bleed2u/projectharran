package dev.parkour.melee;

import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ToolMaterials;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** Регистрация оружия и брошенного оружия. */
public final class MeleeItems {
    private MeleeItems() {
    }

    // Урон в подсказке = 1 + число ниже + урон материала. Мачете: 1 + 3 + 2 = 6, скорость 4 - 2.5 = 1.5.
    public static final Item MACHETE = new MeleeWeaponItem(ToolMaterials.IRON, 3, -2.5f, MeleeProfile.MACHETE, new Item.Settings());
    // Бита: 1 + 4 + 0 = 5, скорость 4 - 2.8 = 1.2.
    public static final Item BASEBALL_BAT = new MeleeWeaponItem(ToolMaterials.WOOD, 4, -2.8f, MeleeProfile.BAT, new Item.Settings());

    public static EntityType<ThrownWeaponEntity> THROWN;

    public static void register() {
        Registry.register(Registries.ITEM, new Identifier("parkour", "machete"), MACHETE);
        Registry.register(Registries.ITEM, new Identifier("parkour", "baseball_bat"), BASEBALL_BAT);
        THROWN = Registry.register(Registries.ENTITY_TYPE, new Identifier("parkour", "thrown_weapon"),
                FabricEntityTypeBuilder.<ThrownWeaponEntity>create(SpawnGroup.MISC, ThrownWeaponEntity::new)
                        .dimensions(EntityDimensions.fixed(0.4f, 0.4f))
                        .trackRangeBlocks(64)
                        .trackedUpdateRate(10)
                        .build());
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.COMBAT).register(entries -> {
            entries.add(MACHETE);
            entries.add(BASEBALL_BAT);
        });
    }
}
