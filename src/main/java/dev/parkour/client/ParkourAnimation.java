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
    private static final int LEAN = 16, TILT = 17, DROP = 18; // всё тело
    private static final int SIZE = 19;

    private final AbstractClientPlayerEntity player;
    private final float[] cur = new float[SIZE], prev = new float[SIZE];
    private float weight, prevWeight, td;
    private int rollTicks;

    public ParkourAnimation(AbstractClientPlayerEntity player) {
        this.player = player;
    }

    private ParkourState state() {
        return ((ParkourHolder) player).parkour$getState();
    }

    @Override
    public boolean isActive() {
        return state() != ParkourState.NONE || player.isSprinting() || weight > 0.01f;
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
                float k = MathHelper.sin(time);
                speed = 0.8f;
                limb(t, RA, -2.3f + 0.6f * k, 0, -0.18f, 0.8f - 0.6f * k);
                limb(t, LA, -2.3f - 0.6f * k, 0, 0.18f, 0.8f + 0.6f * k);
                limb(t, RL, -0.7f - 0.6f * k, 0, 0.04f, 1.1f + 0.7f * k);
                limb(t, LL, -0.7f + 0.6f * k, 0, -0.04f, 1.1f - 0.7f * k);
                t[LEAN] = -0.1f;
            }
            case PULLUP -> {
                limb(t, RA, -0.7f, 0, 0.3f, 1.6f);
                limb(t, LA, -0.7f, 0, -0.3f, 1.6f);
                limb(t, RL, -1.5f, 0, 0.05f, 2.0f);
                limb(t, LL, 0.2f, 0, -0.05f, 0.7f);
                t[LEAN] = -0.45f;
            }
            case VAULT -> {
                limb(t, RA, -0.4f, 0, 1.3f, 0.3f);
                limb(t, LA, -0.9f, 0, -0.25f, 0.2f);
                limb(t, RL, -1.4f, 0, 0.35f, 1.7f);
                limb(t, LL, -1.0f, 0, 0.15f, 2.1f);
                t[LEAN] = -0.35f;
                t[TILT] = 0.5f;
            }
            case SLIDE -> {
                limb(t, RA, -0.9f, 0, 0.5f, 0.9f);
                limb(t, LA, 0.9f, 0, -0.5f, 0.4f);
                limb(t, RL, -0.55f, 0, 0.08f, 0.1f);
                limb(t, LL, -0.9f, 0, -0.08f, 1.8f); // одна нога поджата
                t[LEAN] = 1.05f;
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
                limb(t, RL, s * 1.1f, 0, 0, 0.5f + Math.max(0, c) * 1.3f);
                limb(t, LL, -s * 1.1f, 0, 0, 0.5f + Math.max(0, -c) * 1.3f);
                t[TILT] = -0.28f * side;
            }
            default -> {
                // бег: локти согнуты, колено сгибается, когда нога идёт вперёд
                w = player.isSprinting() && player.isOnGround() ? 1 : 0;
                speed = 0.8f;
                float a = Math.min(1, player.limbAnimator.getSpeed());
                limb(t, RA, -s * 1.2f * a - 0.2f, 0, 0.12f, 1.5f);
                limb(t, LA, s * 1.2f * a - 0.2f, 0, -0.12f, 1.5f);
                limb(t, RL, s * 1.25f * a, 0, 0, 0.3f + Math.max(0, c) * 1.6f * a);
                limb(t, LL, -s * 1.25f * a, 0, 0, 0.3f + Math.max(0, -c) * 1.6f * a);
                t[LEAN] = -0.24f;
            }
        }

        prevWeight = weight;
        weight += (w - weight) * 0.35f;
        for (int i = 0; i < SIZE; i++) {
            prev[i] = cur[i];
            cur[i] += (t[i] - cur[i]) * speed;
        }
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
            if (BodyRenderer.rendering) return v; // тело от первого лица не наклоняем
            if (type == TransformType.POSITION) return new Vec3f(v.getX(), v.getY() + val(DROP) * w, v.getZ());
            if (type == TransformType.ROTATION) {
                float lean = val(LEAN) * w;
                if (state() == ParkourState.ROLL) { // кувырок через голову
                    lean -= MathHelper.TAU * MathHelper.clamp((rollTicks + td) / ROLL_TICKS, 0, 1);
                }
                return new Vec3f(v.getX() + lean, v.getY(), v.getZ() + val(TILT) * w);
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
        return switch (type) {
            case ROTATION -> new Vec3f(MathHelper.lerp(w, v.getX(), val(at)),
                    MathHelper.lerp(w, v.getY(), val(at + 1)),
                    MathHelper.lerp(w, v.getZ(), val(at + 2)));
            case BEND -> new Vec3f(0, val(at + 3) * w * (at >= RL ? KNEE : ELBOW), 0);
            case POSITION -> {
                // в висе плечи чуть шире, чтобы руки не входили в голову
                float out = state() == ParkourState.HANG && at < RL ? (at == RA ? -0.8f : 0.8f) * w : 0;
                yield new Vec3f(v.getX() + out, v.getY(), v.getZ());
            }
        };
    }
}
