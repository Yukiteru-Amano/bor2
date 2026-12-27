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


НАХОДКИ_MD = """# Приносит из шахты находку
взгляд радость
голос радость
1. Нашёл! Держи. [тебе]
2. Это лежало в сундуке. Ничьём. [тебе] [взгляд прищур]
3. Смотри, что было в шахте! [тебе]
4. Не спрашивай, где взял. [тебе] [взгляд прищур] [голос ворчит]
5. Там сундук стоял. Одинокий. Теперь не одинокий. [тебе]
6. Это тебе. Я уже посмотрел. [тебе] [взгляд обычный]
7. Бери, пока я не передумал! [тебе]
8. Тебе понравится. Наверное. [тебе] [взгляд вопрос] [голос вопрос]
9. Нашлось по дороге. [тебе] [взгляд обычный]
10. Ого, повезло! Держи. [тебе] [взгляд удивление]
11. В темноте было страшно, зато не зря. [тебе] [взгляд не испугался]
12. Подарок! [тебе]
"""


def mine(WARN):
    """Навык шахты «Находки»: с рудой Боря приносит вещи из сундуков шахт (таблица добычи игры)."""
    # 1) навык больше не «скоро»
    p = 'src/main/java/net/donila/friend/skills/MineProgress.java'
    t = open(p, encoding='utf-8').read()
    a = 'return "\\u043d\\u0430\\u0445\\u043e\\u0434\\u043a\\u0438".equals(id);'
    if a not in t:
        WARN.append('MineProgress: нет скоро()')
    else:
        open(p, 'w', encoding='utf-8').write(t.replace(a, 'return false;'))
    # 2) реплика
    p = 'src/main/java/net/donila/friend/talk/Lines.java'
    t = open(p, encoding='utf-8').read()
    import re as _re
    _m = _re.search(r'public static final (\w+) ШАХТА_ОТДАЛ_РУДУ = McFriend\.id\("mine_ore_give"\);', t)
    d = _m.group(0) if _m else 'нет'
    if d not in t or t.count('      ШАХТА_ОТДАЛ_РУДУ,\n') != 2:
        WARN.append('Lines: не найден ШАХТА_ОТДАЛ_РУДУ')
    else:
        t = t.replace(d, d + '\n   public static final ' + _m.group(1) + ' ШАХТА_НАХОДКА = McFriend.id("mine_find_give");')
        t = t.replace('      ШАХТА_ОТДАЛ_РУДУ,\n', '      ШАХТА_ОТДАЛ_РУДУ,\n      ШАХТА_НАХОДКА,\n')
        open(p, 'w', encoding='utf-8').write(t)
    d = 'src/main/resources/assets/mcfriend/lines'
    os.makedirs(d, exist_ok=True)
    open(d + '/mine_find_give.md', 'w', encoding='utf-8').write(НАХОДКИ_MD)
    # 3) выдача
    p = 'src/main/java/net/donila/friend/task/РудуТебе.java'
    t = open(p, encoding='utf-8').read()
    a = '      if (кинул > 0) {\n         Remark.сказать(who, Lines.ШАХТА_ОТДАЛ_РУДУ, null);\n      }\n'
    if a not in t:
        WARN.append('РудуТебе: нет блока кинул>0')
        return
    b = a + '''
      if (кинул > 0 && net.donila.friend.skills.MineProgress.взят("\\u043d\\u0430\\u0445\\u043e\\u0434\\u043a\\u0438")) {
         this.находки(who, кинул);
      }
'''
    t = t.replace(a, b)
    m = '''
   private void находки(BoryaEntity who, int кинул) {
      try {
         if (!(who.level() instanceof ServerLevel мир) || мир.getServer() == null) {
            return;
         }
         double шанс = Math.min(0.5, 0.08 + 0.012 * кинул);
         if (мир.getRandom().nextDouble() >= шанс) {
            return;
         }
         net.minecraft.world.level.storage.loot.LootTable таблица = мир.getServer().reloadableRegistries().getLootTable(
            мир.getRandom().nextInt(3) == 0
               ? net.minecraft.world.level.storage.loot.BuiltInLootTables.SIMPLE_DUNGEON
               : net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT
         );
         net.minecraft.world.level.storage.loot.LootParams параметры = new net.minecraft.world.level.storage.loot.LootParams.Builder(мир)
            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, who.position())
            .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
         java.util.List<ItemStack> вещи = new java.util.ArrayList<>();
         таблица.getRandomItems(параметры, мир.getRandom().nextLong(), вещи::add);
         int отдал = 0;
         for (ItemStack в : вещи) {
            if (!в.isEmpty() && отдал < 2) {
               Toss.подНоги(who, в, this.ты.position());
               отдал++;
            }
         }
         if (отдал > 0) {
            Remark.сказать(who, Lines.ШАХТА_НАХОДКА, null);
            McFriend.LOGGER.info("Боря: принёс находку из шахты ({} шт. стаков)", отдал);
         }
      } catch (RuntimeException е) {
         McFriend.LOGGER.warn("Боря: находка не вышла: {}", е.toString());
      }
   }

   @Override
   public boolean done(BoryaEntity who) {'''
    a2 = '\n   @Override\n   public boolean done(BoryaEntity who) {'
    if a2 not in t:
        WARN.append('РудуТебе: нет done()')
        return
    t = t.replace(a2, m, 1)
    open(p, 'w', encoding='utf-8').write(t)


def surface(WARN):
    """Своя шахта: место входа искалось по карте высот; считаем поверхность по блокам."""
    p = 'src/main/java/net/donila/friend/task/СамВШахту.java'
    t = open(p, encoding='utf-8').read()
    a = 'int y = мир.getHeight(Types.MOTION_BLOCKING_NO_LEAVES, x, z);'
    if t.count(a) < 1:
        WARN.append('СамВШахту: нет getHeight в найтиМесто')
        return
    t = t.replace(a, 'int y = SurfacePort.y(мир, x, z);')
    # диагностика: что стоит под ногами, когда «не земля»
    b = '      } else {\n         return 1;\n      }\n   }\n\n   private void вниз('
    if b in t:
        t = t.replace(b, '      } else {\n         net.donila.friend.task.SurfacePort.почему(земля, ноги);\n         return 1;\n      }\n   }\n\n   private void вниз(')
    else:
        WARN.append('СамВШахту: нет return 1 в вход()')
    open(p, 'w', encoding='utf-8').write(t)


def long_mine(WARN):
    """«Сходи в шахту»: без нормы руды; Боря копает, пока не наступит вечер, он не устанет/проголодается или ты не позовёшь."""
    p = 'src/main/java/net/donila/friend/wheel/Wheel.java'
    t = open(p, encoding='utf-8').read()
    a = 'int норма = СвояШахта.норма(MineProgress.уровень(), MineProgress.ПОСЛЕДНИЙ);'
    if a not in t:
        WARN.append('Wheel: нет расчёта нормы')
    else:
        open(p, 'w', encoding='utf-8').write(t.replace(a, 'int норма = 100000;'))
    p = 'src/main/java/net/donila/friend/task/СамВШахту.java'
    t = open(p, encoding='utf-8').read()
    a = '      } else if (мир.getGameTime() - п.начат >= 24000L) {\n         return "20 \\u043c\\u0438\\u043d\\u0443\\u0442";\n'
    if a not in t:
        WARN.append('СамВШахту: нет условия 20 минут')
        return
    b = ('      } else if (п.норма >= 1000 && мир.getGameTime() - п.начат > 1200L && мир.getOverworldClockTime() % 24000L >= 12500L && мир.getOverworldClockTime() % 24000L < 23000L) {\n'
         '         return "\\u0432\\u0435\\u0447\\u0435\\u0440";\n'
         '      } else if (п.норма < 1000 && мир.getGameTime() - п.начат >= 24000L) {\n'
         '         return "20 \\u043c\\u0438\\u043d\\u0443\\u0442";\n')
    open(p, 'w', encoding='utf-8').write(t.replace(a, b))


ВКУСЫ = [
    # (метка, [(текст, доп.метки)], тип) ; тип 'любит' / 'не любит'
    ('торт', 'любит', [
        'Торт?! Настоящий? Не обманываешь?',
        'Торт. Жалко есть, но придётся.',
        'Ты принёс мне торт. Я сейчас расплачусь. Почти.',
        'Торт! У меня что, день рождения?',
        'Это же торт! Я его с глаз не спущу.',
    ]),
    ('печенье', 'любит', [
        'Печенье! Моё любимое. Вообще-то я не выбирал, но пусть будет любимое.',
        'Печенье... Спасибо. Оно хрустит? Конечно, хрустит.',
        'Печенье мне? Я такого давно не ел.',
        'Печенье! Только не отнимай.',
        'Ого, печенье. Я растроган.',
    ]),
    ('пирог', 'любит', [
        'Тыквенный пирог! Он пахнет осенью.',
        'Пирог мне? Ты решил меня откормить?',
        'Пирог! Я не буду делиться. Шучу. Может.',
        'Пирог. Тёплый, наверное. Спасибо!',
    ]),
    ('мёд', 'любит', [
        'Мёд! Пчёлы, наверное, злятся, а я нет.',
        'Бутылочка мёда. Сладкое — это моё слабое место.',
        'Мёд мне? Теперь я знаю, что ты меня любишь.',
        'Мёд! Спасибо, что не пчёл принёс.',
    ]),
    ('пластинка', 'любит', [
        'Пластинка? Музыка! Только проигрывателя у меня нет.',
        'Пластинка. Поставим, когда будет где. Спасибо!',
        'Ты принёс мне музыку. Это красиво.',
        'Пластинка! Буду хранить, пока не найду, где послушать.',
    ]),
    ('книга', 'любит', [
        'Зачарованная книга! Буду делать умный вид.',
        'Книга мне? Я даже читать умею. Почти.',
        'Книга с чарами... Надеюсь, она не кусается.',
        'Зачарованная книга! Это ценнее, чем кажется.',
    ]),
    ('часы', 'любит', [
        'Часы. Теперь я буду знать, когда ты опять опаздываешь.',
        'Часы! Красивые. Тикают. Я не боюсь.',
        'Часы мне? Время теперь на моей стороне.',
        'Часы. Наконец-то я перестану спрашивать, который час.',
    ]),
    ('труба', 'любит', [
        'Подзорная труба! Теперь я вижу дальше тебя. Хотя я и так вижу.',
        'Труба! Буду высматривать врагов. И свиней.',
        'Подзорная труба мне? Как капитану!',
        'Труба. Через неё всё далеко, но ближе.',
    ]),
    ('гнильё', 'не любит', [
        'Это что, гниль? Мне назло?',
        'Фу. Тебе зомби привет передали?',
        'Я это не ем. Даже если очень голодный.',
        'Гнилая плоть. Спасибо, самое то на день рождения.',
        'Ты серьёзно? Это даже пахнет плохо.',
    ]),
    ('глаз', 'не любит', [
        'Паучий глаз? Он на меня смотрит!',
        'Глаз. Ты мне глаз принёс. Зачем?',
        'Паучий глаз! Давай ты его сам съешь.',
        'Фу, глаз. Убери.',
    ]),
    ('картошка', 'не любит', [
        'Ядовитая картошка. Я не настолько глупый.',
        'Ты хочешь меня отравить? Шучу. Наверное.',
        'Картошка зелёная. Я так не ем.',
        'Эй, это же яд! Забери обратно.',
    ]),
]

ВКУСЫ_JAVA = '''
   static String вкус(ItemStack s) {
      if (s.is(Items.CAKE)) {
         return "торт";
      } else if (s.is(Items.COOKIE)) {
         return "печенье";
      } else if (s.is(Items.PUMPKIN_PIE)) {
         return "пирог";
      } else if (s.is(Items.HONEY_BOTTLE)) {
         return "мёд";
      } else if (s.has(net.minecraft.core.component.DataComponents.JUKEBOX_PLAYABLE)) {
         return "пластинка";
      } else if (s.is(Items.ENCHANTED_BOOK)) {
         return "книга";
      } else if (s.is(Items.CLOCK)) {
         return "часы";
      } else if (s.is(Items.SPYGLASS)) {
         return "труба";
      } else if (s.is(Items.ROTTEN_FLESH)) {
         return "гнильё";
      } else if (s.is(Items.SPIDER_EYE)) {
         return "глаз";
      } else {
         return s.is(Items.POISONOUS_POTATO) ? "картошка" : null;
      }
   }

   static boolean вкусЕда(ItemStack s) {
      return s.is(Items.CAKE) || s.is(Items.COOKIE) || s.is(Items.PUMPKIN_PIE) || s.is(Items.HONEY_BOTTLE)
         || s.is(Items.ROTTEN_FLESH) || s.is(Items.SPIDER_EYE) || s.is(Items.POISONOUS_POTATO);
   }
'''


def gifts(WARN):
    """Вкусы к подаркам: любимое радует, нелюбимое вызывает ворчание. Идёт через уже готовую цепочку «ценное от тебя»."""
    p = 'src/main/java/net/donila/friend/task/Ценности.java'
    t = open(p, encoding='utf-8').read()
    a = 'return s.is(Items.ELYTRA) ? "\\u044d\\u043b\\u0438\\u0442\\u0440\\u044b" : null;'
    if a not in t:
        WARN.append('Ценности: нет ветки элитр')
        return
    t = t.replace(a, 'return s.is(Items.ELYTRA) ? "\\u044d\\u043b\\u0438\\u0442\\u0440\\u044b" : вкус(s);')
    b = '   public void подобрал(BoryaEntity who, Drops.Taken взято) {'
    if b not in t:
        WARN.append('Ценности: нет подобрал')
        return
    t = t.replace(b, ВКУСЫ_JAVA + '\n' + b, 1)
    c = 'boolean яблоко = взято.what().is(Items.GOLDEN_APPLE) || взято.what().is(Items.ENCHANTED_GOLDEN_APPLE);'
    if c not in t:
        WARN.append('Ценности: нет строки яблоко')
        return
    t = t.replace(c, c[:-1] + ' || вкусЕда(взято.what());')
    open(p, 'w', encoding='utf-8').write(t)
    # белый список меток
    p = 'src/main/java/net/donila/friend/talk/Lines.java'
    t = open(p, encoding='utf-8').read()
    d = '"\\u0441\\u0432\\u043e\\u0439 \\u0432 \\u0434\\u0435\\u0440\\u0435\\u0432\\u043d\\u0435"'
    if d not in t:
        WARN.append('Lines: нет метки «свой в деревне»')
        return
    новые = ', '.join('"%s"' % м for м, _, _ in ВКУСЫ)
    t = t.replace(d, d + ',\n            ' + новые, 1)
    open(p, 'w', encoding='utf-8').write(t)
    # реплики
    p = 'src/main/resources/assets/mcfriend/lines/gift_valuable.md'
    if not os.path.exists(p):
        WARN.append('нет gift_valuable.md')
        return
    s = open(p, encoding='utf-8').read().rstrip('\n').split('\n')
    n = max(int(l.split('.', 1)[0]) for l in s if l[:1].isdigit() and '.' in l[:4])
    for метка, тип, тексты in ВКУСЫ:
        for текст in тексты:
            n += 1
            if тип == 'любит':
                доп = '[взгляд радость] [голос радость]'
            else:
                доп = '[взгляд недовольный] [голос ворчит]'
            s.append('%d. %s [%s] %s [тебе]' % (n, текст, метка, доп))
    open(p, 'w', encoding='utf-8').write('\n'.join(s) + '\n')


def grass(WARN):
    """26.x: трава вынесена из тега DIRT в GRASS_BLOCKS — добавляем её везде, где оригинал считал «землёй» по DIRT."""
    import glob
    n = 0
    for p in glob.glob('src/main/java/**/*.java', recursive=True):
        t = open(p, encoding='utf-8').read()
        if 'BlockTags.DIRT' not in t:
            continue
        t2 = re.sub(r'(\w+)\.is\(BlockTags\.DIRT\)',
                    r'(\1.is(BlockTags.DIRT) || \1.is(BlockTags.GRASS_BLOCKS))', t)
        if t2 != t:
            open(p, 'w', encoding='utf-8').write(t2)
            n += t.count('BlockTags.DIRT')
    if n == 0:
        WARN.append('grass: BlockTags.DIRT не найден')


def scout(WARN):
    """Разведка пещер: подключаем команду /пещеры (отладка, этап 1)."""
    p = 'src/main/java/net/donila/friend/McFriend.java'
    t = open(p, encoding='utf-8').read()
    a = 'SkillsCommand.register();'
    if a not in t:
        WARN.append('McFriend: нет SkillsCommand.register()')
        return
    open(p, 'w', encoding='utf-8').write(t.replace(a, a + '\n      net.donila.friend.task.CaveScout.register();', 1))
