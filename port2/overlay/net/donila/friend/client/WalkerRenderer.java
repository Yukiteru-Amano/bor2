package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.entity.WalkerEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class WalkerRenderer extends HumanoidMobRenderer<WalkerEntity, AvatarRenderState, PlayerModel> {
   private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/player/slim/alex.png");
   private final Identifier skin;
   private static final java.util.Set<String> LOGGED = new java.util.HashSet<>();

   public WalkerRenderer(Context context) {
      this(context, TEXTURE);
   }

   protected WalkerRenderer(Context context, Identifier skin) {
      super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true), 0.5F);
      this.skin = skin;
      org.slf4j.LoggerFactory.getLogger("mcfriend-render").info("РЕНДЕР[17] создан {} со скином {}", this.getClass().getSimpleName(), skin);
   }


   private void once(String what) {
      if (LOGGED.add(what + ":" + this.getClass().getName())) {
         org.slf4j.LoggerFactory.getLogger("mcfriend-render").info("РЕНДЕР[18] {} вызван у {}", what, this.getClass().getSimpleName());
      }
   }

   @Override
   public boolean shouldRender(WalkerEntity entity, net.minecraft.client.renderer.culling.Frustum frustum, double x, double y, double z, float partial) {
      once("shouldRender " + entity.getClass().getSimpleName());
      return super.shouldRender(entity, frustum, x, y, z, partial);
   }

   @Override
   public void extractRenderState(WalkerEntity entity, AvatarRenderState state, float partial) {
      once("extractRenderState");
      super.extractRenderState(entity, state, partial);
   }

   @Override
   public void submit(AvatarRenderState state, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector, net.minecraft.client.renderer.state.level.CameraRenderState camera) {
      once("submit");
      super.submit(state, pose, collector, camera);
   }

   @Override
   public AvatarRenderState createRenderState() {
      return new AvatarRenderState();
   }

   @Override
   public Identifier getTextureLocation(AvatarRenderState state) {
      if (LOGGED.add("tex:" + this.getClass().getName())) {
         org.slf4j.LoggerFactory.getLogger("mcfriend-render").info("РЕНДЕР[17] getTextureLocation {} -> {}", this.getClass().getSimpleName(), this.skin);
      }
      return this.skin;
   }

   @Override
   protected RenderType getRenderType(AvatarRenderState state, boolean visible, boolean translucent, boolean outline) {
      if (LOGGED.add(this.getClass().getName())) {
         org.slf4j.LoggerFactory.getLogger("mcfriend-render").info("РЕНДЕР {}: текстура {}, класс текстуры {}", this.getClass().getSimpleName(), this.skin,
            net.minecraft.client.Minecraft.getInstance().getTextureManager().getTexture(this.skin).getClass().getName());
      }
      if (translucent) {
         return RenderTypes.entityTranslucentCull(this.skin);
      } else if (visible) {
         return RenderTypes.entityCutout(this.skin);
      } else {
         return outline ? RenderTypes.outline(this.skin) : null;
      }
   }
}
