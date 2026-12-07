# Выгружает публичный API новой версии Minecraft и Fabric API (javap) в out/api.txt.gz
import gzip, os, subprocess, sys, zipfile

jars = [l.strip() for l in open('build/api/classpath.txt') if l.strip().endswith('.jar')]
keep = ('net/minecraft/', 'com/mojang/blaze3d/', 'com/mojang/math/', 'com/mojang/renderpearl/', 'net/fabricmc/fabric/api/')
out = gzip.open('../out/api.txt.gz', 'wt', encoding='utf-8')
total = 0
for jar in jars:
    z = zipfile.ZipFile(jar)
    names = [n[:-6].replace('/', '.') for n in z.namelist()
             if n.endswith('.class') and n.startswith(keep) and not n.rsplit('$', 1)[-1][:-6].isdigit()
             and 'package-info' not in n and 'module-info' not in n]
    if not names:
        continue
    out.write('#### JAR %s (%d classes)\n' % (os.path.basename(jar), len(names)))
    for i in range(0, len(names), 800):
        r = subprocess.run(['javap', '-protected', '-cp', jar] + names[i:i + 800],
                           capture_output=True, text=True, errors='replace')
        out.write(r.stdout)
    total += len(names)
out.close()
print('classes dumped:', total, 'size:', os.path.getsize('../out/api.txt.gz'))

# дизассемблирование выбранных классов (для разбора рендера и миксинов)
want = ['net.minecraft.client.renderer.entity.HumanoidMobRenderer', 'net.minecraft.client.renderer.entity.LivingEntityRenderer',
        'net.minecraft.client.renderer.entity.player.AvatarRenderer', 'net.minecraft.client.renderer.entity.AvatarRenderer',
        'net.minecraft.world.entity.Mob', 'net.minecraft.world.level.NaturalSpawner', 'net.minecraft.client.gui.Gui', 'net.minecraft.client.model.Model', 'net.minecraft.client.model.EntityModel', 'net.minecraft.client.model.HumanoidModel', 'net.minecraft.client.model.player.PlayerModel', 'net.minecraft.client.renderer.entity.state.AvatarRenderState']
with open('../out/disasm.txt', 'w', encoding='utf-8') as d:
    for jar in jars:
        z = zipfile.ZipFile(jar)
        have = set(n[:-6].replace('/', '.') for n in z.namelist() if n.endswith('.class'))
        names = [w for w in want if w in have]
        if names:
            r = subprocess.run(['javap', '-c', '-p', '-cp', jar] + names, capture_output=True, text=True, errors='replace')
            d.write(r.stdout)
print('disasm size:', os.path.getsize('../out/disasm.txt'))
