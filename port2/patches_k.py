"""Порт экранов навыков (K) на GUI 26.x. Вызывается из patches.run4()."""
import os
import re
import glob

BRYAN_IMPORTS_DROP = [
    r'com\.mojang\.blaze3d\.platform\.GlStateManager(\.\w+)*',
    r'com\.mojang\.blaze3d\.vertex\.(BufferBuilder|BufferUploader|Tesselator|DefaultVertexFormat|VertexSorting|MeshData)',
    r'com\.mojang\.blaze3d\.vertex\.VertexFormat(\.\w+)*',
    r'com\.mojang\.blaze3d\.pipeline\.\w+',
    r'net\.minecraft\.client\.gui\.GuiSpriteManager',
    r'net\.minecraft\.client\.renderer\.GameRenderer',
    r'org\.lwjgl\.opengl\.\w+',
    r'net\.minecraft\.client\.gui\.screens\.inventory\.tooltip\.TooltipRenderUtil',
]


def block_end(s, i):
    """i указывает на '{'; вернуть индекс парной '}'."""
    depth = 0
    j = i
    instr = None
    while j < len(s):
        c = s[j]
        if instr:
            if c == '\\':
                j += 2
                continue
            if c == instr:
                instr = None
        elif c in '"\'':
            instr = c
        elif c == '{':
            depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0:
                return j
        j += 1
    return -1


def replace_method(s, header_regex, new_text, warn, label):
    m = re.search(header_regex, s)
    if not m:
        warn.append('метод не найден: ' + label)
        return s
    op = s.index('{', m.end() - 1)
    end = block_end(s, op)
    return s[:m.start()] + new_text + s[end + 1:]


def fix_pose_params(s):
    """Методы с параметром PoseStack pose -> GuiGraphicsExtractor g + локальная pose."""
    from fixes import find_close, split_args
    changed = {}
    hdr = re.compile(r'(\w+)\(([^()]*?\bPoseStack pose\b[^()]*)\)(\s*)\{')
    out, pos = '', 0
    for m in hdr.finditer(s):
        name = m.group(1)
        params = split_args(m.group(2))
        idx = [i for i, p in enumerate(params) if re.match(r'(?:final\s+)?PoseStack pose$', p.strip())]
        if not idx:
            continue
        i = idx[0]
        has_g = any(re.search(r'GuiGraphicsExtractor g$', p.strip()) for p in params)
        clash = any(re.search(r'\b(float|double|int) g$', p.strip()) for p in params)
        if has_g or clash:
            del params[i]
            mode = 'drop'
        else:
            params[i] = 'GuiGraphicsExtractor g'
            mode = 'repl'
        changed[name] = (i, mode)
        src = 'g.pose()' if not clash else 'Brush.тек.pose()'
        out += s[pos:m.start()] + name + '(' + ', '.join(params) + ')' + m.group(3) + '{\n      org.joml.Matrix3x2fStack pose = ' + src + ';'
        pos = m.end()
    out += s[pos:]
    s = out
    # вызовы
    for name, (i, mode) in changed.items():
        pat = re.compile(r'\b' + re.escape(name) + r'\(')
        res, pos = '', 0
        while True:
            m = pat.search(s, pos)
            if not m:
                res += s[pos:]
                break
            op = m.end() - 1
            cl = find_close(s, op)
            if cl < 0:
                res += s[pos:]
                break
            args = split_args(s[op + 1:cl])
            prefix = s[max(0, m.start() - 40):m.start()]
            is_decl = re.search(r'\b(?!return\b|new\b|else\b|case\b)\w+(?:<[^<>]*>)?(?:\[\])?\s+$', prefix) is not None
            if is_decl or any(a.strip().startswith('GuiGraphicsExtractor ') for a in args) or len(args) <= i:
                res += s[pos:cl + 1]
            else:
                if mode == 'drop':
                    del args[i]
                else:
                    args[i] = 'g'
                res += s[pos:op + 1] + ', '.join(args) + ')'
            pos = cl + 1
        s = res
    return s


def fix_axis(s):
    from fixes import rewrite_calls

    def fn(args):
        if len(args) != 1:
            return None
        m = re.match(r'^Axis\.ZP\.(rotationDegrees|rotation)\((.*)\)$', args[0].strip(), re.S)
        if not m:
            return None
        if m.group(1) == 'rotationDegrees':
            return '.rotate((float)Math.toRadians(' + m.group(2) + '))'
        return '.rotate((float)(' + m.group(2) + '))'
    return rewrite_calls(s, 'mulPose', fn)


def fix_blit(s):
    from fixes import rewrite_calls

    def fn(args):
        a = [x.strip() for x in args]
        if not a or a[0].startswith('RenderPipelines') or a[0].startswith('Brush'):
            return None
        P = 'RenderPipelines.GUI_TEXTURED'
        if len(a) == 9:
            return '.blit(' + P + ', ' + ', '.join(a) + ')'
        if len(a) == 11:
            loc, x, y, w, h, u, v, uw, vh, tw, th = a
            return '.blit(' + P + ', ' + ', '.join([loc, x, y, u, v, w, h, uw, vh, tw, th]) + ')'
        return None
    return rewrite_calls(s, 'blit', fn)


QUAD_HELPERS = '''   private static void смешать() {
   }

   private static void кусок(
      GuiGraphicsExtractor g, Identifier tex, double x0, double y0, double x1, double y1, double u0, double v0, double u1, double v1, int tw, int th
   ) {
      if (!(x1 <= x0) && !(y1 <= y0)) {
         Brush.квад(g, Brush.база(g), tex, false, (float)x0, (float)y0, (float)x1, (float)y1, (float)(u0 / tw), (float)(v0 / th), (float)(u1 / tw), (float)(v1 / th), 1.0F, 1.0F, 1.0F, 1.0F, Brush.ПРЯМОЙ);
      }
   }
'''

SVET = '''   private static void свет(GuiGraphicsExtractor g, Identifier tex, double x0, double y0, double x1, double y1) {
      Brush.квад(g, Brush.база(g), tex, false, (float)x0, (float)y0, (float)x1, (float)y1, 1.0F, 1.0F, 1.0F, 1.0F, Brush.ЭКРАН);
   }
'''

SPRITE = '''   private static void спрайт(GuiGraphicsExtractor g, Identifier s, int x, int y, int w, int h) {
      g.blitSprite(RenderPipelines.GUI_TEXTURED, s, x, y, w, h);
   }

   private static void спрайтСлева(GuiGraphicsExtractor g, Identifier s, int x, int y, int w, int h, int часть) {
      if (часть <= 0) {
         return;
      }

      g.enableScissor(x, y, x + Math.min(часть, w), y + h);
      g.blitSprite(RenderPipelines.GUI_TEXTURED, s, x, y, w, h);
      g.disableScissor();
   }

   private static void заливка(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, int argb) {
      if (!(x1 <= x0) && !(y1 <= y0)) {
         org.joml.Matrix3x2fStack pose = g.pose();
         pose.pushMatrix();
         pose.translate((float)x0, (float)y0);
         pose.scale((float)(x1 - x0), (float)(y1 - y0));
         g.fill(0, 0, 1, 1, argb);
         pose.popMatrix();
      }
   }
'''

BORYA_METHOD = '''   private boolean борьяЛог = false;

   private void боря(GuiGraphicsExtractor g, SkillsScreen.Раскладка L, double рост) {
      BoryaEntity боря = this.свойБоря();
      if (боря != null && !(L.K() * рост * this.s < 0.05)) {
         float K = (float)L.K();
         int x0 = (int)((L.cx() - 13.0F * K) * this.f);
         int x1 = (int)((L.cx() + 13.0F * K) * this.f);
         int y0 = (int)((L.footY() - 37.0F * K) * this.f);
         int y1 = (int)((L.footY() + 3.0F * K) * this.f);
         if (!(x1 > x0) || !(y1 > y0) || x1 - x0 > 4000 || y1 - y0 > 4000) {
            if (!this.борьяЛог) {
               this.борьяЛог = true;
               org.slf4j.LoggerFactory.getLogger("mcfriend-port").warn("ПОРТ: предпросмотр Бори пропущен, рамка {} {} {} {} (K={}, f={})", x0, y0, x1, y1, K, this.f);
            }
            return;
         }
         net.minecraft.client.gui.navigation.ScreenRectangle рамка = new net.minecraft.client.gui.navigation.ScreenRectangle(x0, y0, x1 - x0, y1 - y0);
         net.minecraft.client.gui.navigation.ScreenRectangle ножницы = g.scissorStack.peek();
         if (ножницы != null && ножницы.intersection(рамка) == null) {
            return;
         }
         if (!this.борьяЛог) {
            this.борьяЛог = true;
            org.slf4j.LoggerFactory.getLogger("mcfriend-port").info("ПОРТ: предпросмотр Бори, рамка {} {} {} {}, ножницы {}, f={}", x0, y0, x1, y1, ножницы, this.f);
         }
         net.minecraft.client.renderer.entity.state.EntityRenderState состояние = this.minecraft.getEntityRenderDispatcher().extractEntity(боря, 1.0F);
         состояние.lightCoords = 15728880;
         состояние.shadowPieces.clear();
         состояние.outlineColor = 0;
         g.entity(
            состояние,
            (float)(16.0F * K * рост * this.f),
            new org.joml.Vector3f(0.0F, боря.getBbHeight() / 2.0F, 0.0F),
            new org.joml.Quaternionf().rotateZ(3.1415927F),
            new org.joml.Quaternionf(),
            x0,
            y0,
            x1,
            y1
         );
      }
   }
'''


def fon_method(parent_call_ok):
    return '''   private void фон(GuiGraphicsExtractor g, float partialTick, double аф) {
      this.родитель.extractRenderState(g, -10000, -10000, partialTick);
      картинка(g, ЗАТЕМНЕНИЕ, 0.0, 0.0, this.width, this.height, 0, 0, 512, 288, 512, 288);
   }
'''


def process_file(path, rel, warn):
    base = os.path.basename(path)
    s = open(path, encoding='utf-8').read()
    # ---- общее ----
    s = s.replace('Кисть.', 'Brush.')
    s = re.sub(r'((?:this\.)?(?:minecraft\.getWindow\(\)|окно))\.getGuiScale\(\)', r'Brush.гс(\1)', s)
    s = re.sub(r'\.getLocation\(\)', '.location()', s) if base == 'SkillSounds.java' else s
    s = s.replace('g.drawManaged(', 'Brush.run(')
    s = s.replace('.drawCenteredString(', '.centeredText(')
    s = re.sub(r'\bthis\.minecraft\.screen\b(?!\()', 'this.minecraft.gui.screen()', s)
    s = re.sub(r'TooltipRenderUtil\.renderTooltipBackground\(', 'Brush.подложка(', s)
    s = re.sub(r'(?:g\.)?\bpose(?:\(\))?\.last\(\)\.pose\(\)', 'Brush.база()', s)
    s = fix_pose_params(s)
    s = re.sub(r'(?:g\.)?\bpose(?:\(\))?\.last\(\)\.pose\(\)', 'Brush.база()', s)
    s = fix_axis(s)
    s = fix_blit(s)
    # resize / mouseDragged
    s = re.sub(r'public void resize\(Minecraft (\w+), int (\w+), int (\w+)\) \{', r'public void resize(int \2, int \3) {', s)
    s = re.sub(r'this\.родитель\.resize\(\w+, (\w+), (\w+)\);', r'this.родитель.resize(\1, \2);', s)
    s = re.sub(r'super\.resize\(\w+, (\w+), (\w+)\);', r'super.resize(\1, \2);', s)
    s = re.sub(r'super\.mouseDragged\([^,]+,[^,]+,[^,]+,\s*([^,]+),\s*([^)]+)\)', r'super.mouseDragged(event, \1, \2)', s)
    s = re.sub(r'^[ \t]*this\.extractBackground\([^;]*\);[ \t]*\n', '', s, flags=re.M)
    # кнопки мыши: номера в 26.x другие
    s = re.sub(r'\bкнопка == 0\b', 'кнопка == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT', s)
    s = re.sub(r'\bкнопка == 1\b', 'кнопка == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT', s)
    # цвет текста: без альфы текст в 26.x невидим
    from fixes import rewrite_calls

    def текст(args):
        if len(args) >= 5 and args[0].strip() == 'this.font':
            a = [x.strip() for x in args]
            a[4] = 'Brush.цвет(' + a[4] + ')'
            return '.text(' + ', '.join(a) + ')'
        return None

    def текст_центр(args):
        if len(args) >= 5 and args[0].strip() == 'this.font':
            a = [x.strip() for x in args]
            a[4] = 'Brush.цвет(' + a[4] + ')'
            return '.centeredText(' + ', '.join(a) + ')'
        return None
    s = rewrite_calls(s, 'text', текст)
    s = rewrite_calls(s, 'centeredText', текст_центр)
    # поля старых буферов
    s = re.sub(r'^[ \t]*private TextureTarget \w+;[ \t]*\n', '', s, flags=re.M)
    # ---- по файлам ----
    if base == 'SkillsScreen.java':
        # положение мыши: берём пересчёт самой игры (xpos() в 26.x даёт другие единицы)
        s = s.replace('double px = this.minecraft.mouseHandler.xpos() * окно.getWidth() / Math.max(1, окно.getScreenWidth());',
                      'double px = this.minecraft.mouseHandler.getScaledXPos(окно) * окно.getGuiScale();')
        s = s.replace('double py = this.minecraft.mouseHandler.ypos() * окно.getHeight() / Math.max(1, окно.getScreenHeight());',
                      'double py = this.minecraft.mouseHandler.getScaledYPos(окно) * окно.getGuiScale();')
        m = re.search(r'if \(!\(q >= 1\.0\) && this\.minecraft\.level != null\) \{', s)
        if m:
            op = s.index('{', m.end() - 1)
            e1 = block_end(s, op)
            rest = s[e1 + 1:]
            m2 = re.match(r'\s*else \{', rest)
            end = e1
            if m2:
                op2 = e1 + 1 + m2.end() - 1
                end = block_end(s, op2)
            s = s[:m.start()] + 'super.extractBackground(g, mouseX, mouseY, partialTick);' + s[end + 1:]
        else:
            warn.append('SkillsScreen: не найден блок фона')
        s = s.replace('this.боря.eyes().кукла(this.кукла);', 'this.боря.setId(-1337);\n            this.боря.eyes().кукла(this.кукла);')
        s = replace_method(s, r'private void боря\(GuiGraphicsExtractor g, SkillsScreen\.Раскладка L, double рост\) \{', BORYA_METHOD, warn, 'SkillsScreen.боря')
        s = re.sub(r'^[ \t]*if \(this\.слой != null\) \{\s*this\.слой\.destroyBuffers\(\);\s*this\.слой = null;\s*\}\s*\n', '', s, flags=re.M)
        s = re.sub(r'^[ \t]*if \(this\.резкий != null\) \{\s*this\.резкий\.destroyBuffers\(\);\s*this\.резкий = null;\s*\}\s*\n', '', s, flags=re.M)
    if base in ('MineScreen.java', 'FightScreen.java'):
        s = replace_method(s, r'private void фон\(GuiGraphicsExtractor g, float partialTick, double аф\) \{', fon_method(True), warn, base + '.фон')
        s = replace_method(s, r'private static void смешать\(\) \{', QUAD_HELPERS.split('   private static void кусок')[0].rstrip('\n') + '\n', warn, base + '.смешать')
        s = replace_method(s, r'private static void кусок\(\s*GuiGraphicsExtractor g, (?:ResourceLocation|Identifier) tex[^)]*\) \{', '   private static void кусок' + QUAD_HELPERS.split('   private static void кусок')[1], warn, base + '.кусок')
        if re.search(r'private static void квадрат\(', s):
            s = replace_method(s, r'private static void квадрат\([^)]*\) \{', '', warn, base + '.квадрат')
        if base == 'MineScreen.java':
            s = replace_method(s, r'private static void свет\(GuiGraphicsExtractor g, (?:ResourceLocation|Identifier) tex[^)]*\) \{', SVET, warn, base + '.свет')
        s = replace_method(s, r'private static void спрайт\(GuiGraphicsExtractor g, (?:ResourceLocation|Identifier) s[^)]*\) \{', SPRITE.split('   private static void спрайтСлева')[0].rstrip('\n') + '\n', warn, base + '.спрайт')
        s = replace_method(s, r'private static void спрайтСлева\(GuiGraphicsExtractor g, (?:ResourceLocation|Identifier) s[^)]*\) \{', '   private static void спрайтСлева' + SPRITE.split('   private static void спрайтСлева')[1].split('   private static void заливка')[0].rstrip('\n') + '\n', warn, base + '.спрайтСлева')
        s = replace_method(s, r'private static void заливка\(GuiGraphicsExtractor g, double x0[^)]*\) \{', '   private static void заливка' + SPRITE.split('   private static void заливка')[1], warn, base + '.заливка')
        s = re.sub(r'^[ \t]*if \(this\.резкий != null\) \{\s*this\.резкий\.destroyBuffers\(\);\s*this\.резкий = null;\s*\}\s*\n', '', s, flags=re.M)
    if base == 'SkillHover.java':
        s = s.replace('String i = с.звукМеча() == null ? "weak" : с.звукМеча();', 'String звукУдара = с.звукМеча() == null ? "weak" : с.звукМеча();')
        s = s.replace('SkillSounds.звук(switch (i) {', 'SkillSounds.звук(switch (звукУдара) {')
    # импорты уничтоженных классов
    s = re.sub(r'(public void extractRenderState\(GuiGraphicsExtractor g, int \w+, int \w+, float \w+\) \{)', r'\1\n      Brush.тек = g;', s)
    for pat in BRYAN_IMPORTS_DROP:
        s = re.sub(r'^import ' + pat + r';[ \t]*\n?', '', s, flags=re.M)
        s = re.sub(r' import ' + pat + r';', '', s)
    for need in ('net.minecraft.client.renderer.RenderPipelines', 'net.minecraft.resources.Identifier',
                 'net.minecraft.client.gui.GuiGraphicsExtractor'):
        short = need.split('.')[-1]
        if re.search(r'\b' + short + r'\b', s) and ('import ' + need + ';') not in s:
            s = re.sub(r'^(package [^;]+;)', r'\1\nimport ' + need + ';', s, count=1, flags=re.M)
    if base == 'BranchScreen.java':
        # тёмные проходы-тени и прозрачные копии нельзя нарисовать цветом: в 26.x цвет предмета не задать, и тень выходила вторым предметом
        s, n = re.subn(r'(private void предмет\(GuiGraphicsExtractor g, ItemStack s, [^)]*float a\) \{\n)',
                       r'\1      if (a <= 0.02F || (r == 0.0F && gg == 0.0F && b == 0.0F)) {\n         return;\n      }\n\n', s, count=1)
        if n != 1:
            warn.append('BranchScreen.предмет: тень не отключена')
    open(path, 'w', encoding='utf-8').write(s)


def run(JV, WARN):
    for f in sorted(glob.glob(JV + 'client/skills/*.java')):
        if f.endswith('/SkillArt.java') or f.endswith('/Brush.java'):
            continue
        process_file(f, 'client/skills/' + os.path.basename(f), WARN)
