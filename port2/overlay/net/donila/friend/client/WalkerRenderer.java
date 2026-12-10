package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.entity.WalkerEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class WalkerRenderer extends HumanoidMobRenderer<WalkerEntity, FacedState, HumanoidModel<FacedState>> {
   private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/player/slim/alex.png");
   private final Identifier skin;
   private static final java.util.Set<String> LOGGED = new java.util.HashSet<>();

   public WalkerRenderer(Context context) {
      this(context, TEXTURE);
   }

   protected WalkerRenderer(Context context, Identifier skin) {
      super(context, new HumanoidModel<FacedState>(context.bakeLayer(ModelLayers.PLAYER_SLIM)), 0.5F);
      this.skin = skin;
      net.minecraft.client.renderer.entity.ArmorModelSet<HumanoidModel<FacedState>> броня = net.minecraft.client.renderer.entity.ArmorModelSet.bake(
         ModelLayers.PLAYER_SLIM_ARMOR, context.getModelSet(), part -> new HumanoidModel<FacedState>(part));
      this.addLayer(new net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer<FacedState, HumanoidModel<FacedState>, HumanoidModel<FacedState>>(
         this, броня, context.getEquipmentRenderer()));
      this.addLayer(new FaceLayer<>(this));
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
   public void extractRenderState(WalkerEntity entity, FacedState state, float partial) {
      once("extractRenderState");
      super.extractRenderState(entity, state, partial);
      state.who = entity;
   }

   @Override
   public void submit(FacedState state, com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector collector, net.minecraft.client.renderer.state.level.CameraRenderState camera) {
      once("submit");
      super.submit(state, pose, collector, camera);
   }

   @Override
   public FacedState createRenderState() {
      return new FacedState();
   }

   @Override
   public Identifier getTextureLocation(FacedState state) {
      if (LOGGED.add("tex:" + this.getClass().getName())) {
         org.slf4j.LoggerFactory.getLogger("mcfriend-render").info("РЕНДЕР[17] getTextureLocation {} -> {}", this.getClass().getSimpleName(), this.skin);
      }
      return this.skin;
   }

   @Override
   protected RenderType getRenderType(FacedState state, boolean visible, boolean translucent, boolean outline) {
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
