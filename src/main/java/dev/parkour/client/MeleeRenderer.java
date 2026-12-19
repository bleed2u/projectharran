package dev.parkour.client;

import dev.parkour.melee.MeleeProfile;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Рука с оружием от первого лица. Позы считает MeleeAnim, здесь они только сглаживаются по времени кадра
 * и рисуются: сначала правая рука (из FirstPersonArms), потом оружие в кисти.
 */
public final class MeleeRenderer {
    private MeleeRenderer() {
    }

    private static final MeleeAnim.Pose cur = new MeleeAnim.Pose(), target = new MeleeAnim.Pose();
    private static boolean initialized;
    private static long lastNanos;
    /** Плечо относительно камеры, как в FirstPersonArms.fromShoulder. */
    private static final Vector3f SHOULDER = new Vector3f(0.38f, -0.75f, 0.1f);
    /** Хват: tools/import_bbmodel.py ставит место хвата в центр модели, дополнительный сдвиг не нужен. */
    private static final float GRIP_SHIFT = 0f;   // у импортированных моделей хват уже в центре (8, 8, 8)

    public static void render(float td, MatrixStack m, VertexConsumerProvider.Immediate vc, ClientPlayerEntity p, int light) {
        MinecraftClient mc = MinecraftClient.getInstance();
        MeleeProfile prof = MeleeController.profile;
        double time = (p.age + td) * 0.05;
        MeleeAnim.compute(target, prof, MeleeController.MACHINE, td, time);

        // подъём оружия при выборе предмета
        float e = MeleeAnim.ease(Math.min(1f, (MeleeController.equip + td) / MeleeController.EQUIP_TICKS));
        target.hy -= 0.75f * (1 - e);
        target.pitch += 25f * (1 - e);

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        if (!initialized || dt > 0.09f) { // первое включение или долгая пауза: без пролёта через экран
            cur.copyFrom(target);
            initialized = true;
        } else {
            cur.approach(target, 1 - (float) Math.exp(-dt * target.rate));
        }

        // качание при беге и шагах: в покое и блоке слабее, при ударах почти нет
        float bobK = switch (MeleeController.MACHINE.state) {
            case IDLE -> 1f;
            case BLOCK -> 0.35f;
            default -> 0.15f;
        };
        float a = MathHelper.lerp(td, CameraEffects.prevAmount, CameraEffects.amount);
        float ph = MathHelper.lerp(td, CameraEffects.prevPhase, CameraEffects.phase);
        float w = MathHelper.sin(ph);
        float run = MathHelper.clamp((a - 0.55f) / 0.45f, 0, 1);
        float bx = -0.07f * w * run * bobK;
        float by = (-Math.abs(MathHelper.cos(ph)) * a * 0.06f + 0.17f * w * run) * bobK;
        float bz = -0.17f * w * run * bobK;
        float bobPitch = -12f * w * run * bobK;
        float bobRoll = 3f * MathHelper.sin(ph) * a * bobK;

        Vector3f hand = new Vector3f(cur.hx + bx, cur.hy + by, cur.hz + bz);
        Vector3f dir = new Vector3f(hand).sub(SHOULDER).normalize();
        PlayerEntityRenderer renderer = (PlayerEntityRenderer) mc.getEntityRenderDispatcher().<ClientPlayerEntity>getRenderer(p);
        FirstPersonArms.draw(renderer, m, vc, p, light, 1, hand, dir, 0f);

        ItemStack stack = MeleeController.shownStack;
        if (target.weaponVisible && !stack.isEmpty()) {
            drawModel(m, vc, p, stack, light, hand, cur.yaw, cur.pitch + bobPitch, cur.roll + bobRoll, prof.scale);
        }
        vc.draw();
    }

    /** Рисует 3D-модель оружия: рукоять в точке кисти, клинок вдоль локальной оси +Y, затем поворот и размер. */
    static void drawModel(MatrixStack m, VertexConsumerProvider vc, ClientPlayerEntity p, ItemStack stack, int light,
                          Vector3f hand, float yaw, float pitch, float roll, float scale) {
        m.push();
        m.translate(hand.x, hand.y, hand.z);
        m.multiply(new Quaternionf().rotationYXZ((float) Math.toRadians(yaw), (float) Math.toRadians(pitch),
                (float) Math.toRadians(roll)));
        m.scale(scale, scale, scale);
        m.translate(0f, GRIP_SHIFT, 0f);
        MinecraftClient.getInstance().getItemRenderer().renderItem(p, stack, ModelTransformationMode.NONE, false, m, vc,
                p.getWorld(), light, OverlayTexture.DEFAULT_UV, p.getId());
        m.pop();
    }

    /**
     * Оружие в правой руке во время паркура (подкат, кувырок, прыжок через препятствие, бег по стене).
     * Поза зависит от состояния. Для висения и подтягивания руки заняты, там оружия нет.
     */
    static void drawHeld(MatrixStack m, VertexConsumerProvider vc, ClientPlayerEntity p, int light, Vector3f hand,
                         dev.parkour.ParkourState st) {
        ItemStack stack = p.getMainHandStack();
        if (stack.isEmpty() || !MeleeController.holding(p)) return;
        MeleeProfile prof = ((dev.parkour.melee.MeleeWeaponItem) stack.getItem()).profile;
        float pitch, roll, yaw = 0f;
        switch (st) {
            case SLIDE -> { pitch = -50f; roll = -10f; }
            case ROLL -> { pitch = -70f; roll = 20f; }
            case VAULT -> { pitch = -60f; roll = 10f; yaw = -8f; }
            case WALLRUN -> { pitch = -30f; roll = 8f; }
            default -> { return; }
        }
        drawModel(m, vc, p, stack, light, hand, yaw, pitch, roll, prof.scale);
    }
}
