package dev.parkour.client;

import dev.parkour.ParkourState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/** Рисует тело игрока без головы в виде от первого лица. */
public final class BodyRenderer {
    /** true только пока рисуется наше тело: по этому флагу миксины прячут части модели. */
    public static boolean rendering, hideLeftArm, hideRightArm;

    public static void register() {
        WorldRenderEvents.AFTER_ENTITIES.register(BodyRenderer::render);
    }

    private static void render(WorldRenderContext ctx) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientPlayerEntity p = mc.player;
        if (p == null || ctx.consumers() == null || ctx.camera().isThirdPerson() || ctx.camera().getFocusedEntity() != p
                || p.isSpectator() || p.isInvisible() || p.isSleeping() || p.isFallFlying() || p.isTouchingWater()
                || ParkourController.INSTANCE.state == ParkourState.ROLL) return;

        ParkourController c = ParkourController.INSTANCE;
        float td = ctx.tickDelta();

        boolean armsInFront = FirstPersonArms.shouldReplaceHands(p);
        boolean main = armsInFront || p.handSwinging || !p.getMainHandStack().isEmpty();
        boolean off = armsInFront || !p.getOffHandStack().isEmpty();
        boolean rightHanded = p.getMainArm() == Arm.RIGHT;
        hideRightArm = rightHanded ? main : off;
        hideLeftArm = rightHanded ? off : main;

        // тело смотрит по взгляду, а в висе и на подъёме остаётся лицом к стене
        boolean onLedge = (c.state == ParkourState.HANG || c.state == ParkourState.PULLUP
                || c.state == ParkourState.VAULT) && c.ledge != null;
        float yaw = onLedge ? c.ledge.dir().asRotation() : p.getYaw(td);

        boolean slide = c.state == ParkourState.SLIDE;
        double back = onLedge ? 0.15 : slide ? 0.1 : 0.28;
        Vec3d forward = Vec3d.fromPolar(0, yaw);
        Vec3d cam = ctx.camera().getPos();
        double x = MathHelper.lerp(td, p.lastRenderX, p.getX()) - cam.x - forward.x * back;
        double y = MathHelper.lerp(td, p.lastRenderY, p.getY()) - cam.y - (slide ? 0.55 : 0);
        double z = MathHelper.lerp(td, p.lastRenderZ, p.getZ()) - cam.z - forward.z * back;

        float body = p.bodyYaw, prevBody = p.prevBodyYaw, head = p.headYaw, prevHead = p.prevHeadYaw;
        p.bodyYaw = p.prevBodyYaw = p.headYaw = p.prevHeadYaw = yaw;
        rendering = true;
        try {
            EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
            d.render(p, x, y, z, yaw, td, ctx.matrixStack(), ctx.consumers(), d.getLight(p, td));
        } finally {
            rendering = false;
            p.bodyYaw = body;
            p.prevBodyYaw = prevBody;
            p.headYaw = head;
            p.prevHeadYaw = prevHead;
        }
    }
}
