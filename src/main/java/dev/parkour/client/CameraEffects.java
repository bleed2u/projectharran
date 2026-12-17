package dev.parkour.client;

import dev.parkour.ParkourState;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

/** Наклоны, шаги, просадка при приземлении. Считается по тикам, рисуется с интерполяцией. */
public final class CameraEffects {
    public static float phase, prevPhase, amount, prevAmount;
    private static float roll, prevRoll, dip, prevDip, dipVel, lean, prevLean;
    private static boolean wasGround = true;
    private static double fallSpeed;

    public static void tick(ClientPlayerEntity p) {
        ParkourController c = ParkourController.INSTANCE;
        prevPhase = phase; prevAmount = amount; prevRoll = roll; prevDip = dip; prevLean = lean;

        double dx = p.getX() - p.prevX, dz = p.getZ() - p.prevZ;
        float speed = (float) Math.sqrt(dx * dx + dz * dz);
        boolean stepping = (p.isOnGround() && c.state == ParkourState.NONE) || c.state == ParkourState.WALLRUN;
        float target = stepping ? MathHelper.clamp(speed / (float) ParkourConfig.RUN_SPEED, 0, 1.2f) : 0;
        amount += (target - amount) * 0.25f;
        if (stepping) phase += Math.min(speed, 0.4f) * 2.3f; // PI = один шаг

        float rollTarget = -2.0f * p.input.movementSideways;
        float leanTarget = 0;
        switch (c.state) {
            case WALLRUN -> rollTarget = 12f * c.wallSide;
            case SLIDE -> { rollTarget = -6f; leanTarget = -2f; }
            case VAULT -> { float s = MathHelper.sin(Math.min(1, c.ticks / 9f) * MathHelper.PI); rollTarget = 9f * s; leanTarget = 8f * s; }
            case PULLUP -> leanTarget = 14f * MathHelper.sin(Math.min(1, c.ticks / 11f) * MathHelper.PI);
            case CLIMB -> { rollTarget = 2.5f * MathHelper.sin(c.ticks * 0.9f); leanTarget = -5f; }
            case ROLL -> rollTarget = 0;
            default -> { }
        }
        roll += (rollTarget - roll) * 0.2f;
        lean += (leanTarget - lean) * 0.3f;

        if (p.isOnGround() && !wasGround && fallSpeed < -0.3) dipVel += (float) Math.min(9, -fallSpeed * 8);
        wasGround = p.isOnGround();
        fallSpeed = p.getY() - p.prevY;
        dipVel += -dip * 0.25f;
        dipVel *= 0.65f;
        dip += dipVel;
    }

    public static float roll(float td) {
        float step = MathHelper.sin(MathHelper.lerp(td, prevPhase, phase));
        float a = MathHelper.lerp(td, prevAmount, amount);
        return (MathHelper.lerp(td, prevRoll, roll) + step * a * a * 1.1f * ParkourConfig.CAMERA_SHAKE
                + MeleeController.cameraRoll(td)) * ParkourConfig.CAMERA_TILT;
    }

    /** Положительное значение опускает взгляд. */
    public static float pitch(float td) {
        float ph = MathHelper.lerp(td, prevPhase, phase);
        float a = MathHelper.lerp(td, prevAmount, amount);
        float bob = Math.abs(MathHelper.sin(ph)) * a * a * 1.4f * ParkourConfig.CAMERA_SHAKE;
        ParkourController c = ParkourController.INSTANCE;
        if (c.state == ParkourState.ROLL) { // полный оборот взгляда вперёд
            float t = MathHelper.clamp((c.ticks + td) / ParkourConfig.ROLL_TICKS, 0, 1);
            bob += ParkourConfig.ROLL_CAMERA_SPIN
                    ? 360f * t * t * (3 - 2 * t)
                    : 35f * MathHelper.sin(t * MathHelper.PI);
        }
        return bob + MathHelper.lerp(td, prevDip, dip) + MathHelper.lerp(td, prevLean, lean) + MeleeController.cameraPitch(td);
    }
}
