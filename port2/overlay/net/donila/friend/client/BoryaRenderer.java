package net.donila.friend.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.donila.friend.McFriend;
import net.minecraft.client.renderer.entity.EntityRendererProvider.Context;
import net.minecraft.resources.Identifier;

@Environment(EnvType.CLIENT)
public class BoryaRenderer extends WalkerRenderer {
   private static final Identifier SKIN = McFriend.id("textures/entity/borya2.png");

   public BoryaRenderer(Context context) {
      super(context, SKIN);
   }
}
