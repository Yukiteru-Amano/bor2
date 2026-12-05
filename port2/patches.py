# Ручные правки текста (точные замены). Применяются после автоматических, в самом конце.
import os, re

JV = 'src/main/java/net/donila/friend/'

def rd(p):
    return open(p, encoding='utf-8').read()

def wr(p, s):
    open(p, 'w', encoding='utf-8').write(s)

WARN = []

def edit(rel, old, new, count=1):
    p = JV + rel
    if not os.path.exists(p):
        WARN.append('нет файла ' + rel); return
    s = rd(p)
    if old not in s:
        WARN.append('не найдено в %s: %s' % (rel, old[:60].replace('\n', ' '))); return
    wr(p, s.replace(old, new) if count == 0 else s.replace(old, new, count))

def redit(rel, pat, repl, flags=re.S, must=True):
    p = JV + rel
    if not os.path.exists(p):
        WARN.append('нет файла ' + rel); return
    s = rd(p)
    t, n = re.subn(pat, repl, s, flags=flags)
    if n == 0 and must:
        WARN.append('regex не сработал в %s: %s' % (rel, pat[:60]))
    wr(p, t)

def find_close_brace(s, i):
    d = 0
    j = i
    instr = None
    while j < len(s):
        c = s[j]
        if instr:
            if c == '\\':
                j += 2; continue
            if c == instr:
                instr = None
        elif c in '"\'':
            instr = c
        elif c == '{':
            d += 1
        elif c == '}':
            d -= 1
            if d == 0:
                return j
        j += 1
    return -1

def remove_method(rel, header_pat):
    """Удаляет метод (с @Override над ним). Число строк сохраняется пустыми строками."""
    p = JV + rel
    if not os.path.exists(p):
        WARN.append('нет файла ' + rel); return
    s = rd(p)
    m = re.search(header_pat, s)
    if not m:
        WARN.append('метод не найден в %s: %s' % (rel, header_pat[:60])); return
    start = m.start()
    pre = re.search(r'(?:[ \t]*@\w+[^\n]*\n[ \t]*)+$', s[:start])
    if pre:
        start = pre.start()
    ob = s.index('{', m.end() - 1)
    cb = find_close_brace(s, ob)
    removed = s[start:cb + 1]
    wr(p, s[:start] + '\n' * removed.count('\n') + s[cb + 1:])

def add_import(rel, fq):
    p = JV + rel
    s = rd(p)
    line = 'import %s;' % fq
    if line in s:
        return
    s = re.sub(r'^(import [^\n]*;)', r'\1 ' + line, s, count=1, flags=re.M)
    wr(p, s)

def bridge_nbt(rel, key, tag='tag'):
    """readAdditionalSaveData/addAdditionalSaveData(CompoundTag) -> ValueInput/ValueOutput через NbtBridge."""
    redit(rel,
          r'public void readAdditionalSaveData\(CompoundTag %s\) \{\s*super\.readAdditionalSaveData\(%s\);' % (tag, tag),
          'public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput in) {\n'
          '      super.readAdditionalSaveData(in);\n'
          '      this.readNbt_%s(net.donila.friend.compat.NbtBridge.read(in, "%s"));\n'
          '   }\n\n'
          '   private void readNbt_%s(CompoundTag %s) {' % (key, key, key, tag))
    redit(rel,
          r'public void addAdditionalSaveData\(CompoundTag %s\) \{\s*super\.addAdditionalSaveData\(%s\);' % (tag, tag),
          'public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput out) {\n'
          '      super.addAdditionalSaveData(out);\n'
          '      CompoundTag nbt = new CompoundTag();\n'
          '      this.writeNbt_%s(nbt);\n'
          '      net.donila.friend.compat.NbtBridge.write(out, "%s", nbt);\n'
          '   }\n\n'
          '   private void writeNbt_%s(CompoundTag %s) {' % (key, key, key, tag))

def saved_data(rel):
    p = JV + rel
    if not os.path.exists(p):
        WARN.append('нет файла ' + rel); return
    s = rd(p)
    m = re.search(r'computeIfAbsent\(FACTORY, "([^"]*)"\)', s)
    if not m:
        WARN.append('SavedData без computeIfAbsent(FACTORY): ' + rel); return
    raw = m.group(1)
    name = 'places' if '\\u' in raw else re.sub(r'^mcfriend_', '', raw)
    s = s.replace(m.group(0), 'computeIfAbsent(FACTORY)')
    fm = re.search(r'(?:public |private |protected )?(?:static )?(?:final )?(?:\w+\.)*Factory<([\w.Ѐ-ӿ]+)> FACTORY = new Factory<>\(', s)
    if not fm:
        WARN.append('Factory не найдена: ' + rel); return
    open_i = fm.end() - 1
    from fixes import find_close, split_args
    cl = find_close(s, open_i)
    args = split_args(s[open_i + 1:cl])
    decl = fm.group(0)
    decl = re.sub(r'(?:\w+\.)*Factory<[\w.Ѐ-ӿ]+> FACTORY = new Factory<>\($', '', decl)
    typ = fm.group(1)
    new = '%snet.minecraft.world.level.saveddata.SavedDataType<%s> FACTORY = net.donila.friend.compat.Saved.type("%s", %s, %s' % (
        decl, typ, name, args[0], args[1])
    new_end = new + ')'
    newlines = s[fm.start():cl + 1].count('\n') - new_end.count('\n')
    s = s[:fm.start()] + new_end + ('\n' * newlines if newlines > 0 else '') + s[cl + 1:]
    s = re.sub(r'extends SavedData \{', 'extends SavedData implements net.donila.friend.compat.Saved.Nbt {', s, count=1)
    wr(p, s)

def run():
    # ---- SavedData ----
    for f in ('skills/WorldSkills.java', 'place/Book.java', 'task/Уход.java', 'home/Presence.java', 'home/Placed.java',
              'entity/OwnLoading.java', 'entity/Появление.java', 'wood/Chops.java'):
        saved_data(f)

    # ---- сущности: сохранение ----
    bridge_nbt('entity/BoryaEntity.java', 'borya')
    bridge_nbt('entity/WalkerEntity.java', 'walker')
    bridge_nbt('entity/FriendEntity.java', 'friend')

    # ---- синхронизируемый CompoundTag ----
    for f in ('entity/BoryaEntity.java', 'face/Peeper.java'):
        edit(f, 'EntityDataSerializers.COMPOUND_TAG', 'net.donila.friend.compat.Serializers.COMPOUND', 0)

    # ---- WalkerEntity ----
    w = 'entity/WalkerEntity.java'
    redit(w, r'public boolean hurt\(DamageSource (\w+), float (\w+)\) \{',
          r'public boolean hurtServer(ServerLevel hurtLevel, DamageSource \1, float \2) {')
    edit(w, 'return super.hurt(source, amount);', 'return super.hurtServer(hurtLevel, source, amount);')
    redit(w, r'protected void customServerAiStep\(\) \{\s*super\.customServerAiStep\(\);',
          'protected void customServerAiStep(ServerLevel stepLevel) {\n      super.customServerAiStep(stepLevel);')
    redit(w, r'if \(this\.swinging\) \{.*?\n      \}\n\n      this\.attackAnim = this\.swingTime / 6\.0F;', '')
    edit(w, 'Direction.getNearest(toMe.x, toMe.y, toMe.z)', 'Direction.getApproximateNearest(toMe.x, toMe.y, toMe.z)')
    remove_method(w, r'public boolean updateFluidHeightAndDoFluidPushing\(TagKey<Fluid> \w+, double \w+\) \{')
    edit(w, 'this.hasImpulse = true;', 'this.needsSync = true;')
    edit(w, 'player.getInventory().placeItemBackInInventory(held);',
         'player.getInventory().placeItemBackInInventory(held, net.minecraft.util.Prediction.SERVER_ONLY);')
    edit(w, 'list.add(stack.save(this.registryAccess(), one));',
         'one.merge((CompoundTag) net.donila.friend.compat.ItemNbt.save(this.registryAccess(), stack)); list.add(one);')
    edit(w, 'ItemStack.parse(this.registryAccess(), one)', 'net.donila.friend.compat.ItemNbt.load(this.registryAccess(), one)')

    # ---- BoryaEntity ----
    b = 'entity/BoryaEntity.java'
    redit(b, r'public boolean hurt\(DamageSource (\w+), float (\w+)\) \{',
          r'public boolean hurtServer(ServerLevel hurtLevel, DamageSource \1, float \2) {')
    edit(b, 'больно = super.hurt(откуда, сколько);', 'больно = super.hurtServer(hurtLevel, откуда, сколько);')
    edit(b, 'this.isDamageSourceBlocked(откуда)', 'false')
    remove_method(b, r'public void hurtCurrentlyUsedShield\(float \w+\) \{')
    remove_method(b, r'protected void blockUsingShield\(LivingEntity \w+\) \{')
    remove_method(b, r'public void lerpTo\(double \w+, double \w+, double \w+, float \w+, float \w+, int \w+\) \{')
    redit(b, r'public void knockback\(double (\w+), double (\w+), double (\w+)\) \{\s*if \(!this\.вЩитСейчас\) \{\s*super\.knockback\(\1, \2, \3\);',
          r'public void knockback(double \1, double \2, double \3, DamageSource kbSource, float kbAmount) {\n      if (!this.вЩитСейчас) {\n         super.knockback(\1, \2, \3, kbSource, kbAmount);')
    edit(b, 'кому.knockback(0.4, this.getX() - кому.getX(), this.getZ() - кому.getZ());',
         'кому.knockback(0.4, this.getX() - кому.getX(), this.getZ() - кому.getZ(), this.сдачиУдар(), 1.0F);')
    edit(b, 'кому.hurtMarked = true;', ';')
    edit(b, 'this.dropLeash(true, true);', 'this.dropLeash();')
    edit(b, 'SoundEvents.CAT_HURT;', 'SoundEvents.CAT_HURT_BABY.value();')
    redit(b, r'SoundEvents\.(SHIELD_BREAK|SHIELD_BLOCK),', r'SoundEvents.\1.value(),', must=False)
    edit(b, '.getHolder(СДАЧИ_ВИД)', '.get(СДАЧИ_ВИД)')
    edit(b, '.isInstantenous()', '.isInstantaneous()')
    edit(b, 'верх.getSharedSpawnPos()', 'верх.getRespawnData().pos()')
    redit(b, r'public void startSleeping\(BlockPos (\w+)\) \{', r'public boolean startSleeping(BlockPos \1) {')
    edit(b, 'super.startSleeping(где);', 'return super.startSleeping(где);')
    edit(b, 'public boolean canChangeDimensions(Level откуда, Level куда)', 'public boolean canTeleport(Level откуда, Level куда)')
    edit(b, 'public Entity changeDimension(TeleportTransition переход)', 'public Entity teleport(TeleportTransition переход)')
    edit(b, 'return super.changeDimension(переход);', 'return super.teleport(переход);')
    edit(b, 'public void onEquippedItemBroken(Item что, EquipmentSlot место)', 'public void onEquippedItemBroken(ItemStack что, EquipmentSlot место)')
    edit(b, 'protected void actuallyHurt(DamageSource откуда, float сколько) {', 'protected void actuallyHurt(ServerLevel hurtLevel, DamageSource откуда, float сколько) {')
    edit(b, 'super.actuallyHurt(откуда, сколько);', 'super.actuallyHurt(hurtLevel, откуда, сколько);')
    edit(b, 'public boolean isInvulnerableTo(DamageSource откуда) {', 'public boolean isInvulnerableTo(ServerLevel invLevel, DamageSource откуда) {')
    edit(b, 'super.isInvulnerableTo(откуда)', 'super.isInvulnerableTo(invLevel, откуда)')
    redit(b, r'public boolean teleportTo\(ServerLevel (\w+), double (\w+), double (\w+), double (\w+), Set<Relative> (\w+), float (\w+), float (\w+)\) \{\s*boolean (\w+) = super\.teleportTo\(\1, \2, \3, \4, \5, \6, \7\);',
          r'public boolean teleportTo(ServerLevel \1, double \2, double \3, double \4, Set<Relative> \5, float \6, float \7, boolean tpFlag) {\n      boolean \8 = super.teleportTo(\1, \2, \3, \4, \5, \6, \7, tpFlag);')
    redit(b, r'(\w+)\.playNotifySound\(([^,]+), SoundSource\.PLAYERS, ([\d.F]+), ([\d.F]+)\)', r'\1.playSound(\2, \3, \4)', must=False)

    # ---- все файлы: вызовы hurt, телепорт, ItemStack save/parse ----
    for root, _, files in os.walk(JV):
        for f in files:
            if not f.endswith('.java'):
                continue
            p = os.path.join(root, f)
            s = rd(p)
            t = re.sub(r'(?<!super)\.hurt\(', '.hurtOrSimulate(', s)
            t = t.replace('ItemStack.parse(this.реестры, ', 'net.donila.friend.compat.ItemNbt.load(this.реестры, ')
            t = re.sub(r'(\w+)\.save\(this\.реестры\)', r'net.donila.friend.compat.ItemNbt.save(this.реестры, \1)', t)
            if t != s:
                wr(p, t)

    for w_ in WARN:
        print('ПАТЧ:', w_)
    print('патчей с предупреждениями:', len(WARN))
