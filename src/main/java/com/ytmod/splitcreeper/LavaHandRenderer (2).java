package com.ytmod.splitcreeper;

import com.mojang.blaze3d.matrix.MatrixStack;
import com.mojang.blaze3d.vertex.IVertexBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.IRenderTypeBuffer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererManager;
import net.minecraft.client.renderer.model.ModelRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.NativeImage;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.vector.Vector3d;
import net.minecraft.util.math.vector.Vector3f;

import java.util.Random;

public class LavaHandRenderer extends EntityRenderer<LavaHandEntity> {
    private static ResourceLocation texture;
    private final ModelRenderer box = new ModelRenderer(64, 64, 0, 0);

    public LavaHandRenderer(EntityRendererManager manager) {
        super(manager);
        box.addBox(-4, -4, 0, 8, 8, 8);
    }

    // Charred black rock with glowing lava cracks, drawn in code
    private static ResourceLocation texture() {
        if (texture != null) return texture;
        NativeImage img = new NativeImage(64, 64, false);
        Random r = new Random(7);
        for (int x = 0; x < 64; x++) {
            for (int y = 0; y < 64; y++) {
                int g = 22 + r.nextInt(30);
                img.setPixelRGBA(x, y, color(g + 12, g, g - 4));
            }
        }
        for (int i = 0; i < 70; i++) {
            int x = r.nextInt(64), y = r.nextInt(64);
            for (int k = 0; k < 10; k++) {
                img.setPixelRGBA(x, y, color(255, 70 + r.nextInt(130), 0));
                x = (x + r.nextInt(3) - 1) & 63;
                y = (y + r.nextInt(3) - 1) & 63;
            }
        }
        texture = Minecraft.getInstance().getTextureManager().register("lava_hand", new DynamicTexture(img));
        return texture;
    }

    // NativeImage stores pixels as alpha, blue, green, red
    private static int color(int r, int g, int b) {
        return 0xFF000000 | (b << 16) | (g << 8) | r;
    }

    // Draws one rock piece from a to b
    private void bone(MatrixStack stack, IVertexBuilder builder, Vector3d a, Vector3d b, double width, double height) {
        Vector3d v = b.subtract(a);
        double length = v.length();
        if (length < 0.01) return;
        stack.pushPose();
        stack.translate(a.x, a.y, a.z);
        stack.mulPose(Vector3f.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(v.x, v.z))));
        stack.mulPose(Vector3f.XP.rotationDegrees((float) -Math.toDegrees(Math.asin(v.y / length))));
        stack.scale((float) (width * 2), (float) (height * 2), (float) (length * 2.15));
        box.render(stack, builder, 15728880, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    // Three jointed segments ending in a claw, curling toward "down"
    private void finger(MatrixStack stack, IVertexBuilder builder, Vector3d start, Vector3d dir, Vector3d down, double curl, double size) {
        Vector3d from = start;
        double[] lengths = {0.36, 0.3, 0.26};
        for (int k = 0; k < 3; k++) {
            double angle = curl * (k + 0.3);
            Vector3d d = dir.scale(Math.cos(angle)).add(down.scale(Math.sin(angle))).normalize();
            Vector3d to = from.add(d.scale(lengths[k] * size));
            double w = (0.17 - k * 0.045) * size;
            bone(stack, builder, from, to, w, w);
            from = to;
        }
    }

    @Override
    public void render(LavaHandEntity e, float yaw, float partial, MatrixStack stack, IRenderTypeBuffer buffer, int light) {
        Vector3d root = Vector3d.atCenterOf(e.getAnchor()).subtract(e.getPosition(partial));
        if (root.length() < 0.2) return;
        float time = e.tickCount + partial;
        IVertexBuilder builder = buffer.getBuffer(RenderType.entityCutoutNoCull(texture()));

        // A curved, twisting arm from the lava to the wrist
        // Goes up out of the lava first, then arches toward the player without wobbling
        double flat = Math.sqrt(root.x * root.x + root.z * root.z);
        Vector3d bend = new Vector3d(root.x * 0.5, root.y * 0.5 + Math.min(1.3, flat * 0.25), root.z * 0.5);
        Vector3d from = root;
        for (int i = 1; i <= 12; i++) {
            double t = i / 12.0;
            Vector3d to = root.scale((1 - t) * (1 - t)).add(bend.scale(2 * t * (1 - t)));
            double w = 0.85 - 0.45 * t + (i % 3 == 0 ? 0.12 : 0);
            bone(stack, builder, from, to, w, w * 0.85);
            from = to;
        }

        // The hand continues in the direction of the arm
        Vector3d forward = bend.scale(-1).normalize();
        Vector3d side = forward.cross(new Vector3d(0, 1, 0));
        if (side.length() < 0.35) {
            // Hand pointing straight up: turn the palm to the player
            Vector3d look = Minecraft.getInstance().player.getPosition(partial).subtract(e.getPosition(partial));
            side = new Vector3d(look.x, 0, look.z).normalize().cross(forward);
        }
        side = side.normalize();
        Vector3d down = forward.cross(side).normalize();
        Vector3d knuckles = forward.scale(0.6);
        for (int i = 0; i < 4; i++) {
            bone(stack, builder, Vector3d.ZERO, knuckles.add(side.scale((i - 1.5) * 0.22)), 0.27, 0.27);
        }

        double curl = 0.2 + 0.12 * Math.sin(time * 0.12);
        for (int i = 0; i < 4; i++) {
            double offset = (i - 1.5) * 0.22;
            Vector3d dir = forward.add(side.scale(offset * 0.7)).normalize();
            finger(stack, builder, knuckles.add(side.scale(offset)), dir, down, curl, i == 0 || i == 3 ? 0.85 : 1.0);
        }
        Vector3d thumb = forward.scale(0.2).add(side.scale(0.4));
        finger(stack, builder, thumb, forward.add(side).normalize(), down, curl, 0.9);
    }

    @Override
    public ResourceLocation getTextureLocation(LavaHandEntity e) {
        return texture();
    }
}
