# Точечные правки кода под новый Minecraft. Сохраняет число строк (номера строк в ошибках остаются верными).
import json, os, re, sys

JV = 'src/main/java'
data = json.load(open('fixdata.json')) if os.path.exists('fixdata.json') else {}

def read(p):
    return open(p, encoding='utf-8').read()

def write(p, s):
    open(p, 'w', encoding='utf-8').write(s)

def find_close(s, i):
    """i указывает на '(' ; вернуть индекс парной ')'."""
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
        elif c == '(':
            depth += 1
        elif c == ')':
            depth -= 1
            if depth == 0:
                return j
        j += 1
    return -1

def split_args(a):
    out, depth, cur, instr = [], 0, '', None
    i = 0
    while i < len(a):
        c = a[i]
        if instr:
            cur += c
            if c == '\\':
                cur += a[i + 1]; i += 1
            elif c == instr:
                instr = None
        elif c in '"\'':
            instr = c; cur += c
        elif c in '([{<' and c != '<':
            depth += 1; cur += c
        elif c in ')]}':
            depth -= 1; cur += c
        elif c == ',' and depth == 0:
            out.append(cur.strip()); cur = ''
        else:
            cur += c
        i += 1
    if cur.strip():
        out.append(cur.strip())
    return out

OR = {  # метод -> (новое имя, значение по умолчанию | None)
    'getInt': ('getIntOr', '0'), 'getLong': ('getLongOr', '0L'), 'getBoolean': ('getBooleanOr', 'false'),
    'getFloat': ('getFloatOr', '0f'), 'getDouble': ('getDoubleOr', '0.0'), 'getString': ('getStringOr', '""'),
    'getShort': ('getShortOr', '(short) 0'), 'getByte': ('getByteOr', '(byte) 0'),
}
ARR = {'getIntArray': 'new int[0]', 'getLongArray': 'new long[0]', 'getByteArray': 'new byte[0]'}
PAT = re.compile(r'\.(getInt|getLong|getBoolean|getFloat|getDouble|getString|getShort|getByte|getCompound|getList|getIntArray|getLongArray|getByteArray)\(')

def fix_line(line):
    pos = 0
    res = ''
    while True:
        m = PAT.search(line, pos)
        if not m:
            return res + line[pos:]
        op = m.end() - 1
        cl = find_close(line, op)
        if cl < 0:
            return res + line[pos:]
        name = m.group(1)
        args = split_args(line[op + 1:cl])
        inner = fix_line(','.join(args)) if False else None
        args = [fix_line(a) for a in args]
        if name in OR and len(args) == 1:
            new = '.%s(%s, %s)' % (OR[name][0], args[0], OR[name][1])
        elif name == 'getCompound' and len(args) == 1:
            new = '.getCompoundOrEmpty(%s)' % args[0]
        elif name == 'getList' and len(args) >= 1:
            new = '.getListOrEmpty(%s)' % args[0]
        elif name in ARR and len(args) == 1:
            new = '.%s(%s).orElse(%s)' % (name, args[0], ARR[name])
        else:
            new = line[m.start():cl + 1]
        res += line[pos:m.start()] + new
        pos = cl + 1

def apply_optional():
    n = 0
    allopt = {}
    for key in ('optional', 'optional2'):
        for rel, lines in data.get(key, {}).items():
            allopt.setdefault(rel, set()).update(lines)
    for rel, lines in allopt.items():
        p = os.path.join(JV, rel)
        if not os.path.exists(p):
            continue
        src = read(p).split('\n')
        for ln in lines:
            if 1 <= ln <= len(src):
                new = re.sub(r'\.contains\(("[^"]*"), \d+\)', r'.contains(\1)', fix_line(src[ln - 1]))
                if new != src[ln - 1]:
                    src[ln - 1] = new
                    n += 1
        write(p, '\n'.join(src))
    print('optional fixes:', n)

CLASS_RENAMES = {
    'GuiGraphics': 'GuiGraphicsExtractor',
    'MobSpawnType': 'EntitySpawnReason',
    'DimensionTransition': 'TeleportTransition',
    'ServerWorldEvents': 'ServerLevelEvents',
    'ServerEntityWorldChangeEvents': 'ServerEntityLevelChangeEvents',
    'RelativeMovement': 'Relative',
    'ThrownPotion': 'AbstractThrownPotion',
    'EnderMan': 'Enderman',
}
ROOTS = ('net.minecraft.', 'com.mojang.blaze3d.', 'com.mojang.math.', 'net.fabricmc.fabric.api.')

def load_index():
    idx = {}   # простое имя -> [fqn]
    full = set()
    for l in open('apiindex.txt', encoding='utf-8'):
        l = l.strip()
        if not l:
            continue
        fq = l.replace('$', '.')
        full.add(fq)
        simple = fq.rsplit('.', 1)[-1]
        idx.setdefault(simple, []).append(fq)
    return idx, full

def common(a, b):
    n = 0
    for x, y in zip(a.split('.'), b.split('.')):
        if x != y:
            break
        n += 1
    return n

def repair_imports():
    idx, full = load_index()
    unresolved = {}
    fixed = 0
    imp = re.compile(r'^import (static )?([a-zA-Z0-9_.]+)(\.\*)?;$')
    for root, _, files in os.walk(JV):
        for f in files:
            if not f.endswith('.java'):
                continue
            p = os.path.join(root, f)
            lines = read(p).split('\n')
            changed = False
            for i, l in enumerate(lines):
                m = imp.match(l.strip())
                if not m or m.group(3) or not m.group(2).startswith(ROOTS):
                    continue
                st, fq = m.group(1) or '', m.group(2)
                # для static: класс - всё до последней точки
                cls = fq.rsplit('.', 1)[0] if st else fq
                tail = ('.' + fq.rsplit('.', 1)[1]) if st else ''
                for old, new in CLASS_RENAMES.items():
                    if cls.endswith('.' + old):
                        cls = cls[:-len(old)] + new
                if cls in full:
                    nl = 'import %s%s%s;' % (st, cls, tail)
                    if nl != l.strip():
                        lines[i] = nl; changed = True
                    continue
                simple = cls.rsplit('.', 1)[-1]
                cands = idx.get(simple, [])
                if len(cands) > 1:
                    best = max(common(c, cls) for c in cands)
                    cands = [c for c in cands if common(c, cls) == best]
                if len(cands) == 1:
                    lines[i] = 'import %s%s%s;' % (st, cands[0], tail)
                    changed = True; fixed += 1
                else:
                    unresolved.setdefault(cls, []).append(os.path.relpath(p, JV))
            if changed:
                write(p, '\n'.join(lines))
    print('imports repaired:', fixed, 'unresolved:', len(unresolved))
    os.makedirs('../out', exist_ok=True)
    with open('../out/unresolved_imports.txt', 'w', encoding='utf-8') as o:
        for k, v in sorted(unresolved.items(), key=lambda kv: -len(kv[1])):
            o.write('%3d %s  <- %s\n' % (len(v), k, ', '.join(v[:3])))

def rename_classes():
    n = 0
    for root, _, files in os.walk(JV):
        for f in files:
            if f.endswith('.java'):
                p = os.path.join(root, f)
                s = read(p)
                t = s
                for old, new in CLASS_RENAMES.items():
                    t = re.sub(r'\b%s\b' % old, new, t)
                if t != s:
                    write(p, t); n += 1
    print('class renames in files:', n)


# ---------- вызовы с разбором аргументов (число строк сохраняется) ----------
def rewrite_calls(text, name, fn):
    """Заменяет вызовы `.name(args)` результатом fn(args:list[str]) (или None, чтобы не трогать)."""
    pat = re.compile(r'\.' + re.escape(name) + r'\(')
    pos, res = 0, ''
    while True:
        m = pat.search(text, pos)
        if not m:
            return res + text[pos:]
        op = m.end() - 1
        cl = find_close(text, op)
        if cl < 0:
            return res + text[pos:]
        inner = text[op + 1:cl]
        args = [rewrite_calls(a, name, fn) for a in split_args(inner)]
        new = fn(args)
        if new is None:
            res += text[pos:cl + 1]
        else:
            lost = text[m.start():cl + 1].count('\n') - new.count('\n')
            res += text[pos:m.start()] + new + ('\n' * lost if lost > 0 else '')
        pos = cl + 1

COLORS = {'WHITE': 'white', 'ORANGE': 'orange', 'MAGENTA': 'magenta', 'LIGHT_BLUE': 'lightBlue', 'YELLOW': 'yellow',
          'LIME': 'lime', 'PINK': 'pink', 'GRAY': 'gray', 'LIGHT_GRAY': 'lightGray', 'CYAN': 'cyan',
          'PURPLE': 'purple', 'BLUE': 'blue', 'BROWN': 'brown', 'GREEN': 'green', 'RED': 'red', 'BLACK': 'black'}

def entity_type_consts():
    consts, inside = set(), False
    for l in open('apiindex_entitytypes.txt', encoding='utf-8'):
        consts.add(l.strip())
    return consts

def global_rewrites():
    et = entity_type_consts()
    n = 0
    for root, _, files in os.walk(JV):
        for f in files:
            if not f.endswith('.java'):
                continue
            p = os.path.join(root, f)
            s = read(p)
            t = s
            t = rewrite_calls(t, 'displayClientMessage', lambda a: (
                '.sendOverlayMessage(%s)' % a[0] if len(a) == 2 and a[1] == 'true' else
                '.sendSystemMessage(%s)' % a[0] if len(a) == 2 and a[1] == 'false' else None))
            t = rewrite_calls(t, 'moveTo', lambda a: '.snapTo(%s)' % ', '.join(a) if len(a) == 5 else None)
            t = rewrite_calls(t, 'swing', lambda a: (
                '.swing(%s, net.minecraft.world.item.component.SwingAnimation.DEFAULT)' % a[0] if len(a) == 1 else None))
            t = re.sub(r'\.getMinBuildHeight\(\)', '.getMinY()', t)
            t = re.sub(r'\.getMaxBuildHeight\(\)', '.getMaxY()', t)
            t = re.sub(r'\.getDayTime\(\)', '.getOverworldClockTime()', t)
            t = re.sub(r'\.isDay\(\)', '.isBrightOutside()', t)
            t = re.sub(r'\.serverLevel\(\)', '.level()', t)
            t = re.sub(r'\b(Blocks|Items)\.(%s)_(BED|WOOL|CARPET|STAINED_GLASS)\b' % '|'.join(sorted(COLORS, key=len, reverse=True)),
                       lambda m: '%s.%s.%s()' % (m.group(1), m.group(3), COLORS[m.group(2)]), t)
            used = set()
            def et_sub(m):
                if m.group(1) in et:
                    used.add(1)
                    return 'EntityTypes.' + m.group(1)
                return m.group(0)
            t = re.sub(r'\bEntityType\.([A-Z][A-Z0-9_]*)\b(?!\s*\()', et_sub, t)
            if used and 'import net.minecraft.world.entity.EntityTypes;' not in t:
                # импорт в той же строке, что и первый import: число строк не меняется
                t = re.sub(r'^(import [^\n]*;)', r'\1 import net.minecraft.world.entity.EntityTypes;', t, count=1, flags=re.M)
            if t != s:
                write(p, t); n += 1
    print('global rewrites in files:', n)

# ---------- круг 5 ----------
def apply_line_fixes():
    n = 0
    for key in ('chunkpos', 'chunkctor', 'random', 'selected', 'invitems'):
        for rel, lines in data.get(key, {}).items():
            p = os.path.join(JV, rel)
            if not os.path.exists(p):
                continue
            src = read(p).split('\n')
            for ln in lines:
                if not (1 <= ln <= len(src)):
                    continue
                l = src[ln - 1]
                o = l
                if key == 'chunkpos':
                    l = re.sub(r'\.(x|z)\b(?!\s*\()', r'.\1()', l)
                elif key == 'chunkctor':
                    def cc(m):
                        a = m.group(1)
                        return 'ChunkPos.unpack(%s)' % a if a.endswith('getValue()') else 'ChunkPos.containing(%s)' % a
                    l = re.sub(r'new ChunkPos\(([^,()]*(?:\([^()]*\))?[^,()]*)\)', cc, l)
                elif key == 'random':
                    l = re.sub(r'\.random\b(?!\s*\()', '.getRandom()', l)
                elif key == 'selected':
                    l = re.sub(r'([\w.()]+)\.selected\s*=\s*([^;=]+);', r'\1.setSelectedSlot(\2);', l)
                    l = re.sub(r'\.selected\b(?!\s*=[^=])', '.getSelectedSlot()', l)
                elif key == 'invitems':
                    l = l.replace('.getInventory().items', '.getInventory().getNonEquipmentItems()')
                if l != o:
                    src[ln - 1] = l; n += 1
            write(p, '\n'.join(src))
    print('line fixes:', n)

def global_rewrites2():
    n = 0
    for root, _, files in os.walk(JV):
        for f in files:
            if not f.endswith('.java'):
                continue
            p = os.path.join(root, f)
            s = read(p)
            t = s
            t = t.replace('PayloadTypeRegistry.playS2C()', 'PayloadTypeRegistry.clientboundPlay()')
            t = t.replace('PayloadTypeRegistry.playC2S()', 'PayloadTypeRegistry.serverboundPlay()')
            t = re.sub(r'\.getTags\(\)', '.entityTags()', t)
            t = re.sub(r'\.location\(\)', '.identifier()', t)
            t = re.sub(r'\b(\w[\w.]*(?:\([^()]*\))?)\.isNight\(\)', r'!\1.isBrightOutside()', t)
            t = t.replace('ChunkPos.asLong(', 'ChunkPos.pack(')
            t = t.replace('.getChunkPos().toLong()', '.getChunkPos().pack()')
            t = t.replace('.getMinSection()', '.getMinSectionY()').replace('.getMaxSection()', '.getMaxSectionY()')
            t = t.replace('.registryOrThrow(', '.lookupOrThrow(')
            t = re.sub(r'\.hasPermission\(\d\)', '.getServer() != null', t)
            t = re.sub(r'\bBlockTags\.((?:COAL|REDSTONE|LAPIS|EMERALD|DIAMOND)_ORES)\b',
                       r'net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags.\1', t)
            t = re.sub(r'\.blocksMotion\(\)', '.isSolid()', t)
            t = re.sub(r'([\w.()]+)\.getLevelData\(\)\.isRaining\(\)', r'\1.isRaining()', t)
            t = t.replace('this.spawnAtLocation(', 'this.spawnAtLocation((net.minecraft.server.level.ServerLevel) this.level(), ')
            t = rewrite_calls(t, 'getPrecipitationAt', lambda a: '.getPrecipitationAt(%s, 63)' % a[0] if len(a) == 1 else None)
            t = rewrite_calls(t, 'hasUUID', lambda a: '.contains(%s)' % a[0] if len(a) == 1 else None)
            t = rewrite_calls(t, 'getUUID', lambda a: '.read(%s, net.minecraft.core.UUIDUtil.CODEC).orElse(null)' % a[0] if len(a) == 1 else None)
            t = rewrite_calls(t, 'putUUID', lambda a: '.store(%s, net.minecraft.core.UUIDUtil.CODEC, %s)' % (a[0], a[1]) if len(a) == 2 else None)
            if t != s:
                write(p, t); n += 1
    print('global rewrites 2 in files:', n)

# ---------- предметы и результат использования (круг 6) ----------
GEAR_IMPORT = 'import net.donila.friend.compat.Gear;'
REMOVED_IMPORTS = ('TieredItem', 'ArmorItem', 'PickaxeItem', 'SwordItem', 'AxeItem', 'DiggerItem', 'BedItem', 'Tiers')

def item_rewrites():
    n = 0
    E = r'(?<![\w.)])((?:\w+(?:\([^()]*\))?\.)*\w+(?:\([^()]*\))?)'
    for root, _, files in os.walk(JV):
        for f in files:
            if not f.endswith('.java'):
                continue
            p = os.path.join(root, f)
            s = read(p)
            t = s
            # убираем импорты исчезнувших классов (строка остаётся: число строк прежнее)
            for c in REMOVED_IMPORTS:
                t = re.sub(r'^import net\.minecraft\.world\.item\.%s;' % c, GEAR_IMPORT, t, flags=re.M)
            t = re.sub(r'^import net\.minecraft\.world\.InteractionResultHolder;', 'import net.minecraft.world.InteractionResult;', t, flags=re.M)
            t = re.sub(E + r'\.getItem\(\) instanceof SwordItem && \1\.getItem\(\) instanceof TieredItem (\w+)',
                       r'Gear.isSword(\1) && Gear.tiered(\1) instanceof Gear.Tiered \2', t)
            t = re.sub(E + r'\.getItem\(\) instanceof AxeItem && \1\.getItem\(\) instanceof TieredItem (\w+)',
                       r'Gear.isAxe(\1) && Gear.tiered(\1) instanceof Gear.Tiered \2', t)
            t = re.sub(E + r'\.getItem\(\) instanceof TieredItem (\w+)', r'Gear.tiered(\1) instanceof Gear.Tiered \2', t)
            t = re.sub(E + r'\.getItem\(\) instanceof ArmorItem (\w+)', r'Gear.armored(\1) instanceof Gear.Armored \2', t)
            t = re.sub(E + r'\.getItem\(\) instanceof TieredItem\b', r'Gear.tiered(\1) != null', t)
            t = re.sub(E + r'\.getItem\(\) instanceof ArmorItem\b', r'Gear.armored(\1) != null', t)
            t = re.sub(E + r'\.getItem\(\) instanceof PickaxeItem\b', r'Gear.isPickaxe(\1)', t)
            t = re.sub(E + r'\.getItem\(\) instanceof SwordItem\b', r'Gear.isSword(\1)', t)
            t = re.sub(E + r'\.getItem\(\) instanceof AxeItem\b', r'Gear.isAxe(\1)', t)
            t = re.sub(E + r'\.getItem\(\) instanceof DiggerItem\b', r'Gear.isDigger(\1)', t)
            t = re.sub(E + r'\.getItem\(\) instanceof BedItem\b', r'Gear.isBed(\1)', t)
            t = re.sub(r'\b(\w+) instanceof PickaxeItem\b', r'Gear.isPickaxeItem(\1)', t)
            t = re.sub(r'\(\(BedItem\)((?:\w+(?:\([^()]*\))?\.)*\w+(?:\([^()]*\))?)\.getItem\(\)\)\.getBlock\(\)', r'Gear.bedBlock(\1)', t)
            t = t.replace('Holder<ArmorMaterial>', 'Gear.Mat')
            t = re.sub(r'\bArmorMaterials\.(LEATHER|CHAIN|IRON|GOLD|DIAMOND|TURTLE|NETHERITE)\b', r'Gear.Mat.\1', t)
            t = re.sub(r'\bTiers\.(WOOD|STONE|IRON|GOLD|DIAMOND|NETHERITE)\b', r'Gear.Tier.\1', t)
            # результат использования предмета
            t = t.replace('public InteractionResultHolder<ItemStack> use(', 'public InteractionResult use(')
            t = re.sub(r'InteractionResultHolder\.(success|sidedSuccess)\(', 'InteractionResult.SUCCESS_WRAP(', t)
            t = re.sub(r'InteractionResultHolder\.fail\(', 'InteractionResult.FAIL_WRAP(', t)
            t = re.sub(r'InteractionResultHolder\.consume\(', 'InteractionResult.CONSUME_WRAP(', t)
            t = re.sub(r'InteractionResultHolder\.pass\(', 'InteractionResult.PASS_WRAP(', t)
            for tok, new in (('SUCCESS_WRAP', 'SUCCESS'), ('FAIL_WRAP', 'FAIL'), ('CONSUME_WRAP', 'CONSUME'), ('PASS_WRAP', 'PASS')):
                pat = re.compile(r'InteractionResult\.' + tok + r'\(')
                pos, res = 0, ''
                while True:
                    m = pat.search(t, pos)
                    if not m:
                        res += t[pos:]
                        break
                    cl = find_close(t, m.end() - 1)
                    inner = t[m.end():cl]
                    res += t[pos:m.start()] + 'InteractionResult.' + new + ('\n' * inner.count('\n'))
                    pos = cl + 1
                t = res
            if 'Gear.' in t and GEAR_IMPORT not in t:
                t = re.sub(r'^(import [^\n]*;)', r'\1 ' + GEAR_IMPORT, t, count=1, flags=re.M)
            if t != s:
                write(p, t); n += 1
    print('item rewrites in files:', n)

# ---------- круг 8 ----------
def global_rewrites3():
    n = 0
    for root, _, files in os.walk(JV):
        for f in files:
            if not f.endswith('.java'):
                continue
            p = os.path.join(root, f)
            s = read(p)
            t = s
            t = re.sub(r'\b(\w+)\.spawnAtLocation\(([^(),]*(?:\([^()]*\))?[^(),]*)\)',
                       r'\1.spawnAtLocation((net.minecraft.server.level.ServerLevel) \1.level(), \2)', t)
            t = rewrite_calls(t, 'playNotifySound', lambda a: '.playSound(%s, %s, %s)' % (a[0], a[2], a[3]) if len(a) == 4 else None)
            t = re.sub(r'\b(?!super\b)(\w+)\.knockback\(([^;]*?)\);',
                       lambda m: (m.group(0) if len(split_args(m.group(2))) != 3 else
                                  '%s.knockback(%s, %s.damageSources().generic(), 1.0F);' % (m.group(1), m.group(2), m.group(1))), t)
            t = rewrite_calls(t, 'moveTo', lambda a: '.setPos(%s)' % ', '.join(a) if len(a) == 3 else None)
            t = re.sub(r'\b((?:EntityTypes|ModEntities)\.\w+)\.create\((\w+)\)',
                       r'\1.create(\2, net.minecraft.world.entity.EntitySpawnReason.COMMAND)', t)
            t = t.replace('Direction.getNearest(', 'Direction.getApproximateNearest(')
            t = t.replace('ChunkPos::toLong', 'ChunkPos::pack')
            t = re.sub(r'(?<!\.)\b(\w+)\.toLong\(\)', r'\1.pack()', t)
            t = t.replace('.getSharedSpawnPos()', '.getRespawnData().pos()')
            t = re.sub(r'(\w+)\.getRespawnPosition\(\)', r'net.donila.friend.compat.Respawn.pos(\1)', t)
            t = re.sub(r'(\w+)\.getRespawnDimension\(\)', r'net.donila.friend.compat.Respawn.dim(\1)', t)
            t = re.sub(r'([\w.()]+)\.getMoonPhase\(\)', r'net.donila.friend.compat.Sky.moonPhase(\1)', t)
            t = re.sub(r'([\w.()]+)\.getSunAngle\(1\.0F\)', r'net.donila.friend.compat.Sky.sunAngle(\1)', t)
            t = re.sub(r'\.coldEnoughToSnow\((\w+)\)', r'.coldEnoughToSnow(\1, 63)', t)
            t = re.sub(r'([\w.()]+)\.getLevelData\(\)\.isThundering\(\)', r'\1.isThundering()', t)
            t = re.sub(r'BuiltInRegistries\.(\w+)\.get\(', r'BuiltInRegistries.\1.getValue(', t)
            t = re.sub(r'\b(игрок|to)\.server\b(?!\()', r'\1.level().getServer()', t)
            t = t.replace('.hasImpulse = true', '.needsSync = true')
            t = t.replace('net.minecraft.world.entity.projectile.AbstractArrow', 'net.minecraft.world.entity.projectile.arrow.AbstractArrow')
            t = rewrite_calls(t, 'doHurtTarget', lambda a: None)
            t = re.sub(r'(\w+)\.doHurtTarget\((\w+)\)', r'\1.doHurtTarget((net.minecraft.server.level.ServerLevel) \1.level(), \2)', t)
            t = re.sub(r'([\w.()]+)\.getCenter\(\)', r'net.minecraft.world.phys.Vec3.atCenterOf(\1)', t) if f == 'Wheel.java' else t
            t = t.replace('SoundEvents.CAT_HURT,', 'SoundEvents.CAT_HURT_BABY.value(),').replace('SoundEvents.CAT_PURR,', 'SoundEvents.CAT_PURR_BABY.value(),')
            t = t.replace('writeResourceLocation(', 'writeIdentifier(').replace('readResourceLocation()', 'readIdentifier()')
            t = re.sub(r'^import net\.minecraft\.world\.level\.saveddata\.SavedData\.Factory;', '', t, flags=re.M)
            if '/mixin/' in p.replace(os.sep, '/'):
                t = re.sub(r'\(([A-Z]\w*)\)this\b', r'(\1)(Object)this', t)
            if t != s:
                write(p, t); n += 1
    print('global rewrites 3 in files:', n)

if __name__ == '__main__':
    apply_optional()
    rename_classes()
    global_rewrites()
    apply_line_fixes()
    global_rewrites2()
    item_rewrites()
    global_rewrites3()
    repair_imports()
