package com.ytmod.splitcreeper;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererManager;
import net.minecraft.client.renderer.model.ModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.math.vector.Vector3f;

public class LavaHandRenderer extends EntityRenderer<LavaHandEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/block/magma.png");
    private final ModelRenderer arm = new ModelRenderer(64, 192, 0, 0);
    private final ModelRenderer hand = new ModelRenderer(64, 192, 0, 0);

    public LavaHandRenderer(EntityRendererManager manager) {
        super(manager);
        arm.addBox(-3, -3, 0, 6, 6, 6);
        hand.addBox(-6, -6, -2, 12, 12, 4);   // palm
        hand.addBox(-6, 4, -10, 2, 2, 8);     // fingers
        hand.addBox(-2, 5, -11, 2, 2, 9);
        hand.addBox(2, 5, -11, 2, 2, 9);
        hand.addBox(5, 3, -9, 2, 2, 7);
        hand.addBox(-2, -7, -8, 3, 2, 6);     // thumb
    }

    @Override
    public void render(LavaHandEntity e, float yaw, float partial, MatrixStack stack, IRenderTypeBuffer buffer, int light) {
        Vector3d v = Vector3d.atCenterOf(e.getAnchor()).subtract(e.getPosition(partial));
        double length = v.length();
        if (length < 0.05) return;
        IVertexBuilder builder = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int glow = 15728880;

        stack.pushPose();
        stack.mulPose(Vector3f.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(v.x, v.z))));
        stack.mulPose(Vector3f.XP.rotationDegrees((float) -Math.toDegrees(Math.asin(v.y / length))));
        hand.render(stack, builder, glow, OverlayTexture.NO_OVERLAY);
        for (double d = 0; d < length; d += 0.34) {
            stack.pushPose();
            double wave = Math.sin(d * 2.0 + (e.tickCount + partial) * 0.4) * 0.12 * Math.min(1.0, d);
            stack.translate(wave, 0, d);
            arm.render(stack, builder, glow, OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
        stack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(LavaHandEntity e) {
        return TEXTURE;
    }
}
