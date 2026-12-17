package dev.parkour.client;

import dev.parkour.melee.ThrownWeaponEntity;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.item.ItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;

/** Брошенное оружие кувыркается в полёте. */
public class ThrownWeaponRenderer extends EntityRenderer<ThrownWeaponEntity> {
    private final ItemRenderer items;

    public ThrownWeaponRenderer(EntityRendererFactory.Context ctx) {
        super(ctx);
        this.items = ctx.getItemRenderer();
    }

    @Override
    public void render(ThrownWeaponEntity e, float yaw, float td, MatrixStack m, VertexConsumerProvider vc, int light) {
        m.push();
        // ось +X смотрит по полёту, спрайт лежит в плоскости XY и крутится вокруг Z, как кувыркающийся нож
        m.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(MathHelper.lerp(td, e.prevYaw, e.getYaw()) - 90f));
        m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-(e.age + td) * 55f));
        m.scale(1.5f, 1.5f, 1.5f);
        items.renderItem(e.getStack(), ModelTransformationMode.GROUND, light, OverlayTexture.DEFAULT_UV, m, vc, e.getWorld(), e.getId());
        m.pop();
        super.render(e, yaw, td, m, vc, light);
    }

    @Override
    public Identifier getTexture(ThrownWeaponEntity entity) {
        return SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE;
    }
}
