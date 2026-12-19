package dev.parkour.mixin.client;

import dev.parkour.client.ItemLanding;
import dev.parkour.melee.MeleeWeaponItem;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.BakedModel;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Физика предметов: в воздухе предмет кувыркается, упав, плавно ложится плашмя (блоки стоят), без парения.
 * Поворот при приземлении замораживается и за 6 тиков перетекает в положение покоя со случайным курсом.
 */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererMixin {
    @Shadow @Final private ItemRenderer itemRenderer;

    private static float hash(int id, int k) {
        int h = id * 73856093 ^ k * 19349663;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0xFFFF) / 65535f;
    }

    private static float wrap(float a, float to) {
        return to + MathHelper.wrapDegrees(a - to);
    }

    @Inject(method = "render(Lnet/minecraft/entity/ItemEntity;FFLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/VertexConsumerProvider;I)V",
            at = @At("HEAD"), cancellable = true)
    private void parkour$physics(ItemEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vc, int light,
                                 CallbackInfo ci) {
        ItemStack stack = e.getStack();
        if (stack.isEmpty()) return;
        BakedModel model = itemRenderer.getModel(stack, e.getWorld(), null, e.getId());
        float sy = model.getTransformation().getTransformation(ModelTransformationMode.GROUND).scale.y();
        boolean block = stack.getItem() instanceof BlockItem;
        boolean weapon = stack.getItem() instanceof MeleeWeaponItem;

        float t = e.age + td;
        int id = e.getId();
        // положение покоя
        float restX = block ? 0f : -90f;
        float restY = hash(id, 1) * 360f;
        float restH = block ? sy * 0.5f : weapon ? 0.05f : 0.03f;
        // положение в воздухе: кувырок вокруг трёх осей, скорость случайная для каждого предмета
        float airX = t * (9f + 14f * hash(id, 2));
        float airY = t * (6f + 10f * hash(id, 3)) + restY;
        float airZ = t * (4f + 9f * hash(id, 4));
        float airH = 0.25f * sy + 0.1f;

        ItemLanding st = ItemLanding.of(e);
        boolean ground = e.isOnGround() && !e.isTouchingWater();
        if (ground && !st.ground) {
            st.land = t;
            st.fx = airX;
            st.fy = airY;
            st.fz = airZ;
        }
        st.ground = ground;

        float rx, ry, rz, h;
        if (ground) {
            float k = MathHelper.clamp((t - st.land) / 6f, 0f, 1f);
            k = k * k * (3 - 2 * k);
            rx = MathHelper.lerp(k, st.fx, wrap(restX, st.fx));
            ry = MathHelper.lerp(k, st.fy, wrap(restY, st.fy));
            rz = MathHelper.lerp(k, st.fz, wrap(0f, st.fz));
            h = MathHelper.lerp(k, airH, restH);
            if (block) h = restH;
        } else {
            rx = airX;
            ry = airY;
            rz = airZ;
            h = airH;
            if (e.isTouchingWater()) { // в воде кувыркается медленно и покачивается
                h += MathHelper.sin(t / 8f) * 0.04f;
            }
        }

        int n = stack.getCount() > 48 ? 5 : stack.getCount() > 32 ? 4 : stack.getCount() > 16 ? 3 : stack.getCount() > 1 ? 2 : 1;
        for (int i = 0; i < n; i++) {
            m.push();
            if (i == 0) {
                m.translate(0, h, 0);
            } else {
                m.translate((hash(id, 10 + i) - 0.5f) * 0.14f, h + 0.02f * i, (hash(id, 20 + i) - 0.5f) * 0.14f);
            }
            m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry));
            m.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
            m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz));
            itemRenderer.renderItem(stack, ModelTransformationMode.GROUND, light, OverlayTexture.DEFAULT_UV, m, vc,
                    e.getWorld(), id);
            m.pop();
        }
        ci.cancel();
    }
}
