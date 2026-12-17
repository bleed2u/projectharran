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
import net.minecraft.util.math.RotationAxis;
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
    /** Хват: в спрайте рукоять в пикселе (2.5, 13.5) из 16, то есть на (-0.344, -0.344) от центра. */
    private static final float GRIP = 0.344f;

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

        Vector3f hand = new Vector3f(cur.hx, cur.hy, cur.hz);
        Vector3f dir = new Vector3f(hand).sub(SHOULDER).normalize();
        PlayerEntityRenderer renderer = (PlayerEntityRenderer) mc.getEntityRenderDispatcher().<ClientPlayerEntity>getRenderer(p);
        FirstPersonArms.draw(renderer, m, vc, p, light, 1, hand, dir, 0f);

        ItemStack stack = MeleeController.shownStack;
        if (target.weaponVisible && !stack.isEmpty()) {
            m.push();
            m.translate(cur.hx, cur.hy, cur.hz);
            m.multiply(new Quaternionf().rotationYXZ((float) Math.toRadians(cur.yaw), (float) Math.toRadians(cur.pitch),
                    (float) Math.toRadians(cur.roll)));
            float s = prof.scale;
            m.scale(s, s, s);
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(45f));   // диагональ спрайта -> вверх
            m.translate(GRIP, GRIP, 0f);                                // рукоять в точку кисти
            mc.getItemRenderer().renderItem(p, stack, ModelTransformationMode.NONE, false, m, vc, p.getWorld(), light,
                    OverlayTexture.DEFAULT_UV, p.getId());
            m.pop();
        }
        vc.draw();
    }
}
