package dev.parkour.client;

import dev.parkour.ParkourState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Процедурные руки. Поза руки = где кисть (x вправо, y вверх, z назад)
 * и куда направлено предплечье. Так анимации легко править.
 */
public final class FirstPersonArms {
    private static final Vector3f[] smooth = { new Vector3f(0.45f, -0.9f, -0.5f), new Vector3f(-0.45f, -0.9f, -0.5f) };
    private static final Vector3f[] smoothDir = { new Vector3f(0, 0, -1), new Vector3f(0, 0, -1) };
    private static long lastNanos;

    public static boolean shouldReplaceHands(ClientPlayerEntity p) {
        ParkourController c = ParkourController.INSTANCE;
        if (p.isInvisible()) return false;
        if (c.state != ParkourState.NONE || c.leaping || c.boosting) return true;
        boolean empty = p.getMainHandStack().isEmpty() && p.getOffHandStack().isEmpty();
        return empty && !p.handSwinging && CameraEffects.amount > 0.6f;
    }

    /** При ходьбе с пустыми руками перед камерой ничего нет. */
    public static boolean shouldHideHands(ClientPlayerEntity p) {
        return p.getMainHandStack().isEmpty() && p.getOffHandStack().isEmpty() && !p.handSwinging;
    }

    public static void render(float td, MatrixStack m, VertexConsumerProvider.Immediate vc,
                              ClientPlayerEntity p, int light) {
        ParkourController c = ParkourController.INSTANCE;
        MinecraftClient mc = MinecraftClient.getInstance();
        PlayerEntityRenderer renderer = (PlayerEntityRenderer) mc.getEntityRenderDispatcher().<ClientPlayerEntity>getRenderer(p);

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        float blend = 1 - (float) Math.exp(-dt * 22);
        float time = c.ticks + td;
        float phase = MathHelper.lerp(td, CameraEffects.prevPhase, CameraEffects.phase);

        for (int i = 0; i < 2; i++) {
            int s = i == 0 ? 1 : -1;   // +1 правая, -1 левая
            Vector3f hand;
            Vector3f dir = new Vector3f(-0.18f * s, 0.45f, -0.9f);
            float twist = 0.25f * s;
            switch (c.state) {
                case VAULT -> {
                    if (s < 0) { // левая упирается в блок и остаётся на нём
                        hand = onLedge(mc, c, 0.2, 0.25);
                        dir = fromShoulder(hand, s);
                    } else {     // правая уходит в сторону для баланса
                        hand = new Vector3f(0.65f, -0.25f, -0.65f);
                        dir.set(0.55f, 0.25f, -0.8f);
                    }
                }
                case HANG -> {
                    float turn = MathHelper.wrapDegrees(p.getYaw() - c.ledge.dir().asRotation());
                    if (Math.abs(turn) > 100) {
                        if (s == (turn < 0 ? -1 : 1)) { // свободная рука тянется вперёд, к новому краю
                            hand = new Vector3f(0.22f * s, -0.2f + 0.02f * MathHelper.sin((p.age + td) * 0.15f), -0.85f);
                            dir.set(-0.12f * s, 0.2f, -1f);
                        } else {                        // другая держится позади сбоку
                            hand = new Vector3f(0.68f * s, -0.2f, -0.55f);
                            dir.set(0.75f * s, 0.25f, -0.45f);
                        }
                        break;
                    }
                    float move = Math.signum(p.input.movementSideways);
                    float lift = move != 0 ? Math.max(0, MathHelper.sin((p.age + td) * 0.7f) * s) * 0.08f : 0;
                    hand = onLedge(mc, c, 0.08, -s * 0.3);
                    hand.y += lift;
                    dir = fromShoulder(hand, s);
                }
                case PULLUP -> {
                    hand = onLedge(mc, c, 0.15, -s * 0.32);
                    dir = fromShoulder(hand, s);
                }
                case SWING -> { // обе руки наверху держатся за перекладину
                    Vec3d lk = Vec3d.fromPolar(0, p.getYaw());
                    double along = c.swingDir.x * lk.x + c.swingDir.z * lk.z;
                    float z = MathHelper.clamp(-0.12f + (float) (0.5 * along * Math.sin(c.swingAngle)), -0.85f, 0.2f);
                    hand = new Vector3f(0.28f * s, (float) (2.0 * Math.cos(c.swingAngle) - 1.62) - 0.02f, z);
                    dir.set(-0.05f * s, 0.95f, -0.3f);
                }
                case CLIMB -> {
                    float w = MathHelper.sin(time * 0.75f) * s;
                    hand = new Vector3f(0.33f * s, -0.02f + 0.28f * w, -0.68f);
                    dir.set(-0.05f * s, 0.95f, -0.3f);
                }
                case ROLL -> { // руки прижаты перед грудью
                    hand = new Vector3f(0.18f * s, -0.3f, -0.55f);
                    dir.set(-0.6f * s, 0.3f, -0.6f);
                }
                case SLIDE -> {
                    if (s < 0) { // левая скользит по земле
                        hand = new Vector3f(-0.58f, -0.45f, -0.55f);
                        dir.set(-0.45f, -0.35f, -0.82f);
                    } else {
                        hand = new Vector3f(0.55f, -0.22f, -0.72f);
                        dir.set(0.25f, 0.35f, -0.9f);
                    }
                }
                case WALLRUN -> {
                    if (s == -c.wallSide) { // рука со стороны стены касается её
                        hand = new Vector3f(0.62f * s, -0.08f + 0.04f * MathHelper.sin(phase * 2), -0.65f);
                        dir.set(0.55f * s, 0.55f, -0.62f);
                    } else {
                        float w = MathHelper.sin(phase);
                        hand = new Vector3f(0.42f * s, -0.4f + 0.12f * w, -0.65f - 0.12f * w);
                    }
                }
                default -> {
                  if (c.leaping || c.boosting) { // быстрый бег и полёт: руки гребут по кругу, как при падении
                    float ph = time * (c.leaping ? 0.45f : 0.6f) + (s > 0 ? 0f : MathHelper.PI);
                    hand = new Vector3f(0.5f * s, -0.42f + 0.3f * MathHelper.sin(ph), -0.62f - 0.34f * MathHelper.cos(ph));
                    dir = fromShoulder(hand, s);
                  } else {
                    // бег: кисти по очереди выходят вперёд-вверх из нижних углов
                    float a = Math.min(1, MathHelper.lerp(td, CameraEffects.prevAmount, CameraEffects.amount));
                    float w = MathHelper.sin(phase) * s;
                    float run = MathHelper.clamp((a - 0.55f) / 0.45f, 0, 1);
                    hand = new Vector3f(s * (0.44f - 0.07f * w),
                            -0.78f + run * (0.34f + 0.17f * w), -0.62f - 0.17f * w);
                    dir.set(-0.3f * s, 0.55f + 0.25f * w, -0.75f);
                  }
                }
            }
            // плавный переход между позами; на краю рука приклеена к блоку
            boolean planted = (c.state == ParkourState.HANG || c.state == ParkourState.PULLUP)
                    && (c.state == ParkourState.PULLUP
                        || Math.abs(MathHelper.wrapDegrees(p.getYaw() - c.ledge.dir().asRotation())) <= 100);
            smooth[i].lerp(hand, planted && time > 4 ? 1 : blend);
            smoothDir[i].lerp(dir.normalize(), blend).normalize();
            draw(renderer, m, vc, p, light, s, smooth[i], smoothDir[i], twist);
            if (s > 0) MeleeRenderer.drawHeld(m, vc, p, light, smooth[i], c.state);   // оружие остаётся в правой руке
        }
        vc.draw();
    }

    /** Точка на краю блока, переведённая из мира в пространство камеры. */
    private static Vector3f onLedge(MinecraftClient mc, ParkourController c, double depth, double side) {
        Camera cam = mc.gameRenderer.getCamera();
        // край берётся относительно игрока; при перепрыге смещение идёт от оси движения
        Vec3d point = c.ledge.at(cam.getPos(), depth, side, c.ledge.top() + 0.06);
        Vec3d rel = point.subtract(cam.getPos());
        Vector3f v = new Vector3f((float) rel.x, (float) rel.y, (float) rel.z)
                .rotateY((float) Math.toRadians(cam.getYaw() + 180))
                .rotateX((float) Math.toRadians(cam.getPitch()));
        // руки рисуются с FOV 70, мир с FOV игрока
        float k = (float) (Math.tan(Math.toRadians(35)) / Math.tan(Math.toRadians(mc.options.getFov().getValue() / 2.0)));
        v.x *= k;
        v.y *= k;
        float len = v.length();
        if (len > 1.1f) v.mul(1.1f / len);
        if (v.z > -0.25f) v.z = -0.25f;
        return v;
    }

    private static Vector3f fromShoulder(Vector3f hand, int s) {
        return new Vector3f(hand).sub(0.38f * s, -0.75f, 0.1f);
    }

    static void draw(PlayerEntityRenderer renderer, MatrixStack m, VertexConsumerProvider vc,
                             ClientPlayerEntity p, int light, int s, Vector3f hand, Vector3f dir, float twist) {
        m.push();
        m.translate(hand.x, hand.y, hand.z);
        m.multiply(new Quaternionf().rotationTo(0, 1, 0, dir.x, dir.y, dir.z).rotateY(twist));
        // в модели кисть правой руки находится в (-6/16, 12/16, 0), левой в (+6/16, 12/16, 0)
        m.translate(0.375f * s, -0.75f, 0);
        if (s > 0) renderer.renderRightArm(m, vc, light, p);
        else renderer.renderLeftArm(m, vc, light, p);
        m.pop();
    }
}
