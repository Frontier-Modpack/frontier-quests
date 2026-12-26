package dev.carb.frontierquests.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.carb.frontierquests.find.QuestDropEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/** The quest's item icon, with an outlined yellow ! visible only to its intended owner. */
public final class QuestDropRenderer extends EntityRenderer<QuestDropEntity> {
    public QuestDropRenderer(EntityRendererProvider.Context context) { super(context); }

    @Override
    public void render(QuestDropEntity entity, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = entity.tickCount + partial;
        float bob = (float) Math.sin(age / 10f) * .08f;
        pose.pushPose();
        pose.translate(0, .2f + bob, 0);
        pose.mulPose(Axis.YP.rotationDegrees(age * 3));
        Minecraft mc = Minecraft.getInstance();
        mc.getItemRenderer().renderStatic(entity.icon(), ItemDisplayContext.GROUND, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, entity.level(), entity.getId());
        pose.popPose();
        if (mc.player != null && entity.owner().filter(id -> id.equals(mc.player.getUUID())).isPresent()) {
            pose.pushPose();
            pose.translate(0, .8f + bob, 0);
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.scale(.06f, -.06f, .06f);
            var text = Component.literal("!").getVisualOrderText();
            mc.font.drawInBatch8xOutline(text, -mc.font.width(text) / 2f, -mc.font.lineHeight / 2f,
                    0xFFE040, 0x3A2A00, pose.last().pose(), buffers, LightTexture.FULL_BRIGHT);
            pose.popPose();
        }
        super.render(entity, yaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(QuestDropEntity entity) { return TextureAtlas.LOCATION_BLOCKS; }
}
