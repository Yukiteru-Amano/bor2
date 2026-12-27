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

def gsub(rel, pat, repl, flags=re.S, must=True):
    redit(rel, pat, repl, flags=flags, must=must)

def run2():
    from fixes import rewrite_calls
    # --- вход/выход ядра ---
    edit('entity/Steering.java', 'import net.minecraft.world.entity.ai.control.MoveControl.Operation;', '')
    o = 'entity/OwnLoading.java'
    gsub(o, r'public static final TicketType<ChunkPos> БИЛЕТ = [^;]+;',
         'public static final TicketType БИЛЕТ = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);')
    gsub(o, r'public static final TicketType<ChunkPos> БУДИЛЬНИК = [^;]+;',
         'public static final TicketType БУДИЛЬНИК = new TicketType(1200L, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION);')
    gsub(o, r'(add|remove)RegionTicket\(([^,]+), ([^,]+), ([^,]+), [^;]+\);', lambda m: '%sTicketWithRadius(%s, %s, %s);' % (m.group(1), m.group(2), m.group(3), m.group(4)))
    # --- регистрации ---
    for f, nm in (('entity/ModEntities.java', None), ('face/Peepers.java', None)):
        gsub(f, r'\.build\("(\w+)"\)', r'.build(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE, McFriend.id("\1")))', must=False)
    for f in ('face/Peepers.java', 'item/ModItems.java'):
        edit(f, 'import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;', 'import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;')
        edit(f, 'ItemGroupEvents.modifyEntriesEvent(TOOLS)', 'CreativeModeTabEvents.modifyOutputEvent(TOOLS)')
    edit('McFriend.java', 'ServerTickEvents.END_WORLD_TICK', 'ServerTickEvents.END_LEVEL_TICK')
    edit('task/ДругойМир.java', 'AFTER_PLAYER_CHANGE_WORLD', 'AFTER_PLAYER_CHANGE_LEVEL')
    edit('task/ДругойМир.java', 'ты.server.getAllLevels()', 'ты.level().getServer().getAllLevels()')
    edit('task/ДругойМир.java', 'мир.getForcedChunks()', 'мир.getForceLoadedChunks()')
    # --- Peeper ---
    gsub('face/Peeper.java', r'public boolean hurt\(DamageSource (\w+), float (\w+)\) \{\s*boolean (\w+) = super\.hurt\(\1, \2\);\s*if \(\3 && !this\.level\(\)\.isClientSide\(\)\) \{',
         r'public boolean hurtServer(ServerLevel hurtLevel, DamageSource \1, float \2) {\n      boolean \3 = super.hurtServer(hurtLevel, \1, \2);\n      if (\3) {')
    add_import('face/Peeper.java', 'net.minecraft.server.level.ServerLevel')
    # --- Борья ---
    b = 'entity/BoryaEntity.java'
    edit(b, 'protected void customServerAiStep() {\n      super.customServerAiStep();', 'protected void customServerAiStep(ServerLevel stepLevel) {\n      super.customServerAiStep(stepLevel);')
    edit(b, 'this.changeDimension(', 'this.teleport(')
    edit(b, 'this.кирка.сломалась(this, что);', 'this.кирка.сломалась(this, что.getItem());')
    # --- Friend ---
    fr = 'entity/FriendEntity.java'
    edit(fr, 'protected void customServerAiStep() {\n      super.customServerAiStep();', 'protected void customServerAiStep(ServerLevel stepLevel) {\n      super.customServerAiStep(stepLevel);')
    edit(fr, 'InteractionResult.sidedSuccess(this.level().isClientSide())', 'InteractionResult.SUCCESS')
    gsub(fr, r'\n      if \(this\.swinging\) \{.*?this\.attackAnim = this\.swingTime / 6\.0F;', '')
    edit(fr, 'public boolean wantsToPickUp(ItemStack stack) {', 'public boolean wantsToPickUp(ServerLevel pickLevel, ItemStack stack) {')
    edit(fr, 'protected void pickUpItem(ItemEntity item) {', 'protected void pickUpItem(ServerLevel pickLevel, ItemEntity item) {')
    edit(fr, 'this.bag.createTag(this.registryAccess())', 'net.donila.friend.compat.ItemNbt.saveContainer(this.registryAccess(), this.bag)')
    edit(fr, 'this.bag.fromTag(tag.getListOrEmpty("Bag"), this.registryAccess());', 'net.donila.friend.compat.ItemNbt.loadContainer(this.registryAccess(), this.bag, tag.getListOrEmpty("Bag"));')
    add_import(fr, 'net.minecraft.server.level.ServerLevel')
    # --- Borya bag slot icon ---
    gsub('entity/BoryaBag.java', r'public Pair<Identifier, Identifier> getNoItemIcon\(\) \{\s*return this\.контур == null \? null : Pair\.of\(InventoryMenu\.BLOCK_ATLAS, this\.контур\);',
         'public Identifier getNoItemIcon() {\n         return this.контур;')
    # --- NBT: Optional-геттеры ---
    for f in ('task/ПодЗемлёй.java', 'task/Кирка.java', 'task/ЗапасЖелеза.java', 'task/Роща.java', 'home/HomeMemory.java',
              'diary/Diary.java', 'wood/Chops.java', 'face/Face.java'):
        gsub(f, r'\.getInt\(("[^"]*"|\w+)\)', r'.getIntOr(\1, 0)', must=False)
        gsub(f, r'\.getDouble\(("[^"]*"|\w+)\)', r'.getDoubleOr(\1, 0.0)', must=False)
        gsub(f, r'\.getString\(("[^"]*"|\w+)\)', r'.getStringOr(\1, "")', must=False)
        gsub(f, r'\.getBoolean\(("[^"]*"|\w+)\)', r'.getBooleanOr(\1, false)', must=False)
        gsub(f, r'\.getLong\(("[^"]*"|\w+)\)', r'.getLongOr(\1, 0L)', must=False)
    for f in ('task/Постройки.java', 'wood/Chops.java'):
        gsub(f, r'(\w+)\.getAsString\(\)', r'\1.asString().orElse("")', must=False)
    # --- спавнер, здания ---
    gsub('task/Постройки.java', r'CompoundTag т = с\.getSpawner\(\)\.save\(new CompoundTag\(\)\);\s*String id = т\.getCompound\("SpawnData"\)\.getCompound\("entity"\)\.getString\("id"\);',
         'var сущность = с.getSpawner().getOrCreateDisplayEntity(с.getLevel(), с.getBlockPos());\n      String id = сущность == null ? "" : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(сущность.getType()).toString();')
    gsub('task/Постройки.java', r'&& !s\.is\(Blocks\.WAXED_COPPER_BULB\)', '&& !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().matches("waxed_.*copper_bulb|waxed_chiseled_copper")')
    gsub('task/Постройки.java', r'&& !s\.is\(Blocks\.WAXED_OXIDIZED_COPPER_BULB\)', '')
    gsub('task/Постройки.java', r'&& !s\.is\(Blocks\.WAXED_CHISELED_COPPER\)', '')
    # --- теги ---
    edit('task/Sights.java', 'BlockTags.TALL_FLOWERS', 'BlockTags.FLOWERS')
    edit('task/Цветок.java', 'ItemTags.FLOWERS', 'net.minecraft.tags.BlockItemTags.FLOWERS.item()')
    for f in ('task/Снаряжение.java',):
        gsub(f, r'(\w+)\.getType\(\)\.is\((EntityTypeTags\.\w+)\)', r'net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(\1.getType()).is(\2)', must=False)
    # --- еда ---
    edit('nodes/Rules.java', 'import net.minecraft.world.food.FoodProperties.PossibleEffect;', '')
    edit('task/Поесть.java', 'import net.minecraft.world.food.FoodProperties.PossibleEffect;', '')
    gsub('nodes/Rules.java', r'FoodProperties food = stack\.get\(DataComponents\.FOOD\);\s*if \(food == null\) \{\s*return false;\s*\} else \{\s*for \(PossibleEffect.*?return false;\s*\}',
         'return net.donila.friend.compat.Eat.poisons(stack);')
    gsub('task/Поесть.java', r'for \(PossibleEffect что : еда\.effects\(\)\) \{\s*if \(!что\.effect\(\)\.getEffect\(\)\.value\(\)\.isBeneficial\(\)\) \{\s*return true;\s*\}\s*\}\s*return false;',
         'return net.donila.friend.compat.Eat.poisons(s);')
    edit('food/Food.java', 'Math.max(1, Math.round(food.eatSeconds() * 20.0F))', 'net.donila.friend.compat.Eat.chewTicks(stack)')
    edit('task/Поесть.java', 'who.eat(мир, s.copyWithCount(1), s.get(DataComponents.FOOD));', 'net.donila.friend.compat.Eat.eat(who, мир, s.copyWithCount(1));')
    # --- топливо ---
    for f in ('task/ЗапасЖелеза.java', 'task/Печка.java'):
        gsub(f, r'AbstractFurnaceBlockEntity\.isFuel\(', 'net.donila.friend.compat.Fuel.isFuel(', must=False)
        gsub(f, r'AbstractFurnaceBlockEntity\.getFuel\(\)\.getOrDefault\(([^,()]+(?:\(\))?), 0\)', r'net.donila.friend.compat.Fuel.burn(\1)', must=False)
    # --- капли ---
    edit('task/Разглядывает.java', 'import net.minecraft.world.level.block.state.properties.DripstoneThickness;', 'import net.minecraft.world.level.block.state.properties.SpeleothemThickness;')
    edit('task/Разглядывает.java', 'DripstoneThickness.TIP', 'SpeleothemThickness.TIP')
    # --- рецепты ---
    edit('task/ДеревянныеВещи.java', 'мир.getRecipeManager()', 'мир.recipeAccess()')
    edit('task/ДеревянныеВещи.java', 'р.value().assemble(вход, мир.registryAccess())', 'р.value().assemble(вход)')
    # --- ближайшие ---
    edit('task/Enemies.java', 'моб.level().getNearestPlayer(условия, моб, x, y, z)', '((net.minecraft.server.level.ServerLevel)моб.level()).getNearestPlayer(условия, моб, x, y, z)')
    edit('task/Enemies.java', 'моб.level().getNearestEntity(бори, условия, моб, x, y, z)', '((net.minecraft.server.level.ServerLevel)моб.level()).getNearestEntity(бори, условия, моб, x, y, z)')
    edit('mixin/MobTargetsBorya.java', 'this.mob.level().getNearestEntity(бори, this.targetConditions, this.mob, x, y, z)', '((net.minecraft.server.level.ServerLevel)this.mob.level()).getNearestEntity(бори, this.targetConditions, this.mob, x, y, z)')
    edit('perception/Ears.java', 'ResourceKey::location', 'ResourceKey::identifier')
    edit('home/HomeEvents.java', 'LinkedHashMap клетки = new LinkedHashMap();', 'LinkedHashMap<Long, BlockState> клетки = new LinkedHashMap<>();')
    edit('task/ЗаСаженцами.java', 'List var5 =', 'List<net.minecraft.world.phys.AABB> var5 =')
    # --- Threat / Fight ---
    edit('task/Threat.java', 'нейтральный.isAngryAtAllPlayers(моб.level())', 'нейтральный.isAngryAtAllPlayers((net.minecraft.server.level.ServerLevel)моб.level())')
    edit('task/Threat.java', 'UUID на = нейтральный.getPersistentAngerTarget();', 'var рефНа = нейтральный.getPersistentAngerTarget();\n            UUID на = рефНа == null ? null : рефНа.getUUID();')
    edit('task/Fight.java', 'мир.getChunkSource().broadcast(who,', 'мир.getChunkSource().sendToTrackingPlayers(who,')
    edit('task/Fight.java', 'злится.setPersistentAngerTarget(былНа.getUUID());', 'злится.setPersistentAngerTarget(net.minecraft.world.entity.EntityReference.<net.minecraft.world.entity.LivingEntity>of(былНа));')
    edit('task/Teleport.java', 'who.getServer()', 'who.level().getServer()', 0)
    # --- блоки/структуры ---
    for f in ('move/Snapshot.java', 'move/Carved.java'):
        edit(f, 'public int getMinBuildHeight() {', 'public int getMinY() {')
    edit('move/Snapshot.java', 'level.dimensionType().ultraWarm()', 'level.dimension() == net.minecraft.world.level.Level.NETHER')
    edit('move/Heat.java', 'live.dimensionType().ultraWarm()', 'live.dimension() == net.minecraft.world.level.Level.NETHER')
    edit('diary/Where.java', 'BlockPos.withinManhattan(ноги, 4, 2, 4)', 'net.donila.friend.compat.Near.manhattan(ноги, 4, 2, 4)')
    edit('item/Stamp.java', 'BuiltInRegistries.BLOCK.asLookup()', 'BuiltInRegistries.BLOCK')
    st = 'home/Structures.java'
    edit(st, 'Structure постройка = реестр.get(имя);', 'Structure постройка = реестр.getValue(имя);')
    gsub(st, r'StructureStart начало = постройка\.generate\(.*?биом -> true\s*\);', 'StructureStart начало = null;')
    edit(st, 'StructureStart начало = null;\n         if (!начало.isValid()) {', 'StructureStart начало = null;\n         if (начало == null || !начало.isValid()) {')
    edit(st, 'getStructureWithPieceAt(где, постройка)', 'getStructureWithPieceAt(где.getX(), где.getY(), где.getZ(), постройка)', 0)
    edit(st, 'startsForStructure(new ChunkPos(cx + dx, cz + dz), ', 'startsForStructure(cx + dx, cz + dz, ')
    # --- телепорт, свинг ---
    for f in ('item/Call.java',):
        gsub(f, r'server\.teleportTo\(world, x, walker\.getY\(\), z, server\.getYRot\(\), server\.getXRot\(\)\);',
             'server.teleportTo(world, x, walker.getY(), z, java.util.Set.of(), server.getYRot(), server.getXRot(), true);')
    gsub('drop/Toss.java', r'(\.swing\(InteractionHand\.\w+, net\.minecraft\.world\.item\.component\.SwingAnimation\.DEFAULT)\)', r'\1, true)', must=False)
    # --- чат ---
    gsub('talk/Talk.java', r'new ClickEvent\(Action\.RUN_COMMAND, ', 'new ClickEvent.RunCommand(')
    gsub('talk/Talk.java', r'new HoverEvent\(\s*net\.minecraft\.network\.chat\.HoverEvent\.Action\.SHOW_TEXT,\s*', 'new net.minecraft.network.chat.HoverEvent.ShowText(')
    # --- злые вокруг Бори ---
    z = 'entity/ЗлыеВокругБори.java'
    edit(z, 'мир.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)', 'мир.getGameRules().get(GameRules.SPAWN_MOBS)')
    gsub(z, r'NaturalSpawner\.spawnCategoryForChunk\(.*?\}\);', '')
    edit(z, 'мир.isNaturalSpawningAllowed(к) && ', '')
    # --- команда ---
    c = 'debug/BoryaCommand.java'
    edit(c, 'import net.minecraft.world.item.component.Unbreakable;', '')
    edit(c, 'new Unbreakable(false)', 'net.minecraft.util.Unit.INSTANCE')
    edit(c, '.suggests(SuggestionProviders.SUMMONABLE_ENTITIES)', '.suggests((com.mojang.brigadier.suggestion.SuggestionProvider<net.minecraft.commands.CommandSourceStack>)(Object)SuggestionProviders.SUMMONABLE_ENTITIES)')
    # --- погода ---
    w2 = 'debug/WeatherPanel.java'
    gsub(w2, r'верхний\.setWeatherParameters\(', 'net.donila.friend.compat.Sky.weather(верхний, ', must=False)
    edit(w2, 'import net.minecraft.world.level.storage.ServerLevelData;', 'import net.minecraft.world.level.saveddata.WeatherData;')
    edit(w2, '(ServerLevelData)верхний.getLevelData()', 'верхний.getWeatherData()')
    edit(w2, 'ServerLevel верхний, ServerLevelData данные', 'ServerLevel верхний, WeatherData данные')
    # --- окно Бори ---
    ok = 'okno/ОкноБори.java'
    edit(ok, 'import net.minecraft.world.inventory.ClickType;', 'import net.minecraft.world.inventory.ContainerInput;')
    edit(ok, 'import net.minecraft.world.item.Equipable;', '')
    edit(ok, 'ClickType type, Player player', 'ContainerInput type, Player player')
    gsub(ok, r'Equipable в = Equipable\.get\(s\);\s*return в != null && в\.getEquipmentSlot\(\) == ОкноБори\.БРОНЯ\[i\];',
         'var в = s.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);\n         return в != null && в.slot() == ОкноБори.БРОНЯ[i];')
    edit('okno/МирВокругБори.java', 'что.isSolidRender(мир, где)', 'что.isSolidRender()')
    gsub('okno/КуклаБори.java', r'this\.oAttackAnim = this\.приняла.*?\n.*?this\.attackAnim = ф\.замах\(\);\n.*?this\.swingingArm = [^;]+;\n', '')
    edit('okno/ОкноБориФигура.java', 'б.attackAnim,', 'б.getSwingAnimation(0.0F),')
    edit('okno/ОкноБориФигура.java', 'б.swingingArm != InteractionHand.OFF_HAND,', 'true,')
    edit('okno/ОкноБориСущества.java', 'e.attackAnim,', 'e.getSwingAnimation(0.0F),')
    edit('okno/ОкноБориСущества.java', 'e.swingingArm != InteractionHand.OFF_HAND,', 'true,')
    edit('okno/ОкноБориСостояние.java', 'б.level().dimensionType().timeOfDay(б.level().getOverworldClockTime())', '(float)(б.level().getOverworldClockTime() % 24000L) / 24000.0F')
    edit('okno/ЧастицыОкну.java', '(что, true, x, y, z,', '(что, true, false, x, y, z,')
    # --- круг 10: ядро ---
    edit('task/Роща.java', 'Boolean.getBooleanOr("mcfriend.grove.stand", false)', 'Boolean.getBoolean("mcfriend.grove.stand")')
    edit('entity/FriendEntity.java', 'this.pickUpItem(item);', 'this.pickUpItem((ServerLevel)this.level(), item);')
    edit('entity/PickUpGoal.java', 'this.friend.wantsToPickUp(itemx.getItem())', 'this.friend.wantsToPickUp((net.minecraft.server.level.ServerLevel)this.friend.level(), itemx.getItem())')
    edit('entity/ЗлыеВокругБори.java', ' && мир.getServer().isSpawningMonsters()', '')
    edit('wheel/Wheel.java', 'где.getCenter()', 'net.minecraft.world.phys.Vec3.atCenterOf(где)')
    # --- клиент (этап А) ---
    edit('client/Bubbles.java', 'import net.minecraft.client.renderer.MultiBufferSource;', '')
    remove_method('client/Bubbles.java', r'public static void draw\(Entity who')
    edit('client/BubbleHud.java', ' && !игра.options.hideGui', '')
    edit('client/BubbleHud.java', 'холст.drawString(шрифт, строка, x, y, -1, true);', 'холст.text(шрифт, строка, x, y, -1, true);')
    edit('client/BubbleHud.java', '      double нужно = 0.0;\n      int верх', '      if (true) {\n         return 0.0;\n      }\n\n      double нужно = 0.0;\n      int верх')
    edit('client/МирЗагруженКлиент.java', 'игра.screen == null', 'игра.gui.screen() == null')
    edit('task/NothingToDo.java', 'видно = клетка -> Shelter.сухо(мир, клетка) && видно.test(клетка);', 'Predicate<BlockPos> видноДо = видно;\n         видно = клетка -> Shelter.сухо(мир, клетка) && видноДо.test(клетка);')
    # --- круг 12: миксины ---
    edit('mixin/ServerLevelToWindow.java', 'private void mcfriend$событиеОкну(@Nullable Player кто,', 'private void mcfriend$событиеОкну(@Nullable net.minecraft.world.entity.Entity кто,')
    edit('mixin/BiomeForced.java', 'private void mcfriend$какиеОсадки(BlockPos pos, CallbackInfoReturnable<Precipitation> cir)', 'private void mcfriend$какиеОсадки(BlockPos pos, int y, CallbackInfoReturnable<Precipitation> cir)')
    edit('mixin/ChunkBlockChange.java', 'BlockState state, boolean moved, CallbackInfoReturnable<BlockState> cir', 'BlockState state, int flags, CallbackInfoReturnable<BlockState> cir')
    for rf in ('src/main/resources/mcfriend.mixins.json', 'src/main/resources/mcfriend.client.mixins.json'):
        if os.path.exists(rf):
            t = rd(rf)
            t = t.replace('"required": true', '"required": false').replace('"defaultRequire": 1', '"defaultRequire": 0')
            wr(rf, t)
    # --- круг 12: id предметов ---
    for f in ('face/Peepers.java', 'item/ModItems.java'):
        gsub(f, r'McFriend\.id\("(\w+)"\), new ([\w.]+)\(new Properties\(\)',
             r'McFriend.id("\1"), new \2(new Properties().setId(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.ITEM, McFriend.id("\1")))')
    # --- убранные отладочные инструменты ---
    for l in ('import net.donila.friend.debug.HomePlots;', 'import net.donila.friend.debug.Replay;', '      Replay.register();', '      HomePlots.register();'):
        edit('McFriend.java', l, '')

def gui_fix(rel):
    """Общие правки экранов под GUI 26.x (GuiGraphicsExtractor, события ввода, 2D-матрицы)."""
    from fixes import find_close, split_args, rewrite_calls
    p = JV + rel
    if not os.path.exists(p):
        WARN.append('нет файла ' + rel); return
    s = rd(p)
    # убрать вызовы старого GL-состояния
    s = re.sub(r'^[ \t]*RenderSystem\.\w+\([^;\n]*\);[ \t]*\n', '', s, flags=re.M)
    s = re.sub(r'^[ \t]*\w+\.(?:flush|setColor)\([^;\n]*\);[ \t]*\n', '', s, flags=re.M)
    s = s.replace('PoseStack pose = ', 'org.joml.Matrix3x2fStack pose = ')
    s = re.sub(r'\bpushPose\(\)', 'pushMatrix()', s)
    s = re.sub(r'\bpopPose\(\)', 'popMatrix()', s)
    # translate/scale с тремя аргументами -> с двумя (только для pose)
    def cut3(m_name):
        nonlocal s
        pat = re.compile(r'((?:\bpose|\.pose\(\)))\.' + m_name + r'\(')
        pos, res = 0, ''
        while True:
            m = pat.search(s, pos)
            if not m:
                s = res + s[pos:]; return
            op = m.end() - 1
            cl = find_close(s, op)
            args = split_args(s[op + 1:cl])
            if len(args) in (2, 3):
                res += s[pos:op + 1] + '(float)(' + args[0].strip() + '), (float)(' + args[1].strip() + '))'
            else:
                res += s[pos:cl + 1]
            pos = cl + 1
    cut3('translate'); cut3('scale')
    s = re.sub(r'\.drawString\(', '.text(', s)
    s = re.sub(r'\.renderItem\(', '.item(', s)
    s = re.sub(r'\.renderTooltip\(this\.font,\s*', '.setTooltipForNextFrame(', s)
    s = s.replace('this.minecraft.setScreen(', 'this.minecraft.setScreenAndShow(')
    s = s.replace('Type.KEYSYM', 'Type.KEYBOARD')
    s = re.sub(r'InputConstants\.isKeyDown\([^,()]+\.getWindow\(\)\.getWindow\(\),\s*', 'InputConstants.isKeyDown(', s)
    def pipe(name):
        def fn(args):
            if args and args[0].strip().startswith('RenderPipelines'):
                return None
            return '.' + name + '(RenderPipelines.GUI_TEXTURED, ' + ', '.join(a.strip() for a in args) + ')'
        return fn
    s = rewrite_calls(s, 'blitSprite', pipe('blitSprite'))
    # события ввода
    s = re.sub(r'public void render\(GuiGraphicsExtractor (\w+), int (\w+), int (\w+), float (\w+)\)', r'public void extractRenderState(GuiGraphicsExtractor \1, int \2, int \3, float \4)', s)
    s = re.sub(r'public void renderBackground\(GuiGraphicsExtractor (\w+), int (\w+), int (\w+), float (\w+)\)', r'public void extractBackground(GuiGraphicsExtractor \1, int \2, int \3, float \4)', s)
    s = re.sub(r'public boolean mouseClicked\(double (\w+), double (\w+), int (\w+)\) \{',
               r'public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {\n      double \1 = event.x();\n      double \2 = event.y();\n      int \3 = event.button();', s)
    s = re.sub(r'public boolean mouseReleased\(double (\w+), double (\w+), int (\w+)\) \{',
               r'public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {\n      double \1 = event.x();\n      double \2 = event.y();\n      int \3 = event.button();', s)
    s = re.sub(r'public boolean mouseDragged\(double (\w+), double (\w+), int (\w+), double (\w+), double (\w+)\) \{',
               r'public boolean mouseDragged(net.minecraft.client.input.MouseButtonEvent event, double \4, double \5) {\n      double \1 = event.x();\n      double \2 = event.y();\n      int \3 = event.button();', s)
    s = re.sub(r'public boolean keyPressed\(int (\w+), int (\w+), int (\w+)\) \{',
               r'public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {\n      int \1 = event.key();\n      int \2 = event.keycode();\n      int \3 = event.modifiers();', s)
    s = re.sub(r'public boolean keyReleased\(int (\w+), int (\w+), int (\w+)\) \{',
               r'public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {\n      int \1 = event.key();\n      int \2 = event.keycode();\n      int \3 = event.modifiers();', s)
    s = re.sub(r'public boolean charTyped\(char (\w+), int (\w+)\) \{',
               r'public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {\n      char \1 = (char)event.codepoint();\n      int \2 = 0;', s)
    s = re.sub(r'\b(this|super)\.renderBackground\(', r'\1.extractBackground(', s)
    s = re.sub(r'super\.keyPressed\([^;]*\);', 'super.keyPressed(event);', s)
    s = re.sub(r'super\.keyReleased\([^;]*\);', 'super.keyReleased(event);', s)
    s = re.sub(r'super\.mouseClicked\([^;]*\);', 'super.mouseClicked(event, doubleClick);', s)
    s = re.sub(r'super\.mouseReleased\([^;]*\);', 'super.mouseReleased(event);', s)
    s = re.sub(r'super\.charTyped\([^;]*\);', 'super.charTyped(event);', s)
    s = re.sub(r'(\w+)\.matches\(\s*keyCode\s*,\s*scanCode\s*\)', r'\1.matches(event)', s)
    # звуки: SoundEvents.X -> .value()
    s = s.replace('SoundEvents.CAT_PURREOW', 'SoundEvents.CAT_PURREOW_BABY').replace('SoundEvents.CHICKEN_AMBIENT', 'SoundEvents.CHICKEN_AMBIENT_BABY')
    from soundholders import HOLDERS
    s = re.sub(r'\bSoundEvents\.([A-Z_0-9]+)\.value\(\)', r'SoundEvents.\1', s)
    s = re.sub(r'\bSoundEvents\.([A-Z_0-9]+)\b(?!\.)', lambda m: 'SoundEvents.%s.value()' % m.group(1) if m.group(1) in HOLDERS else m.group(0), s)
    for imp in ('net.minecraft.client.renderer.RenderPipelines',):
        if 'import ' + imp + ';' not in s:
            s = re.sub(r'(package [\w.]+;\n)', r'\1\nimport ' + imp + ';', s, count=1)
    wr(p, s)

def run4():
    """Экран навыков (K): общие правки + кисть для четырёхугольников."""
    import glob
    base = JV + 'client/skills/'
    for f in sorted(glob.glob(base + '*.java')):
        rel = 'client/skills/' + os.path.basename(f)
        if rel.endswith('/SkillArt.java'):
            continue
        s = rd(f)
        # матрицы 4x4 из позиции GUI -> кисть
        s = re.sub(r'(?:Matrix4f|var) (\w+) = (?:g\.)?pose(?:\(\))?\.last\(\)\.pose\(\);', r'Matrix4f \1 = Brush.база();', s)
        # квады из SkillArt теперь принимают g первым аргументом
        wr(f, s)
        gui_fix(rel)
        s = rd(f)
        if 'Matrix4f' in s and 'import org.joml.Matrix4f;' not in s:
            s = re.sub(r'^(import [^\n]*;)', r'\1 import org.joml.Matrix4f;', s, count=1, flags=re.M)
            wr(f, s)
    import patches_k
    patches_k.run(JV, WARN)

def run5():
    """Окно Бори (H), этап A."""
    gui_fix('client/okno/ОкноБориScreen.java')
    import patches_o
    patches_o.run(JV, WARN)
    patches_o.final(WARN)
    patches_o.bed(WARN)
    patches_o.mine(WARN)
    patches_o.surface(WARN)
    patches_o.long_mine(WARN)
    patches_o.gifts(WARN)
    patches_o.grass(WARN)
    patches_o.scout(WARN)

def run3():
    gui_fix('client/wheel/WheelScreen.java')
    w = 'client/wheel/WheelScreen.java'
    # кнопка: прозрачность через цвет вместо setColor (setColor удалён общей правкой)
    redit(w, r'(g\.blitSprite\(RenderPipelines\.GUI_TEXTURED, !можно \? КНОПКА_НЕЛЬЗЯ : \(наведена \? КНОПКА_НАД : КНОПКА\), -w / 2, -h / 2, w, h)\)', r'\1, argb(o, 1.0F, 1.0F, 1.0F))')
    # линии кольца: вместо VertexConsumer рисуем повёрнутыми прямоугольниками
    redit(w, r'      Matrix4f м = g\.pose\(\)\.last\(\)\.pose\(\);\n      VertexConsumer кисть = g\.bufferSource\(\)\.getBuffer\(RenderType\.gui\(\)\);\n', '')
    redit(w, r'кисть,\s*м,\s*', 'g, ')
    redit(w, r'\bпятно\(g, this\.cx, this\.cy, r0, 0\.34F \* qo\);', '// пятно: мягкое затемнение под кольцом не рисуем')
    remove_method(w, r'private static void линия\(VertexConsumer')
    remove_method(w, r'private static void дуга\(VertexConsumer')
    remove_method(w, r'private static void пятно\(VertexConsumer')
    redit(w, r'(   private static int argb\(float a, float r, float g, float b\) \{)', r"""   private static void линия(GuiGraphicsExtractor g, float x0, float y0, float x1, float y1, float толщина, int цвет) {
      float dx = x1 - x0;
      float dy = y1 - y0;
      float d = (float)Math.hypot(dx, dy);
      if (!(d < 0.01F)) {
         g.pose().pushMatrix();
         g.pose().translate(x0, y0);
         g.pose().rotate((float)Math.atan2(dy, dx));
         g.pose().scale(1.0F, толщина);
         g.pose().translate(0.0F, -0.5F);
         g.fill(0, 0, (int)Math.ceil(d), 1, цвет);
         g.pose().popMatrix();
      }
   }

   private static void дуга(GuiGraphicsExtractor g, float cx, float cy, float R, float от, float до, float толщина, int цвет) {
      int кусков = Math.max(1, (int)Math.ceil((до - от) / Math.toRadians(4.0)));
      float шаг = (до - от) / кусков;

      for (int i = 0; i < кусков; i++) {
         float а = от + i * шаг;
         float б = а + шаг;
         линия(g, cx + R * (float)Math.cos(а - 0.002F), cy + R * (float)Math.sin(а - 0.002F), cx + R * (float)Math.cos(б + 0.002F), cy + R * (float)Math.sin(б + 0.002F), толщина, цвет);
      }
   }

\1""")
    # номера кнопок мыши в 26.x другие: берём константы игры
    edit(w, 'if (кнопкаМыши == 1) {', 'if (кнопкаМыши == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) {')
    edit(w, '} else if (кнопкаМыши != 0) {', '} else if (кнопкаМыши != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {')
    # подписи
    redit(w, r'private void рисоватьЛинии\(GuiGraphicsExtractor g\)', 'private void рисоватьЛинии(GuiGraphicsExtractor g)', must=False)
    # клавиша
    # ключи SkillSounds не трогаем (экран скиллов пока выключен)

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
    remove_method(w, r'public boolean updateFluidHeightAndDoFluidPushing\(TagKey<Fluid> \w+, double \w+\) \{')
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
    edit(b, 'кому.hurtMarked = true;', ';')
    edit(b, 'this.dropLeash(true, true);', 'this.dropLeash();')
    edit(b, 'SoundEvents.CAT_HURT;', 'SoundEvents.CAT_HURT_BABY.value();')
    redit(b, r'SoundEvents\.(SHIELD_BREAK|SHIELD_BLOCK),', r'SoundEvents.\1.value(),', must=False)
    edit(b, '.getHolder(СДАЧИ_ВИД)', '.get(СДАЧИ_ВИД)')
    edit(b, '.isInstantenous()', '.isInstantaneous()')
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

    run2()
    run3()
    run4()
    run5()
    for w_ in WARN:
        print('ПАТЧ:', w_)
    print('патчей с предупреждениями:', len(WARN))
