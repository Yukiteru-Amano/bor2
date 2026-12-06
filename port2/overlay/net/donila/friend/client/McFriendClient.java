package net.donila.friend.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.donila.friend.McFriend;
import net.donila.friend.debug.PathReport;
import net.donila.friend.debug.RouteReport;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.face.Peepers;

// Урезанная версия для переноса на новую версию Minecraft (этап A):
// рендер сущностей, облачко над инвентарём и тики. Лицо, экраны, колесо и отладку вернём на этапе B.
@Environment(EnvType.CLIENT)
public class McFriendClient implements ClientModInitializer {
   @Override
   public void onInitializeClient() {
      EntityRendererRegistry.register(ModEntities.FRIEND, FriendRenderer::new);
      EntityRendererRegistry.register(ModEntities.WALKER, WalkerRenderer::new);
      EntityRendererRegistry.register(ModEntities.BORYA, BoryaRenderer::new);
      EntityRendererRegistry.register(Peepers.PEEPER, PeeperRenderer::new);
      ClientPlayNetworking.registerGlobalReceiver(RouteReport.TYPE, (payload, ctx) -> { });
      ClientPlayNetworking.registerGlobalReceiver(PathReport.TYPE, (payload, ctx) -> { });
      HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, McFriend.id("bubbles"), (graphics, tracker) -> BubbleHud.draw(graphics));
      ClientTickEvents.END_CLIENT_TICK.register(Bubbles::слушать);
      ClientTickEvents.END_CLIENT_TICK.register(МирЗагруженКлиент::тик);
      ClientTickEvents.END_CLIENT_TICK.register(WalkerWatch::tick);
   }
}
