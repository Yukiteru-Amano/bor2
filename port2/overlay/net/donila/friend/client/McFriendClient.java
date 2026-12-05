package net.donila.friend.client;

import net.donila.friend.entity.ModEntities;
import net.donila.friend.face.Peepers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

// Урезанная версия для переноса на новую версию Minecraft (этап A):
// только рендер сущностей и тики. Экраны, колесо, отладочные отрисовщики вернём на этапе B.
@Environment(EnvType.CLIENT)
public class McFriendClient implements ClientModInitializer {
   @Override
   public void onInitializeClient() {
      EntityRendererRegistry.register(ModEntities.FRIEND, FriendRenderer::new);
      EntityRendererRegistry.register(ModEntities.WALKER, WalkerRenderer::new);
      EntityRendererRegistry.register(ModEntities.BORYA, BoryaRenderer::new);
      EntityRendererRegistry.register(Peepers.PEEPER, PeeperRenderer::new);
      ClientTickEvents.END_CLIENT_TICK.register(Bubbles::слушать);
      ClientTickEvents.END_CLIENT_TICK.register(МирЗагруженКлиент::тик);
      ClientTickEvents.END_CLIENT_TICK.register(WalkerWatch::tick);
   }
}
