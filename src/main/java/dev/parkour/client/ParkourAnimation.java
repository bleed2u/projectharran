package dev.parkour.client;

import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.parkour.ParkourHolder;
import dev.parkour.ParkourState;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.math.MathHelper;
import org.jetbrains.annotations.NotNull;

import static dev.parkour.client.ParkourConfig.*;

/**
 * Анимации тела для Player Animator. На каждую конечность четыре числа:
 * pitch (минус = вперёд/вверх), yaw, roll, сгиб в локте или колене (0..2.5).
 */
public final class ParkourAnimation implements IAnimation {
    private static final int RA = 0, LA = 4, RL = 8, LL = 12;
    private static final int LEAN = 16, TILT = 17, DROP = 18, TWIST = 19; // всё тело
    private static final int SIZE = 20;

    private final AbstractClientPlayerEntity player;
    private final float[] cur = new float[SIZE], prev = new float[SIZE];
    private float weight, prevWeight, td, legW, prevLegW, legTarget;
    // быстрый бег и полёт: руки крутятся по кругу, как при падении
    private float windPhase, prevWindPhase, windW, prevWindW;
    private int rollTicks, inState;
    private ParkourState lastState = ParkourState.NONE;
    // «живое» тело из Fresh Animations: дыхание и поворот корпуса при ходьбе, добавляются поверх ванильной позы
    private float fxX, prevFxX, fxY, prevFxY;

    public ParkourAnimation(AbstractClientPlayerEntity player) {
        this.player = player;
    }

    private ParkourState state() {
        return ((ParkourHolder) player).parkour$getState();
    }

    @Override
    public boolean isActive() {
        return true;
    }

    @Override
    public void tick() {
        ParkourState state = state();
        float[] t = new float[SIZE];
        float w = 1;
        float speed = 0.45f; // скорость перехода между позами
        float swing = player.limbAnimator.getPos() * 0.6662f;
        float s = MathHelper.sin(swing), c = MathHelper.cos(swing);
        float time = player.age * 0.7f;
        rollTicks = state == ParkourState.ROLL ? rollTicks + 1 : 0;
        if (state != lastState) inState = 0; else inState++;
        lastState = state;
        float st = inState;
        double mdx = player.getX() - player.prevX, mdz = player.getZ() - player.prevZ;
        boolean fast = state == ParkourState.NONE && Math.sqrt(mdx * mdx + mdz * mdz) > 0.345
                && !player.isTouchingWater() && !player.isFallFlying() && !player.hasVehicle();
        prevWindPhase = windPhase;
        prevWindW = windW;
        if (fast) windPhase += 0.55f;
        windW += ((fast ? 1f : 0f) - windW) * 0.25f;

        // дыхание и скручивание корпуса: формулы body.rx / body.ry из Fresh Animations
        float rnd = (player.getId() * 0.6180339f) % 1f;
        float breathe = rnd * MathHelper.TAU + player.age / (11f - rnd * 2f);
        float ls = Math.min(1f, player.limbAnimator.getSpeed());
        float walkTwist = (player.isSprinting() ? 0.017f : 0.1134f) * MathHelper.cos(swing + MathHelper.HALF_PI + 0.5236f) * ls;
        prevFxX = fxX;
        prevFxY = fxY;
        boolean calm = state == ParkourState.NONE && !player.isSleeping() && !player.isSwimming() && !player.isFallFlying()
                && !player.isCrawling();
        fxX += ((calm ? -0.0087f * MathHelper.sin(breathe) - 0.044f * (1 - Math.min(1f, ls * 2f)) : 0f) - fxX) * 0.3f;
        fxY += ((calm ? -walkTwist : 0f) - fxY) * 0.3f;

        switch (state) {
            case HANG -> {
                float turn = MathHelper.wrapDegrees(player.headYaw - player.bodyYaw);
                limb(t, RA, -2.75f, 0, -0.2f, 0.35f);
                limb(t, LA, -2.75f, 0, 0.2f, 0.35f);
                if (turn > 100) limb(t, RA, 0.5f, 0, 1.45f, 0.2f);
                else if (turn < -100) limb(t, LA, 0.5f, 0, -1.45f, 0.2f);
                limb(t, RL, -0.25f, 0, 0.06f, 0.6f);
                limb(t, LL, 0.05f, 0, -0.06f, 0.3f);
                t[DROP] = -0.2f;
            }
            case CLIMB -> {
                // лазание по стене (по мотивам climbing из Fresh Animations): руки тянутся по очереди, колени подтягиваются
                float k = MathHelper.sin(time);
                float k2 = MathHelper.cos(time);
                speed = 0.8f;
                limb(t, RA, -2.35f + 0.65f * k, 0, -0.2f + 0.1f * k2, 0.7f - 0.6f * k);
                limb(t, LA, -2.35f - 0.65f * k, 0, 0.2f + 0.1f * k2, 0.7f + 0.6f * k);
                limb(t, RL, -0.75f - 0.7f * k, 0, 0.1f, 1.1f + 0.9f * k);
                limb(t, LL, -0.75f + 0.7f * k, 0, -0.1f, 1.1f - 0.9f * k);
                t[LEAN] = -0.12f;
                t[TILT] = 0.07f * k;
                t[TWIST] = 0.12f * k2;
            }
            case PULLUP -> {
                // выжимаемся на руках, колено закидывается на край
                float p = MathHelper.clamp(st / 11f, 0, 1);
                limb(t, RA, -2.7f + 2.0f * p, 0, -0.2f + 0.5f * p, 0.3f + 1.4f * p);
                limb(t, LA, -2.7f + 2.0f * p, 0, 0.2f - 0.5f * p, 0.3f + 1.4f * p);
                limb(t, RL, -0.3f - 1.3f * MathHelper.sin(p * MathHelper.PI), 0, 0.05f, 0.7f + 1.4f * MathHelper.sin(p * MathHelper.PI));
                limb(t, LL, 0.1f, 0, -0.05f, 0.5f);
                t[LEAN] = -0.5f * p;
            }
            case VAULT -> {
                // руки упираются в блок, ноги переносятся боком, потом толчок и выход вперёд
                float p = MathHelper.clamp(st / 10f, 0, 1);
                float arc = MathHelper.sin(p * MathHelper.PI);
                float push = p * p * (3 - 2 * p);
                speed = 0.6f;
                limb(t, RA, -1.35f + 1.5f * push, 0, 0.35f + 0.5f * arc, 0.3f);
                limb(t, LA, -1.25f + 1.4f * push, 0, -0.2f, 0.25f);
                limb(t, RL, -1.1f - 0.35f * arc, 0, 0.25f + 0.7f * arc, 1.9f - 0.6f * push);
                limb(t, LL, -0.9f + 0.6f * push, 0, 0.1f, 2.0f - 1.3f * push);
                t[LEAN] = -0.2f - 0.4f * arc;
                t[TILT] = 0.55f * arc;
                t[TWIST] = -0.25f * arc;
                t[DROP] = -0.1f * arc;
            }
            case SLIDE -> {
                // корпус откинут назад, одна нога вытянута вперёд, другая подогнута, рука упирается в землю
                float settle = MathHelper.clamp(st / 4f, 0, 1);
                float shake = MathHelper.sin(st * 1.7f) * 0.04f;
                limb(t, RA, -0.9f, 0, 0.5f, 0.9f);
                limb(t, LA, 0.95f + shake, 0, -0.55f, 0.3f);
                limb(t, RL, -0.55f - 0.1f * settle, 0, 0.08f, 0.1f);
                limb(t, LL, -0.95f, 0, -0.1f, 1.9f);
                t[LEAN] = 1.05f * settle;
                t[TILT] = -0.12f;
                t[TWIST] = 0.28f;
                t[DROP] = -0.5f;
            }
            case ROLL -> {
                speed = 0.8f;
                limb(t, RA, -1.4f, -0.4f, 0.1f, 1.9f);
                limb(t, LA, -1.4f, 0.4f, -0.1f, 1.9f);
                limb(t, RL, -1.8f, 0, 0.1f, 2.3f);
                limb(t, LL, -1.8f, 0, -0.1f, 2.3f);
                t[DROP] = -0.3f;
            }
            case SWING -> {
                limb(t, RA, -2.85f, 0, -0.2f, 0.25f);
                limb(t, LA, -2.85f, 0, 0.2f, 0.25f);
                limb(t, RL, 0.25f, 0, 0.05f, 0.5f);
                limb(t, LL, 0.1f, 0, -0.05f, 0.4f);
                t[DROP] = -0.2f;
            }
            case WALLRUN -> {
                speed = 0.8f;
                int side = wallSide();
                limb(t, RA, -s, 0, side < 0 ? 1.3f : 0.6f, 0.9f);
                limb(t, LA, s, 0, side > 0 ? -1.3f : -0.6f, 0.9f);
                limb(t, RL, s * 0.96f, 0, 0, 0.5f + Math.max(0, c) * 1.3f);
                limb(t, LL, -s * 0.96f, 0, 0, 0.5f + Math.max(0, -c) * 1.3f);
                t[TILT] = -0.28f * side;
                t[TWIST] = 0.2f * side * MathHelper.cos(swing);
            }
            default -> {
                // бег: локти согнуты, колено сгибается, когда нога идёт вперёд
                boolean sprintG = player.isSprinting() && player.isOnGround();
                w = sprintG ? 1 : 0;
                speed = 0.8f;
                float a = Math.min(1, player.limbAnimator.getSpeed());
                boolean free = !player.isSneaking() && !player.isSwimming() && !player.isCrawling() && !player.hasVehicle()
                        && !player.isFallFlying() && !player.isSleeping() && !player.isClimbing() && !player.isTouchingWater()
                        && !player.getAbilities().flying;
                legTarget = 0f;
                if (free && !sprintG) {
                    if (player.isOnGround() && a > 0.02f) {
                        // ходьба из Fresh Animations: размах ног 45 градусов, колено сгибается на отведении назад
                        legTarget = 1f;
                        limb(t, RL, s * 0.79f * a, 0, 0.02f, 0.15f + Math.max(0, c) * 0.9f * a);
                        limb(t, LL, -s * 0.79f * a, 0, -0.02f, 0.15f + Math.max(0, -c) * 0.9f * a);
                    } else if (!player.isOnGround() && fast) {
                        // полёт: ноги слегка перебирают, будто бегут по воздуху
                        float k = MathHelper.sin(windPhase * 0.7f);
                        legTarget = 1f;
                        limb(t, RL, -0.55f + 0.4f * k, 0, 0.05f, 0.9f + 0.3f * k);
                        limb(t, LL, -0.25f - 0.4f * k, 0, -0.05f, 0.9f - 0.3f * k);
                        t[LEAN] = -0.3f;
                        t[TWIST] = 0.12f * MathHelper.sin(windPhase * 0.5f);
                    } else if (!player.isOnGround()) {
                        // в воздухе ноги не торчат палками: на взлёте колено подтянуто, в падении ноги тянутся к земле
                        float vy = (float) player.getVelocity().y;
                        float up = MathHelper.clamp(vy * 2.5f, 0, 1), down = MathHelper.clamp(-vy * 1.5f, 0, 1);
                        legTarget = 1f;
                        limb(t, RL, -0.7f * up + 0.15f * down, 0, 0.06f + 0.1f * down, 1.1f * up + 0.2f);
                        limb(t, LL, 0.35f * up - 0.1f * down, 0, -0.06f - 0.1f * down, 0.5f * up + 0.2f);
                    }
                }
                // значения из Fresh Animations: размах ног 55 градусов, смещение 15, туловище вперёд на 20,
                // руки слегка разведены (ry 10, rz 7.5), корпус чуть скручивается
                limb(t, RA, -s * 1.2f * a - 0.2f, -0.17f * a, 0.13f * a, 1.5f);
                limb(t, LA, s * 1.2f * a - 0.2f, 0.17f * a, -0.13f * a, 1.5f);
                limb(t, RL, (s * 0.96f + 0.26f) * a, 0, 0.02f, 0.3f + Math.max(0, c) * 1.6f * a);
                limb(t, LL, (-s * 0.96f + 0.26f) * a, 0, -0.02f, 0.3f + Math.max(0, -c) * 1.6f * a);
                t[LEAN] = -(fastRun(player) ? 0.5f : 0.35f) * a;
                t[TWIST] = -0.017f * a;
            }
        }

        if (state != ParkourState.NONE || (player.isSprinting() && player.isOnGround())) legTarget = 1f;
        prevLegW = legW;
        legW += (legTarget - legW) * 0.3f;
        prevWeight = weight;
        weight += (w - weight) * 0.35f;
        for (int i = 0; i < SIZE; i++) {
            prev[i] = cur[i];
            cur[i] += (t[i] - cur[i]) * speed;
        }
    }

    private static boolean fastRun(AbstractClientPlayerEntity p) {
        double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
        return dx * dx + dz * dz > 0.345 * 0.345;
    }

    private static void limb(float[] t, int at, float pitch, float yaw, float roll, float bend) {
        t[at] = pitch;
        t[at + 1] = yaw;
        t[at + 2] = roll;
        t[at + 3] = bend;
    }

    private int wallSide() {
        double yaw = Math.toRadians(player.bodyYaw);
        return player.getWorld().isSpaceEmpty(player,
                player.getBoundingBox().offset(Math.cos(yaw) * 0.35, 0.1, Math.sin(yaw) * 0.35)) ? -1 : 1;
    }

    @Override
    public void setupAnim(float tickDelta) {
        td = tickDelta;
    }

    private float val(int i) {
        return MathHelper.lerp(td, prev[i], cur[i]);
    }

    @Override
    public @NotNull Vec3f get3DTransform(@NotNull String name, @NotNull TransformType type, float tickDelta,
                                         @NotNull Vec3f v) {
        float w = MathHelper.lerp(td, prevWeight, weight);
        if (name.equals("body")) {
            if (BodyRenderer.rendering) {
                // от первого лица тело не смещаем, но оно дышит, скручивается и на бегу наклоняется (вполсилы)
                if (type != TransformType.ROTATION) return v;
                float k = state() == ParkourState.NONE ? 0.6f : 0f;
                float fx = MathHelper.lerp(td, prevFxX, fxX), fy = MathHelper.lerp(td, prevFxY, fxY);
                return new Vec3f(v.getX() + val(LEAN) * w * k + fx, v.getY() + fy, v.getZ());
            }
            if (type == TransformType.POSITION) return new Vec3f(v.getX(), v.getY() + val(DROP) * w, v.getZ());
            if (type == TransformType.ROTATION) {
                float lean = val(LEAN) * w;
                if (state() == ParkourState.ROLL) { // кувырок через голову
                    lean -= MathHelper.TAU * MathHelper.clamp((rollTicks + td) / ROLL_TICKS, 0, 1);
                }
                float fx = MathHelper.lerp(td, prevFxX, fxX), fy = MathHelper.lerp(td, prevFxY, fxY);
                return new Vec3f(v.getX() + lean + fx, v.getY() + val(TWIST) * w + fy, v.getZ() + val(TILT) * w);
            }
            return v;
        }
        if (name.equals("head") && type == TransformType.ROTATION && state() == ParkourState.HANG) {
            return new Vec3f(v.getX(), MathHelper.clamp(v.getY(), -1.2f, 1.2f), v.getZ());
        }
        int at = switch (name) {
            case "rightArm" -> RA;
            case "leftArm" -> LA;
            case "rightLeg" -> RL;
            case "leftLeg" -> LL;
            default -> -1;
        };
        if (at < 0) return v;
        if (at >= RL) w = Math.max(w, MathHelper.lerp(td, prevLegW, legW)); // ноги живут и при ходьбе, и в воздухе
        float ww = at < RL ? MathHelper.lerp(td, prevWindW, windW) : 0f;
        float ang = MathHelper.wrapDegrees((float) Math.toDegrees(MathHelper.lerp(td, prevWindPhase, windPhase)
                + (at == LA ? Math.PI : 0))) * MathHelper.RADIANS_PER_DEGREE;
        return switch (type) {
            case ROTATION -> {
                // руки по кругу: поворот вокруг плеча полным оборотом, слегка разведены
                float x = MathHelper.lerp(w, v.getX(), val(at));
                float z = MathHelper.lerp(w, v.getZ(), val(at + 2));
                yield new Vec3f(MathHelper.lerp(ww, x, -ang), MathHelper.lerp(w, v.getY(), val(at + 1)),
                        MathHelper.lerp(ww, z, at == RA ? 0.3f : -0.3f));
            }
            case BEND -> new Vec3f(0, MathHelper.lerp(ww, val(at + 3) * w * (at >= RL ? KNEE : ELBOW), 0.35f * ELBOW), 0);
            case POSITION -> {
                // в висе плечи чуть шире, чтобы руки не входили в голову
                float out = state() == ParkourState.HANG && at < RL ? (at == RA ? -0.8f : 0.8f) * w : 0;
                yield new Vec3f(v.getX() + out, v.getY(), v.getZ());
            }
        };
    }
}
