package dev.parkour.melee;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Сервер решает, кого и насколько сильно ударили: клиент присылает только тип удара и заряд.
 * Цель ищется здесь же, по взгляду игрока, поэтому подделать попадание по далёкой цели нельзя.
 */
public final class MeleeServer {
    private MeleeServer() {
    }

    private static final Map<UUID, Long> LAST_HIT = new HashMap<>();
    private static final Map<UUID, Long> LAST_THROW = new HashMap<>();

    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(MeleeNet.MELEE, (server, player, handler, buf, sender) -> {
            int kind = buf.readByte();
            float charge = MathHelper.clamp(buf.readFloat(), 0f, 1f);
            server.execute(() -> melee(player, kind, charge));
        });
        ServerPlayNetworking.registerGlobalReceiver(MeleeNet.THROW, (server, player, handler, buf, sender) ->
                server.execute(() -> throwWeapon(player)));
    }

    private static void melee(ServerPlayerEntity p, int kind, float charge) {
        ItemStack stack = p.getMainHandStack();
        if (!(stack.getItem() instanceof MeleeWeaponItem weapon) || p.isSpectator()) return;
        MeleeProfile prof = weapon.profile;
        World world = p.getWorld();
        long now = world.getTime();
        // защита от спама пакетами: чаще, чем длится быстрый удар, бить нельзя
        int gap = kind == MeleeNet.KIND_SHOVE ? MeleeProfile.SHOVE_TICKS - 2 : Math.max(3, prof.lightTicks - 2);
        Long last = LAST_HIT.get(p.getUuid());
        if (last != null && now - last < gap) return;
        LAST_HIT.put(p.getUuid(), now);

        boolean shove = kind == MeleeNet.KIND_SHOVE;
        boolean heavy = kind == MeleeNet.KIND_HEAVY;
        LivingEntity target = findTarget(p, shove ? MeleeProfile.SHOVE_REACH : prof.reach);
        p.swingHand(Hand.MAIN_HAND, true);
        if (target == null) {
            sound(world, p, shove ? SoundEvents.ENTITY_PLAYER_ATTACK_WEAK : SoundEvents.ENTITY_PLAYER_ATTACK_SWEEP, heavy ? 0.8f : 1.1f);
            return;
        }

        float yaw = p.getYaw() * MathHelper.RADIANS_PER_DEGREE;
        double dx = MathHelper.sin(yaw), dz = -MathHelper.cos(yaw);   // takeKnockback толкает в сторону, противоположную (dx, dz)
        DamageSource source = p.getDamageSources().playerAttack(p);
        p.addExhaustion(0.1f);

        if (shove) { // толчок: почти без урона, зато отбрасывает и замедляет
            Vec3d v0 = target.getVelocity();
            target.damage(source, 1.0f);
            target.setVelocity(v0);                       // убираем отдачу самого урона, остаётся только слабый толчок
            target.takeKnockback(MeleeProfile.SHOVE_KB, dx, dz);
            target.velocityModified = true;
            target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 30, 1), p);
            sound(world, p, SoundEvents.ITEM_SHIELD_BLOCK, 1.2f);
            return;
        }

        float base = (float) p.getAttributeValue(EntityAttributes.GENERIC_ATTACK_DAMAGE)
                + EnchantmentHelper.getAttackDamage(stack, target.getGroup());
        float mult = heavy ? prof.heavyMult(charge) : 1f;
        Vec3d vel0 = target.getVelocity();
        if (target.damage(source, base * mult)) {
            if (heavy) { // сильный удар не отбрасывает, а оглушает
                target.setVelocity(vel0);
                target.velocityModified = true;
                int stun = MeleeProfile.stunTicks(charge);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, stun, 6), p);
                target.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, stun, 1), p);
            } else {
                target.takeKnockback(prof.lightKb, dx, dz);
            }
            stack.damage(1, p, pl -> pl.sendToolBreakStatus(Hand.MAIN_HAND));
            sound(world, p, heavy ? SoundEvents.ENTITY_PLAYER_ATTACK_STRONG : SoundEvents.ENTITY_PLAYER_ATTACK_KNOCKBACK, heavy ? 0.9f : 1.1f);
            if (heavy && world instanceof ServerWorld sw) {
                Vec3d c = target.getBoundingBox().getCenter();
                sw.spawnParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 6 + (int) (charge * 10), 0.3, 0.3, 0.3, 0.3);
            }
        }
    }

    /** Ближайший к линии взгляда живой объект в пределах досягаемости и конуса примерно 40 градусов. */
    private static LivingEntity findTarget(ServerPlayerEntity p, double reach) {
        Vec3d eye = p.getEyePos();
        Vec3d look = p.getRotationVec(1f);
        Box area = p.getBoundingBox().stretch(look.multiply(reach)).expand(1.5);
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : p.getWorld().getEntitiesByClass(LivingEntity.class, area,
                x -> x != p && x.isAlive() && !x.isSpectator() && p.canSee(x))) {
            Box b = e.getBoundingBox();
            Vec3d nearest = new Vec3d(MathHelper.clamp(eye.x, b.minX, b.maxX), MathHelper.clamp(eye.y, b.minY, b.maxY),
                    MathHelper.clamp(eye.z, b.minZ, b.maxZ));
            double dist = nearest.distanceTo(eye);
            if (dist > reach) continue;
            Vec3d to = b.getCenter().subtract(eye).normalize();
            double dot = to.dotProduct(look);
            if (dot < 0.76) continue;
            double score = dist * (2.0 - dot);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    private static void throwWeapon(ServerPlayerEntity p) {
        ItemStack stack = p.getMainHandStack();
        if (!(stack.getItem() instanceof MeleeWeaponItem) || p.isSpectator()) return;
        World world = p.getWorld();
        long now = world.getTime();
        Long last = LAST_THROW.get(p.getUuid());
        if (last != null && now - last < 8) return;
        LAST_THROW.put(p.getUuid(), now);

        ItemStack thrown = stack.copy();
        thrown.setCount(1);
        ThrownWeaponEntity entity = new ThrownWeaponEntity(world, p, thrown);
        entity.setVelocity(p, p.getPitch(), p.getYaw(), 0f, 1.7f, 1.0f);
        world.spawnEntity(entity);
        if (!p.getAbilities().creativeMode) stack.decrement(1);
        p.swingHand(Hand.MAIN_HAND, true);
        world.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENTITY_SNOWBALL_THROW, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private static void sound(World world, ServerPlayerEntity p, SoundEvent sound, float pitch) {
        world.playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundCategory.PLAYERS, 1f, pitch);
    }
}
