"""Build the TV app with the Android SDK, JDK and Python standard library."""
import argparse
import concurrent.futures
import hashlib
import os
from pathlib import Path
import secrets
import shutil
import subprocess
import tempfile
from urllib.parse import unquote, urlsplit
from urllib.request import urlopen
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parent
BUILD = ROOT / 'build'
CACHE = BUILD / 'deps'
OUT = BUILD / 'v11'
EXE = '.exe' if os.name == 'nt' else ''
NS = '{http://schemas.android.com/apk/res/android}'
ABIS = ('arm64-v8a', 'armeabi-v7a')


def run(*args, capture=False, env=None):
    result = subprocess.run([str(x) for x in args], cwd=ROOT, check=True, env=env,
                            stdout=subprocess.PIPE if capture else None)
    if capture:
        return result.stdout.decode('utf-8', 'replace')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def fetch(line, offline):
    digest, url = line.split()
    name = unquote(urlsplit(url).path.rsplit('/', 1)[-1])
    if not url.startswith('https://') or Path(name).name != name or not name.endswith(('.aar', '.jar')):
        raise SystemExit('Bad entry in dependencies.lock: ' + name)
    path = CACHE / name
    if path.is_file() and sha(path) == digest:
        return path
    if offline:
        raise SystemExit('Missing or corrupt cached dependency: ' + name)
    print('Fetching', name, flush=True)
    with urlopen(url, timeout=60) as r:
        data = r.read(32 * 1024 * 1024 + 1)
    if hashlib.sha256(data).hexdigest() != digest:
        raise SystemExit('Checksum mismatch: ' + name)
    path.write_bytes(data)
    return path


def payload(path):
    with zipfile.ZipFile(path) as z:
        if len(z.namelist()) != len(set(z.namelist())):
            raise SystemExit('Duplicate entries in ' + str(path))
        return {n: hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist()
                if n not in ('META-INF/MANIFEST.MF',) and not (
                    n.startswith('META-INF/') and n.endswith(('.SF', '.RSA', '.DSA', '.EC')))}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--offline', action='store_true', help='Use verified cached files only')
    parser.add_argument('--compare', type=Path, help='Compare every non-signature entry to a reference APK')
    signing = parser.add_mutually_exclusive_group()
    signing.add_argument('--debug', action='store_true', help='Sign with a new one-time test key')
    signing.add_argument('--sign', type=Path, help='Sign using an external keystore (interactive)')
    args = parser.parse_args()
    if args.compare:
        args.compare = args.compare.resolve(strict=True)
        if OUT in args.compare.parents:
            raise SystemExit('Keep the reference APK outside the build output directory')
    if args.sign:
        args.sign = args.sign.resolve(strict=True)
        if OUT in args.sign.parents:
            raise SystemExit('Keep the keystore outside the build output directory')
    sdk_home = os.getenv('ANDROID_HOME') or os.getenv('ANDROID_SDK_ROOT')
    if not sdk_home or not os.getenv('JAVA_HOME'):
        raise SystemExit('Set ANDROID_HOME to the Android SDK and JAVA_HOME to JDK 17')
    sdk = Path(sdk_home).resolve()
    bt = sdk / 'build-tools' / '35.0.0'
    api = sdk / 'platforms' / 'android-35' / 'android.jar'
    jdk = Path(os.environ['JAVA_HOME']).resolve() / 'bin'
    java, javac, keytool = [jdk / (name + EXE) for name in ('java', 'javac', 'keytool')]
    aapt, align = bt / ('aapt2' + EXE), bt / ('zipalign' + EXE)
    signer, d8 = bt / 'lib/apksigner.jar', bt / 'lib/d8.jar'
    for tool in (java, javac, keytool, aapt, align, signer, d8, api):
        if not tool.is_file():
            raise SystemExit('Missing tool: ' + str(tool))
    manifest = ET.parse(ROOT / 'AndroidManifest.xml').getroot()
    min_sdk = manifest.find('uses-sdk').get(NS + 'minSdkVersion')
    package = manifest.get('package')
    CACHE.mkdir(parents=True, exist_ok=True)
    entries = (ROOT / 'dependencies.lock').read_text(encoding='utf-8').splitlines()
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        deps = list(pool.map(lambda line: fetch(line, args.offline), filter(str.strip, entries)))
    print('Verified dependencies:', len(deps), flush=True)
    if OUT.exists():
        shutil.rmtree(OUT)
    for name in ('classes', 'gen', 'dex', 'tests'):
        (OUT / name).mkdir(parents=True, exist_ok=True)
    jars, aars, resources, extras = [], [], [], []
    for dep in deps:
        if dep.suffix == '.jar':
            jars.append(dep)
            continue
        directory = OUT / dep.stem
        with zipfile.ZipFile(dep) as z:
            z.extractall(directory)
        jars.append(directory / 'classes.jar')
        aars.append(directory)
    for a in aars + [ROOT]:
        if not (a / 'res').is_dir():
            continue
        reszip = OUT / (('app' if a == ROOT else a.name) + '.zip')
        run(aapt, 'compile', '--dir', a / 'res', '-o', reszip)
        resources.extend(['-R', reszip])
        if a != ROOT:
            extras.append(ET.parse(a / 'AndroidManifest.xml').getroot().get('package'))
    base = OUT / 'base.apk'
    run(aapt, 'link', '-o', base, '-I', api, '--manifest', 'AndroidManifest.xml',
        '--custom-package', package, '--extra-packages', ':'.join(extras), '-A', 'assets',
        '--auto-add-overlay', *resources, '--java', OUT / 'gen')
    classes = OUT / 'classes'
    sources = list((ROOT / 'src').rglob('*.java')) + list((OUT / 'gen').rglob('*.java'))
    compile_args = (javac, '--release', '8', '-encoding', 'UTF-8')
    run(*compile_args, '-classpath', os.pathsep.join(map(str, [api] + jars)), '-d', classes, *sources)
    run(*compile_args, '-cp', classes, '-d', OUT / 'tests', 'tests/Check.java')
    run(java, '-Dfile.encoding=UTF-8', '-cp', os.pathsep.join(map(str, [OUT / 'tests', classes])),
        'ru.simpletv.Check')
    run(java, '-cp', d8, 'com.android.tools.r8.D8', '--min-api', min_sdk, '--release',
        '--lib', api, '--output', OUT / 'dex', *classes.rglob('*.class'), *jars)
    with zipfile.ZipFile(base, 'a', compression=zipfile.ZIP_DEFLATED) as z:
        for f in sorted((OUT / 'dex').glob('classes*.dex')):
            z.write(f, f.name)
        for abi in ABIS:
            native, = [a / 'jni' / abi / 'libffmpegJNI.so' for a in aars
                       if (a / 'jni' / abi / 'libffmpegJNI.so').is_file()]
            z.write(native, 'lib/' + abi + '/' + native.name)
    aligned = OUT / 'ProstoeTV-unsigned.apk'
    run(align, '-f', '4', base, aligned)
    apk = aligned
    if args.debug or args.sign:
        apk = OUT / ('ProstoeTV-test.apk' if args.debug else 'ProstoeTV.apk')
        if args.debug:
            with tempfile.TemporaryDirectory(dir=BUILD) as d:
                key = Path(d) / 'one-time.p12'
                env = dict(os.environ, SIMPLETV_ONETIME=secrets.token_hex(18))
                run(keytool, '-genkeypair', '-keystore', key, '-storepass:env', 'SIMPLETV_ONETIME',
                    '-alias', 'test', '-keyalg', 'RSA', '-keysize', '2048', '-validity', '365',
                    '-dname', 'CN=Local test', '-storetype', 'PKCS12', env=env)
                run(java, '-jar', signer, 'sign', '--ks', key, '--ks-pass', 'env:SIMPLETV_ONETIME',
                    '--out', apk, aligned, env=env)
        else:
            run(java, '-jar', signer, 'sign', '--ks', args.sign, '--out', apk, aligned)
        run(java, '-jar', signer, 'verify', '--print-certs', apk)
    run(align, '-c', '4', apk)
    badging = run(aapt, 'dump', 'badging', apk, capture=True)
    for attr, expected in [('name', package), ('versionCode', manifest.get(NS + 'versionCode')),
                           ('versionName', manifest.get(NS + 'versionName'))]:
        if f"{attr}='{expected}'" not in badging.splitlines()[0]:
            raise SystemExit('Unexpected APK ' + attr)
    print(badging.splitlines()[0])
    current = payload(apk)
    if 'classes.dex' not in current or 'assets/webtv.m3u' not in current:
        raise SystemExit('Missing app content')
    if args.compare:
        reference = payload(args.compare)
        differences = sorted(k for k in current.keys() | reference.keys() if current.get(k) != reference.get(k))
        if differences:
            raise SystemExit('APK payload mismatch: ' + ', '.join(differences))
        print('Identical uncompressed APK payload:', len(current), 'entries (signatures excluded)')
    print(sha(apk), apk)


if __name__ == '__main__':
    main()
