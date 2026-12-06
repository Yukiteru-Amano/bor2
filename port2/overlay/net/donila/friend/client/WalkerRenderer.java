package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.entity.WalkerEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class WalkerRenderer extends HumanoidMobRenderer<WalkerEntity, AvatarRenderState, PlayerModel> {
   private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/player/slim/alex.png");
   private final Identifier skin;

   public WalkerRenderer(Context context) {
      this(context, TEXTURE);
   }

   protected WalkerRenderer(Context context, Identifier skin) {
      super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5F);
      this.skin = skin;
   }

   @Override
   public AvatarRenderState createRenderState() {
      return new AvatarRenderState();
   }

   @Override
   public Identifier getTextureLocation(AvatarRenderState state) {
      return this.skin;
   }
}
