# Узнаёт актуальные версии для новейшего Minecraft и пишет gradle.properties.
import json, os, re, sys, urllib.request

def get(u):
    return urllib.request.urlopen(u, timeout=40).read().decode('utf-8')

want = os.environ.get('MC', '').strip() or '26.3'  # версия, на которой играем; новейшая (26.4) ломает Loom
games = json.loads(get('https://meta.fabricmc.net/v2/versions/game'))
mc = want or next(g['version'] for g in games if g['stable'])
loader = next(l['version'] for l in json.loads(get('https://meta.fabricmc.net/v2/versions/loader')) if l['stable'])

api = None
try:
    xml = get('https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml')
    vs = [v for v in re.findall(r'<version>([^<]+)</version>', xml) if v.endswith('+' + mc)]
    api = vs[-1] if vs else None
except Exception as e:
    print('api meta fail', e)

loom, gradle = os.environ.get('LOOM', '').strip() or None, None
branches = [mc, '.'.join(mc.split('.')[:2]), 'main']
for b in branches:
    try:
        p = get('https://raw.githubusercontent.com/FabricMC/fabric-example-mod/%s/gradle.properties' % b)
        w = get('https://raw.githubusercontent.com/FabricMC/fabric-example-mod/%s/gradle/wrapper/gradle-wrapper.properties' % b)
    except Exception:
        continue
    d = dict(re.findall(r'^([a-z_]+)=(.*)$', p, re.M))
    loom = loom or d.get('loom_version')
    api = api or d.get('fabric_api_version') or d.get('fabric_version')
    m = re.search(r'gradle-([0-9.]+)-', w)
    gradle = m.group(1) if m else None
    print('example branch', b, d)
    break

loom = loom or '1.18-SNAPSHOT'
gradle = os.environ.get('GRADLE', '').strip() or gradle or '9.7.1'
props = f"""org.gradle.jvmargs=-Xmx3G
org.gradle.parallel=true
minecraft_version={mc}
loader_version={loader}
loom_version={loom}
fabric_api_version={api}
mod_version=1.0.0
"""
open('gradle.properties', 'w').write(props)
print(props)
with open(os.environ.get('GITHUB_OUTPUT', '/dev/null'), 'a') as f:
    f.write(f'gradle={gradle}\nmc={mc}\n')
