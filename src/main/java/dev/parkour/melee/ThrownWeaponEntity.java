package dev.parkour.melee;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.thrown.ThrownItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** Брошенное оружие: летит по дуге, бьёт первого, кого заденет, и падает на землю предметом, который можно подобрать. */
public class ThrownWeaponEntity extends ThrownItemEntity {
    public ThrownWeaponEntity(EntityType<? extends ThrownWeaponEntity> type, World world) {
        super(type, world);
    }

    public ThrownWeaponEntity(World world, LivingEntity owner, ItemStack stack) {
        super(MeleeItems.THROWN, owner, world);
        setItem(stack);
    }

    @Override
    protected Item getDefaultItem() {
        return MeleeItems.MACHETE;
    }

    @Override
    protected float getGravity() {
        return 0.04f;
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (getWorld().isClient) return;
        Entity target = hit.getEntity();
        ItemStack stack = getStack();
        float base = stack.getItem() instanceof SwordItem sword ? sword.getAttackDamage() + 1f : 4f;
        float mult = stack.getItem() instanceof MeleeWeaponItem w ? w.profile.throwMult : 0.8f;
        if (target.damage(getDamageSources().thrown(this, getOwner()), base * mult) && target instanceof LivingEntity living) {
            Vec3d push = getVelocity().normalize();
            living.takeKnockback(0.7, -push.x, -push.z);
        }
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 1f, 0.9f);
        dropAndDiscard();
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        if (getWorld().isClient) return;
        getWorld().playSound(null, getX(), getY(), getZ(), SoundEvents.BLOCK_WOOD_HIT, SoundCategory.PLAYERS, 1f, 1.2f);
        dropAndDiscard();
    }

    private void dropAndDiscard() {
        boolean creative = getOwner() instanceof PlayerEntity p && p.getAbilities().creativeMode;
        if (!creative) {
            Vec3d vel = getVelocity();
            Vec3d back = vel.lengthSquared() > 1e-6 ? vel.normalize().multiply(-0.25) : Vec3d.ZERO;
            ItemEntity drop = new ItemEntity(getWorld(), getX() + back.x, getY() + back.y, getZ() + back.z, getStack().copy());
            drop.setVelocity(vel.multiply(0.22).add(0, 0.08, 0));   // падает по инерции броска, дальше физика ItemEntityMixin
            drop.setToDefaultPickupDelay();
            getWorld().spawnEntity(drop);
        }
        discard();
    }
}
