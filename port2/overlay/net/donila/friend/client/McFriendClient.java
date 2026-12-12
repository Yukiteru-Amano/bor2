package net.donila.friend.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import com.mojang.blaze3d.platform.InputConstants;
import net.donila.friend.McFriend;
import net.donila.friend.client.skills.SkillsScreen;
import net.donila.friend.client.wheel.WheelScreen;
import net.donila.friend.skills.MineProgress;
import net.donila.friend.skills.ОкноШахты;
import net.donila.friend.wheel.WheelAsk;
import net.donila.friend.wheel.WheelShow;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.BlockHitResult;
import net.donila.friend.debug.PathReport;
import net.donila.friend.debug.RouteReport;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.donila.friend.entity.ModEntities;
import net.donila.friend.face.Peepers;

// Урезанная версия для переноса на новую версию Minecraft (этап A):
// рендер сущностей, облачко над инвентарём и тики. Лицо, экраны, колесо и отладку вернём на этапе B.
@Environment(EnvType.CLIENT)
public class McFriendClient implements ClientModInitializer {
   private static KeyMapping openWheel;
   private static KeyMapping openSkills;
   public static KeyMapping.Category КАТЕГОРИЯ;

   @Override
   public void onInitializeClient() {
      org.slf4j.LoggerFactory.getLogger("mcfriend-port").info("ПОРТ: сборка раунда 46 (шахта: поиск входа, копает до вечера)");
      KeyMapping.Category категория = new KeyMapping.Category(McFriend.id("main"));
      КАТЕГОРИЯ = категория;
      openWheel = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mcfriend.wheel", InputConstants.Type.KEYBOARD, 82, категория));
      WheelScreen.клавиша = openWheel;
      openSkills = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mcfriend.skills", InputConstants.Type.KEYBOARD, 75, категория));
      SkillsScreen.клавиша = openSkills;
      net.donila.friend.client.okno.ОкноБориКлиент.register();
      ClientPlayNetworking.registerGlobalReceiver(ОкноШахты.TYPE, (payload, context) -> context.client().execute(() -> SkillsScreen.шахтуСразу = true));
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         boolean можно = SkillsScreen.можноОткрыть(client);
         while (openSkills.consumeClick()) {
            if (можно && client.gui.screen() == null) {
               client.setScreenAndShow(new SkillsScreen());
            }
         }

         if (client.gui.screen() == null && client.player != null) {
            MineProgress.вИгре();
         }

         if (SkillsScreen.шахтуСразу && client.player != null) {
            if (client.gui.screen() == null) {
               client.setScreenAndShow(new SkillsScreen());
            } else if (client.gui.screen() instanceof SkillsScreen главный) {
               главный.шахтуЕслиМожно();
            }
         }
      });
      ClientPlayNetworking.registerGlobalReceiver(WheelShow.TYPE, (payload, context) -> context.client().execute(() -> {
         if (context.client().gui.screen() == null) {
            context.client().setScreenAndShow(new WheelScreen(payload));
         }
      }));
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         boolean колесоМожно = WheelScreen.можноОткрыть(client);
         while (openWheel.consumeClick()) {
            if (колесоМожно && client.gui.screen() == null && client.player != null) {
               long смотрю = client.hitResult instanceof BlockHitResult блок && блок.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                  ? блок.getBlockPos().asLong()
                  : Long.MIN_VALUE;
               ClientPlayNetworking.send(new WheelAsk(смотрю));
            }
         }
      });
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
