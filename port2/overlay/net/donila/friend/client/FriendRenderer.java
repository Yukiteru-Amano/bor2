package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.entity.FriendEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class FriendRenderer extends HumanoidMobRenderer<FriendEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
   private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png");

   public FriendRenderer(Context context) {
      super(context, new HumanoidModel<HumanoidRenderState>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
   }

   @Override
   public HumanoidRenderState createRenderState() {
      return new HumanoidRenderState();
   }

   @Override
   public Identifier getTextureLocation(HumanoidRenderState state) {
      return TEXTURE;
   }
}
