"""Check the release against an original Vault JAR. Requires Python 3.8+ and javap."""
import argparse
from pathlib import Path
from zipfile import ZipFile
from io import BytesIO
import re
import subprocess

root = Path(__file__).resolve().parents[1]
args = argparse.ArgumentParser()
args.add_argument('original', type=Path)
args.add_argument('candidate', type=Path)
args.add_argument('--plugins', type=Path)
opts = args.parse_args()

def signatures(path, names):
    result = {}
    text = subprocess.check_output(['javap','-classpath',str(path),'-protected','-s']+
        [n[:-6].replace('/','.') for n in sorted(names)], text=True)
    key = None
    for line in text.splitlines():
        if line.endswith(' {'):
            key = line if line.startswith('public ') else None
            if key is not None:
                result[key] = set()
        elif line.startswith(('  public ', '  protected ')) and key:
            declaration = line
        elif line.strip().startswith('descriptor:') and key:
            result[key].add((declaration,line.strip()))
    return result

def verify(value, message):
    if not value:
        raise SystemExit(message)
    print('PASS', message)

prefix = 'net/milkbowl/vault/'
with ZipFile(opts.original) as old, ZipFile(opts.candidate) as new:
    orig = {n for n in old.namelist() if n.endswith('.class') and n.startswith(prefix)}
    current = {n for n in new.namelist() if n.endswith('.class')}
    named = {n for n in orig if not re.search(r'\$[0-9]+', n)}
    api = {n for n in orig if re.fullmatch(prefix+r'(chat|permission|economy)/[^/]+\.class',n)}
    verify(len(api)==7 and all(old.read(n)==new.read(n) for n in api), 'All seven API classes byte-identical')
    removed = {prefix + 'VersionCheck.class', prefix + 'Vault$UpdateSession.class'}
    named -= removed
    verify(named <= current, 'Original non-updater classes present, missing '+str(named-current))
    verify(not (removed & current) and 'config.yml' not in new.namelist(), 'No update implementation or bundled config')
    main = new.read(prefix+'Vault.class') + new.read(prefix+'Vault$VaultListener.class')
    verify(not any(t in main for t in (b'getConfig', b'getDataFolder', b'saveConfig', b'loadConfiguration',
        b'config.yml', b'update-check', b'vault.update', b'checkForUpdates', b'api.curseforge.com', b'VersionCheck',
        b'java/net/URL', b'UpdateSession')), 'No Vault config, update permission, updater task or feed')
    verify(all(n.startswith(prefix) and int.from_bytes(new.read(n)[6:8],'big')<=52 for n in current),
           'Java 8 bytecode and Vault namespace only')
    bundle = 'expansions/Vault-Expansion.jar'
    verify([n for n in new.namelist() if n.endswith('.jar')] == [bundle] and not any(
        n.startswith(('lib/','build-support/','test/')) for n in new.namelist()),
        'Only the PlaceholderAPI expansion is nested, no test or provider JARs')
    payload = new.read(bundle)
    verify(payload == opts.candidate.with_name('Vault-Expansion.jar').read_bytes(),
           'Embedded expansion is byte-identical to the standalone build')
    with ZipFile(BytesIO(payload)) as expansion:
        main = 'net/milkbowl/vault/expansion/VaultExpansion.class'
        verify(main in expansion.namelist() and 'plugin.yml' not in expansion.namelist()
               and expansion.testzip() is None and all(
               n.startswith('net/milkbowl/vault/expansion/') and int.from_bytes(expansion.read(n)[6:8],'big') <= 52
               for n in expansion.namelist() if n.endswith('.class')),
               'Valid Java 8 expansion, with no embedded API classes')
        verify(b'Implementation-Version: 1.0.0' in expansion.read('META-INF/MANIFEST.MF')
               and b'1.0.0' in expansion.read(main), 'Expansion reports 1.0.0')
    meta=new.read('plugin.yml').decode()
    verify(all(t in meta.splitlines() for t in ['name: Vault','version: 1.7.4','main: net.milkbowl.vault.Vault',
           'authors: [cereal, Sleaker, mung3r, DebuffPvP]', '  vault-info:', '  vault-convert:', '  vault.admin:']),
           'Plugin name, version, authors, commands and permission')
    before, after = (signatures(j,named) for j in (opts.original,opts.candidate))
    for cls, methods in before.items():
        if cls not in after or methods - after[cls]: raise SystemExit('ABI mismatch '+cls+str(methods-after.get(cls,set())))
    verify(len(before)>90, f'{len(before)} public class declarations and {sum(map(len,before.values()))} original public/protected members retained')

classes = set()
for folder in ['lib','build-support']:
    for path in (root/folder).glob('*.jar'):
        with ZipFile(path) as jar: classes.update(jar.namelist())
calls = re.findall(r'^[ \t]*hook(?:Chat|Permission|Economy)\(([^;]+)\);', (root/'src'/prefix/'Vault.java').read_text(), re.M)
markers = [c for line in calls for c in re.findall('"([^"]+)"',line)[1:]]
missing = [c for c in markers if c.replace('.','/')+'.class' not in classes]
verify(len(calls)==49 and not missing, f'{len(calls)} optional adapter declarations, {len(markers)} provider markers, missing {missing}')

if opts.plugins:
    count=0
    referenced=set()
    for path in sorted(opts.plugins.glob('*.jar')):
        if path.resolve() in (opts.original.resolve(),opts.candidate.resolve()): continue
        refs=set()
        with ZipFile(path) as jar:
            for member in jar.namelist():
                if not member.endswith('.class') or member.startswith(prefix): continue
                data = jar.read(member)
                if prefix.encode() not in data: continue
                refs.update(t.decode()+'.class' for t in re.findall(rb'net/milkbowl/vault/[a-zA-Z0-9_/$]+', data))
        refs &= orig
        if refs:
            print(path.name, len(refs), 'Vault class references')
            referenced.update(refs)
            count+=1
    verify(referenced<=current, f'{count} plugin JARs reference {len(referenced)} original Vault class names, all retained')
