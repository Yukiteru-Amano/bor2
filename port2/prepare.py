# Раскладывает скачанные исходники по проекту, применяет renames.txt и overlay/.
import json, os, re, shutil, sys

src_in = 'in/src'
jv = 'src/main/java'
rs = 'src/main/resources'
shutil.rmtree('src', ignore_errors=True)
os.makedirs(jv); os.makedirs(rs)

n = 0
for root, _, files in os.walk(src_in):
    for f in files:
        if f.endswith('.java'):
            rel = os.path.relpath(os.path.join(root, f), src_in)
            dst = os.path.join(jv, rel)
            os.makedirs(os.path.dirname(dst), exist_ok=True)
            shutil.copy2(os.path.join(root, f), dst)
            n += 1
print('java files:', n)

for root, dirs, files in os.walk('in/resources'):
    if 'META-INF' in root.split(os.sep):
        continue
    for f in files:
        full = os.path.join(root, f)
        rel = os.path.relpath(full, 'in/resources')
        dst = os.path.join(rs, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy2(full, dst)

# fabric.mod.json под новую версию
mc = open('gradle.properties').read()
mcv = re.search(r'minecraft_version=(.*)', mc).group(1).strip()
p = os.path.join(rs, 'fabric.mod.json')
j = json.load(open(p, encoding='utf-8'))
j['depends']['minecraft'] = '>=' + mcv
j['depends']['java'] = '>=25'
j['depends']['fabricloader'] = '>=0.16.0'
json.dump(j, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)

# замены по шаблонам: renames.txt, строки вида  регулярка ==> замена
rules = []
if os.path.exists('renames.txt'):
    for line in open('renames.txt', encoding='utf-8'):
        line = line.rstrip('\n')
        if not line.strip() or line.lstrip().startswith('#') or '==>' not in line:
            continue
        a, b = line.split('==>', 1)
        rules.append((re.compile(a.strip()), b.strip()))
changed = 0
for root, _, files in os.walk(jv):
    for f in files:
        if not f.endswith('.java'):
            continue
        fp = os.path.join(root, f)
        s = open(fp, encoding='utf-8').read()
        t = s
        for r, b in rules:
            t = r.sub(b, t)
        if t != s:
            open(fp, 'w', encoding='utf-8').write(t)
            changed += 1
print('rules:', len(rules), 'files changed:', changed)

# этап A: временно убираем тяжёлый клиентский интерфейс (вернём на этапе B)
base = os.path.join(jv, 'net/donila/friend')
if os.path.exists('drop.txt'):
    for line in open('drop.txt', encoding='utf-8'):
        line = line.strip()
        if not line:
            continue
        target = os.path.join(base, line)
        if os.path.isdir(target):
            shutil.rmtree(target)
        elif os.path.exists(target):
            os.remove(target)
        else:
            print('drop: нет', line)
# из mixin-конфигов убираем классы, которых больше нет
for cfg in ('mcfriend.mixins.json', 'mcfriend.client.mixins.json'):
    cp = os.path.join(rs, cfg)
    if os.path.exists(cp):
        cj = json.load(open(cp, encoding='utf-8'))
        pkg = cj['package'].replace('.', '/')
        for key in ('mixins', 'client', 'server'):
            if key in cj:
                cj[key] = [m for m in cj[key] if os.path.exists(os.path.join(jv, pkg, m.replace('.', '/') + '.java'))]
        json.dump(cj, open(cp, 'w', encoding='utf-8'), ensure_ascii=False, indent=2)

# точечные правки (fixes.py)
import subprocess
subprocess.check_call([sys.executable, 'fixes.py'])

# ручные правки текстом (patches.py)
import patches
patches.run()

# ручные правки: overlay/<путь относительно src/main/java или resources>
ov = 'overlay'
for root, _, files in os.walk(ov):
    for f in files:
        full = os.path.join(root, f)
        if '╨' in f or '╤' in f:
            print('overlay: пропущен файл с испорченным именем:', f)  # остаток старой загрузки
            continue
        rel = os.path.relpath(full, ov)
        base = rs if rel.startswith('resources' + os.sep) else jv
        if rel.startswith('resources' + os.sep):
            rel = rel[len('resources' + os.sep):]
        dst = os.path.join(base, rel)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copy2(full, dst)
        print('overlay:', rel)
