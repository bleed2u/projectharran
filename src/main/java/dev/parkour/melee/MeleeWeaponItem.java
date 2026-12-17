package dev.parkour.melee;

import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.item.ToolMaterial;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.world.World;

import java.util.List;

/**
 * Оружие ближнего боя. Урон и скорость берутся как у меча (через атрибуты предмета).
 * Правая кнопка мыши держит оружие как щит: за блок отвечает ванильная механика (UseAction.BLOCK),
 * поэтому удары спереди гасятся так же, как щитом. Остальное (замах, толчок, бросок)
 * делает клиент (MeleeController) вместе с сервером (MeleeServer).
 */
public class MeleeWeaponItem extends SwordItem {
    public final MeleeProfile profile;

    public MeleeWeaponItem(ToolMaterial material, int attackDamage, float attackSpeed, MeleeProfile profile, Settings settings) {
        super(material, attackDamage, attackSpeed, settings);
        this.profile = profile;
    }

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.BLOCK;
    }

    @Override
    public int getMaxUseTime(ItemStack stack) {
        return 72000;
    }

    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        user.setCurrentHand(hand);
        return TypedActionResult.consume(user.getStackInHand(hand));
    }

    @Override
    public void appendTooltip(ItemStack stack, World world, List<Text> tooltip, TooltipContext context) {
        tooltip.add(Text.translatable("tooltip.parkour.melee.hit").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.parkour.melee.block").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.parkour.melee.shove").formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.parkour.melee.throw").formatted(Formatting.GRAY));
    }
}
