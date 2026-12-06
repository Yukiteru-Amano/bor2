package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.McFriend;
import net.donila.friend.face.Peeper;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class PeeperRenderer extends HumanoidMobRenderer<Peeper, AvatarRenderState, PlayerModel> {
   private static final Identifier SKIN = McFriend.id("textures/entity/borya2.png");

   public PeeperRenderer(Context context) {
      super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5F);
   }

   @Override
   public AvatarRenderState createRenderState() {
      return new AvatarRenderState();
   }

   @Override
   public Identifier getTextureLocation(AvatarRenderState state) {
      return SKIN;
   }
}
