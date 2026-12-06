package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.McFriend;
import net.donila.friend.face.Peeper;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class PeeperRenderer extends HumanoidMobRenderer<Peeper, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
   private static final Identifier SKIN = McFriend.id("textures/entity/borya2.png");

   public PeeperRenderer(Context context) {
      super(context, new HumanoidModel<HumanoidRenderState>(context.bakeLayer(ModelLayers.PLAYER_SLIM)), 0.5F);
   }

   @Override
   public HumanoidRenderState createRenderState() {
      return new HumanoidRenderState();
   }

   @Override
   public Identifier getTextureLocation(HumanoidRenderState state) {
      return SKIN;
   }
}
