#!/usr/bin/env python3
"""Offline Vault build. Pass a 1.8.8 server JAR, use javac from JDK 8."""
from pathlib import Path
from zipfile import ZipFile, ZipInfo, ZIP_DEFLATED
from tempfile import TemporaryDirectory
import argparse, hashlib, os, subprocess, xml.etree.ElementTree as ET
from io import BytesIO

ROOT = Path(__file__).resolve().parent
LIBS = ROOT / 'build-support'
API = LIBS / 'vault-libraries.jar'
CC = LIBS / 'craftconomy3-3.3.1.jar'
def check(path, digest):
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        raise SystemExit('Unexpected dependency: ' + path.name)

EXPANSION = 'Vault-Expansion.jar'

def package(entries):
    out = BytesIO()
    with ZipFile(out, 'w') as jar:
        for name, data in entries.items():
            entry = ZipInfo(name, (2020, 7, 17, 0, 0, 0))
            entry.external_attr = 0o644 << 16
            jar.writestr(entry, data, compress_type=ZIP_DEFLATED)
    return out.getvalue()

def compile_java(sources, deps, dest):
    dest.mkdir()
    cp = os.pathsep.join(str(p) for p in deps)
    subprocess.run(['javac', '-proc:none', '-implicit:none', '-sourcepath', str(dest),
                    '-encoding', 'UTF-8', '-g', '-source', '8', '-target', '8',
                    '-classpath', cp, '-d', str(dest)] + sources, check=True)

def expansion(server, papi, tmp):
    dest = tmp/'expansion'
    sources = sorted(str(f) for f in (ROOT/'expansion/src/main/java').rglob('*.java'))
    compile_java(sources, [server, API, papi], dest)
    manifest = ('Manifest-Version: 1.0\r\nImplementation-Title: Vault-Expansion\r\n'
                'Implementation-Version: 1.0.0\r\nImplementation-Vendor: HelpChat, DebuffPvP\r\n\r\n')
    files = {'META-INF/MANIFEST.MF': manifest.encode('ascii'),
             'META-INF/LICENSE-Vault.txt': (ROOT/'license.txt').read_bytes()}
    for file in sorted(dest.rglob('*.class')):
        name = file.relative_to(dest).as_posix()
        if not name.startswith('net/milkbowl/vault/expansion/'):
            raise SystemExit('Unexpected expansion class ' + name)
        files[name] = file.read_bytes()
    if 'net/milkbowl/vault/expansion/VaultExpansion.class' not in files:
        raise SystemExit('Missing expansion entry point')
    return package(files)

def build(server, output, papi):
    check(CC, '5073ca2ff0f69f6eda7db9201b982a7019e44f042f1050df29bf3764c16eb8cc')
    check(API, 'a2ddc7f27f2a3a30baa952562f91f280f01a9960fa2d300ed7fa12b7db96a2b8')
    if not server.is_file() or server.resolve() == output.resolve():
        raise SystemExit('Pass a server JAR as input and a separate output path.')
    with ZipFile(server) as z:
        if 'org/bukkit/Server.class' not in z.namelist():
            raise SystemExit('The server JAR must include Bukkit.')
    if papi is None:
        options = sorted((server.parent/'plugins').glob('PlaceholderAPI*.jar'))
        if len(options) != 1:
            raise SystemExit('Pass --placeholderapi /path/to/PlaceholderAPI.jar for compilation.')
        papi = options[0]
    sidecar = output.with_name(EXPANSION)
    if output == sidecar or {output, sidecar.resolve()} & {papi.resolve(), server}:
        raise SystemExit('Choose separate input and output paths.')
    with ZipFile(papi) as jar:
        if 'me/clip/placeholderapi/expansion/PlaceholderExpansion.class' not in jar.namelist():
            raise SystemExit('Expected a PlaceholderAPI JAR.')
    tree = ET.parse(str(ROOT/'pom.xml'))
    def tag(key):
        return tree.findtext('{http://maven.apache.org/POM/4.0.0}'+key)
    desc = (ROOT/'plugin.yml').read_text(encoding='utf-8')
    for key in ['version','url','description','name']:
        desc = desc.replace('${project.'+key+'}',tag(key))
    desc = desc.replace('${mainClass}',tag('groupId')+'.'+tag('artifactId'))
    if '${' in desc:
        raise SystemExit('Unresolved plugin.yml property')
    output.parent.mkdir(exist_ok=True, parents=True)
    with TemporaryDirectory(dir=str(output.parent)) as temp:
        tmp = Path(temp)
        dest = tmp/'classes'
        bundled = expansion(server, papi, tmp)
        sources = []
        for src in sorted((ROOT/'src').rglob('*.java')):
            if src.name == 'Vault.java':
                # Reuse the same relocated bStats 1.5 classes as the supplied build.
                text = src.read_text(encoding='utf-8').replace('import org.bstats.bukkit.Metrics;', 'import net.milkbowl.vault.metrics.bukkit.Metrics;')
                src = tmp/'Vault.java'
                src.write_text(text,encoding='utf-8')
            sources.append(str(src))
        deps = [server,API,CC]+sorted((ROOT/'lib').glob('*.jar'))
        compile_java(sources, deps, dest)
        entries = {'META-INF/MANIFEST.MF':b'Manifest-Version: 1.0\r\n\r\n',
                   'plugin.yml':desc.encode('utf-8'),'META-INF/LICENSE-Vault.txt':(ROOT/'license.txt').read_bytes()}
        base='META-INF/maven/net.milkbowl.vault/Vault/'
        entries[base+'pom.xml']=(ROOT/'pom.xml').read_bytes()
        entries[base+'pom.properties']=('version='+tag('version')+'\ngroupId='+tag('groupId')+'\nartifactId=Vault\n').encode('utf-8')
        with ZipFile(API) as z:
            for n in z.namelist(): entries[n]=z.read(n)
        for file in sorted(dest.rglob('*.class')):
            name=file.relative_to(dest).as_posix()
            if name in entries or not name.startswith('net/milkbowl/vault/'):
                raise SystemExit('Unexpected class: '+name)
            entries[name]=file.read_bytes()
        entries['expansions/' + EXPANSION] = bundled
        (tmp/'Vault.jar').write_bytes(package(entries))
        (tmp/EXPANSION).write_bytes(bundled)
        os.replace(str(tmp/EXPANSION), str(sidecar))
        os.replace(str(tmp/'Vault.jar'), str(output))
    print(sidecar, hashlib.sha256(bundled).hexdigest())
    print(output, hashlib.sha256(output.read_bytes()).hexdigest())

if __name__=='__main__':
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('server',type=Path)
    args.add_argument('--output',type=Path,default=ROOT/'target'/'Vault.jar')
    args.add_argument('--placeholderapi', type=Path, help='Compile the embedded expansion against this API')
    options=args.parse_args()
    build(options.server.resolve(),options.output.resolve(),options.placeholderapi)
