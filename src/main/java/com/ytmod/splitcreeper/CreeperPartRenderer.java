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
import net.minecraft.util.math.vector.Vector3f;

public class CreeperPartRenderer extends EntityRenderer<CreeperPartEntity> {
    private static final ResourceLocation TEXTURE = new ResourceLocation("textures/entity/creeper/creeper.png");
    private final ModelRenderer head = box(0, 0, 8, 8, 8);
    private final ModelRenderer body = box(16, 16, 8, 12, 4);
    private final ModelRenderer leg = box(0, 16, 4, 6, 4);

    public CreeperPartRenderer(EntityRendererManager manager) {
        super(manager);
    }

    private static ModelRenderer box(int u, int v, int w, int h, int d) {
        ModelRenderer part = new ModelRenderer(64, 32, u, v);
        part.addBox(-w / 2F, -h, -d / 2F, w, h, d);
        part.setPos(0, 24, 0);
        return part;
    }

    @Override
    public void render(CreeperPartEntity e, float yaw, float partial, MatrixStack stack, IRenderTypeBuffer buffer, int light) {
        stack.pushPose();
        float size = e.isGiant() ? 1.8F : 1.0F;
        stack.scale(size, size, size);
        stack.mulPose(Vector3f.YP.rotationDegrees(180 - e.yRot));
        stack.scale(-1, -1, 1);
        stack.translate(0, -1.5, 0);

        ModelRenderer model = e.getKind() == 0 ? head : e.getKind() == 1 ? body : leg;
        model.zRot = (float) Math.sin((e.tickCount + partial) * 0.5F + e.getKind()) * 0.2F;

        boolean flash = e.getFuse() >= 0 && (e.getFuse() / 4) % 2 == 0;
        int overlay = OverlayTexture.pack(OverlayTexture.u(flash ? 1.0F : 0.0F), OverlayTexture.v(false));
        IVertexBuilder builder = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        model.render(stack, builder, light, overlay);
        stack.popPose();
        super.render(e, yaw, partial, stack, buffer, light);
    }

    @Override
    public ResourceLocation getTextureLocation(CreeperPartEntity e) {
        return TEXTURE;
    }
}
