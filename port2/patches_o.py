# Окно Бори (H), этап A: экран, рамка, панели, кукла Бори. Мир в рамке (КамераБори) пока заглушка.
import os
import re
from patches_k import replace_method, fix_blit

KLIENT = '''package net.donila.friend.client.okno;

import com.mojang.blaze3d.platform.InputConstants;
import net.donila.friend.client.McFriendClient;
import net.donila.friend.okno.ОкноБори;
import net.donila.friend.okno.ОкноБориОткрыть;
import net.donila.friend.okno.ОкноБориСостояние;
import net.donila.friend.okno.ОкноБориСущества;
import net.donila.friend.okno.ОкноБориМир;
import net.donila.friend.okno.ОкноБориФигура;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;

@Environment(EnvType.CLIENT)
public final class ОкноБориКлиент {
   static KeyMapping клавиша;
   static boolean зажатаБыла;

   private ОкноБориКлиент() {
   }

   static boolean зажата(Minecraft игра) {
      return клавиша != null && клавиша.isDown();
   }

   public static void register() {
      MenuScreens.register(ОкноБори.ТИП, ОкноБориScreen::new);
      клавиша = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.mcfriend.borya_window", InputConstants.Type.KEYBOARD, 72, McFriendClient.КАТЕГОРИЯ));
      ClientTickEvents.END_CLIENT_TICK.register(client -> {
         boolean было = зажатаБыла;
         зажатаБыла = зажата(client);
         boolean щёлкнули = false;

         while (клавиша.consumeClick()) {
            щёлкнули = true;
         }

         if (щёлкнули && !было && client.gui.screen() == null && client.player != null) {
            ClientPlayNetworking.send(new ОкноБориОткрыть());
         }
      });
      ClientPlayNetworking.registerGlobalReceiver(
         ОкноБориСостояние.TYPE, (состояние, context) -> context.client().execute(() -> ОкноБориScreen.состояние = состояние)
      );
      ClientPlayNetworking.registerGlobalReceiver(ОкноБориФигура.TYPE, (фигура, context) -> context.client().execute(() -> ОкноБориScreen.фигура(фигура)));
      ClientPlayNetworking.registerGlobalReceiver(ОкноБориМир.TYPE, (мир, context) -> context.client().execute(() -> МирКопия.принять(мир)));
      ClientPlayNetworking.registerGlobalReceiver(ОкноБориСущества.TYPE, (кто, context) -> context.client().execute(() -> СуществаВОкне.принять(кто)));
   }
}
'''

KAMERA = '''package net.donila.friend.client.okno;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

// Заглушка: настоящий вид из окна (мир вокруг Бори) переносится на следующем этапе.
final class КамераБори {
   private КамераБори() {
   }

   static boolean можно() {
      return false;
   }

   static void взять() {
   }

   static void тянуть(double поШирине, double поВысоте) {
   }

   static void отпустить() {
   }

   static void закрыть() {
   }

   static void рисовать(GuiGraphicsExtractor g, LivingEntity кого, int x1, int y1, int x2, int y2, float доля) {
   }
}
'''

MIR = '''package net.donila.friend.client.okno;

import net.donila.friend.okno.ОкноБориМир;

// Заглушка: копия мира для окна переносится на следующем этапе.
final class МирКопия {
   static final МирКопия ОН = new МирКопия();

   private МирКопия() {
   }

   static void принять(ОкноБориМир м) {
   }

   void очистить() {
   }
}
'''

SUSH = '''package net.donila.friend.client.okno;

import net.donila.friend.okno.ОкноБориСущества;

// Заглушка: существа в окне переносятся на следующем этапе.
final class СуществаВОкне {
   private СуществаВОкне() {
   }

   static void принять(ОкноБориСущества пакет) {
   }

   static void тик() {
   }

   static void очистить() {
   }
}
'''

ФОН = '''   private void фон(GuiGraphicsExtractor g, int mouseX, int mouseY, float доля, double аф) {
   }
'''


def run(JV, WARN):
    d = JV + 'client/okno/'
    os.makedirs(d, exist_ok=True)
    for name, text in (('ОкноБориКлиент.java', KLIENT), ('КамераБори.java', KAMERA), ('МирКопия.java', MIR), ('СуществаВОкне.java', SUSH)):
        open(d + name, 'w', encoding='utf-8').write(text)
    # пустые слоты инструментов: в 26.x эти картинки лежат в атласе GUI
    mp = JV + 'entity/МешокБори.java'
    if os.path.exists(mp):
        t = open(mp, encoding='utf-8').read()
        t = re.sub(r'(?:ResourceLocation|Identifier)\.withDefaultNamespace\("item/empty_slot_(\w+)"\)', r'Identifier.withDefaultNamespace("container/slot/\1")', t)
        t = re.sub(r'(?:ResourceLocation|Identifier)\.withDefaultNamespace\("item/empty_armor_slot_shield"\)', 'net.minecraft.world.inventory.InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD', t)
        t = t.replace('McFriend.id("item/empty_slot_', 'McFriend.id("item/empty_slot_')
        if 'import net.minecraft.resources.Identifier;' not in t:
            t = re.sub(r'^(package [^;]+;)', r'\1\nimport net.minecraft.resources.Identifier;', t, count=1, flags=re.M)
        open(mp, 'w', encoding='utf-8').write(t)
    import shutil
    ра = 'src/main/resources/assets/mcfriend/textures/'
    os.makedirs(ра + 'gui/sprites/item', exist_ok=True)
    for имя in ('empty_slot_bow', 'empty_slot_arrows', 'empty_slot_blocks'):
        if os.path.exists(ра + 'item/' + имя + '.png'):
            shutil.copy(ра + 'item/' + имя + '.png', ра + 'gui/sprites/item/' + имя + '.png')
    p = d + 'ОкноБориScreen.java'
    if not os.path.exists(p):
        WARN.append('нет ОкноБориScreen.java')
        return
    s = open(p, encoding='utf-8').read()

    def rep(old, new, must=True):
        nonlocal s
        if old not in s:
            if must:
                WARN.append('ОкноБориScreen: не найдено ' + old[:70].replace('\n', ' '))
            return
        s = s.replace(old, new)

    # фон: размытие игра рисует сама
    s = replace_method(s, r'private void фон\(GuiGraphicsExtractor g, int mouseX, int mouseY, float доля, double аф\) \{', ФОН, WARN, 'фон')
    rep('   private TextureTarget резкий;\n', '')
    s = re.sub(r'\n      if \(this\.резкий != null\) \{\n         this\.резкий\.destroyBuffers\(\);\n         this\.резкий = null;\n      \}\n', '\n', s)
    # картинки
    s = fix_blit(s)
    s = re.sub(r'g\.blit\(RenderPipelines\.GUI_TEXTURED, РАМКА, ([^;]*?)\)', r'g.blit(RenderPipelines.GUI_TEXTURED, РАМКА, \1)', s)
    rep('g.blit(x + 4, y + 4, 0, 24, 24, this.minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(СИЛУЭТ[i]));',
        'g.blitSprite(RenderPipelines.GUI_TEXTURED, СИЛУЭТ[i], x + 4, y + 4, 24, 24);')
    rep('g.blit(x + 3, y + 3, 0, 16, 16, this.minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(МешокБори.контур(МешокБори.В_ОКНЕ[i])));',
        'g.blitSprite(RenderPipelines.GUI_TEXTURED, МешокБори.контур(МешокБори.В_ОКНЕ[i]), x + 3, y + 3, 16, 16);')
    rep('g.renderItemDecorations(this.font, что, 0, 0);', 'g.itemDecorations(this.font, что, 0, 0);')
    rep('g.renderOutline(', 'g.outline(')
    rep('this.minecraft.getTimer().getGameTimeDeltaPartialTick(false)', 'this.minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false)')
    rep('InventoryScreen.renderEntityInInventoryFollowsMouse(', 'InventoryScreen.extractEntityInInventoryFollowsMouse(')
    s = s.replace('            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, мас, 0.0625F, mouseX, mouseY, кого);',
                  '            try {\n               кого.getId();\n            } catch (IllegalStateException нетНомера) {\n               кого.setId(-1338);\n            }\n\n            InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, мас, 0.0625F, mouseX, mouseY, кого);')
    s = s.replace('игра.screen instanceof', 'игра.gui.screen() instanceof')
    s = s.replace('g.setTooltipForNextFrame(над, mouseX, mouseY)', 'g.setTooltipForNextFrame(this.font, над, mouseX, mouseY)')
    s = s.replace('super.mouseDragged(mouseX, mouseY, кнопка, dx, dy)', 'super.mouseDragged(event, dx, dy)')
    # клавиши
    s = re.sub(r'ОкноБориКлиент\.клавиша\.matches\(\w+, \w+\)', 'ОкноБориКлиент.клавиша.matches(event)', s)
    s = re.sub(r'this\.minecraft\.options\.keyInventory\.matches\(\w+, \w+\)', 'this.minecraft.options.keyInventory.matches(event)', s)
    s = s.replace('this.minecraft.screen', 'this.minecraft.gui.screen()')
    s = re.sub(r'\bкнопка == 0 &&', 'кнопка == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT &&', s)
    for imp in ('com.mojang.blaze3d.pipeline.RenderTarget', 'com.mojang.blaze3d.pipeline.TextureTarget', 'com.mojang.blaze3d.platform.GlStateManager',
                'com.mojang.blaze3d.systems.RenderSystem', 'com.mojang.blaze3d.vertex.BufferBuilder', 'com.mojang.blaze3d.vertex.BufferUploader',
                'com.mojang.blaze3d.vertex.DefaultVertexFormat', 'com.mojang.blaze3d.vertex.PoseStack', 'com.mojang.blaze3d.vertex.Tesselator',
                'com.mojang.blaze3d.vertex.VertexFormat.Mode', 'net.minecraft.client.renderer.GameRenderer', 'org.joml.Matrix4f'):
        s = s.replace('import ' + imp + ';\n', '')
    open(p, 'w', encoding='utf-8').write(s)


def final(WARN):
    """Участники мода и названия категории клавиш."""
    import json
    p = 'src/main/resources/fabric.mod.json'
    if os.path.exists(p):
        j = json.load(open(p, encoding='utf-8'))
        j['authors'] = ['DoNila']
        j['contributors'] = ['sxphistisated']
        json.dump(j, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
    else:
        WARN.append('нет fabric.mod.json')
    for имя, текст in (('ru_ru', 'McFriend: Боря'), ('en_us', 'McFriend: Borya')):
        lp = 'src/main/resources/assets/mcfriend/lang/' + имя + '.json'
        if os.path.exists(lp):
            d = json.load(open(lp, encoding='utf-8'))
            d['key.category.mcfriend.main'] = текст
            json.dump(d, open(lp, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)
        else:
            WARN.append('нет ' + lp)


def bed(WARN):
    """Сон: Боря бросал сон, если путь кончался в 3 блоках от кровати (лечь можно было только с 2)."""
    p = 'src/main/java/net/donila/friend/task/Sleep.java'
    if not os.path.exists(p):
        WARN.append('нет Sleep.java')
        return
    t = open(p, encoding='utf-8').read()
    a = 'return Math.sqrt(dx * dx + dz * dz) <= 2.0 && Math.abs(who.getY() - к.y) <= 1.5;'
    if a not in t:
        WARN.append('Sleep: не найдено условие близко()')
        return
    t = t.replace(a, 'return Math.sqrt(dx * dx + dz * dz) <= 3.2 && Math.abs(who.getY() - к.y) <= 2.0;')
    open(p, 'w', encoding='utf-8').write(t)
