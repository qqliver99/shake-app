#!/usr/bin/env python3
"""Builds both Mac downloads. Works on Linux, no Mac needed.
  python3 mac/build.py <work folder> <out folder>
The work folder holds what was downloaded and unpacked: v3/ (Electron 3.1.13, darwin-x64), new-arm/ and new-x64/ (Electron 37.10.3, darwin), nm/ (esbuild and postcss), rc/rcodesign.
  SHAKE-mac-new: macOS 11 and newer, Intel and Apple chips, signed without a name (ad hoc).
  SHAKE-mac-old: OS X 10.9 to macOS 10.15, Intel. Starts with launcher/SHAKE, which checks the version."""
import os, plistlib, shutil, subprocess, sys
import seal
from pathlib import Path
from PIL import Image, ImageDraw
HERE = Path(__file__).resolve().parent; WORK, OUT = (Path(a).resolve() for a in sys.argv[1:3]); VERSION = '7.5.1.5'
KEEP = {'en', 'es', 'es_419', 'fr', 'de', 'it', 'pt_BR', 'pt_PT', 'hi', 'ja', 'ko', 'zh_CN'}
MAGIC = {b'\xcf\xfa\xed\xfe', b'\xca\xfe\xba\xbe'}
run = lambda *a, **k: subprocess.run([str(x) for x in a], check=True, **k)
def macho(p): return p.is_file() and not p.is_symlink() and p.open('rb').read(4) in MAGIC

def page():
    at = WORK / 'app'; at.mkdir(exist_ok=True)
    for f in ('main.js', 'lan.js', 'blue.js', 'preload.js', 'package.json'): shutil.copy(HERE / 'app' / f, at / f)
    run('node', HERE / 'build.mjs', WORK / 'nm', at); return at

def icon():
    """The app's picture on a rounded square with a little room around it, like other Mac icons."""
    art = Image.open(HERE / '../public/icon-512.png').convert('RGB').resize((1648, 1648), Image.LANCZOS); mask = Image.new('L', (1648, 1648)); ImageDraw.Draw(mask).rounded_rectangle((0, 0, 1647, 1647), 370, fill=255)
    big = Image.new('RGBA', (2048, 2048)); big.paste(art, (200, 200), mask); big = big.resize((1024, 1024), Image.LANCZOS); big.save(WORK / 'shake.icns', sizes=[(n, n) for n in (16, 32, 64, 128, 256, 512, 1024)]); big.resize((256, 256), Image.LANCZOS).save(WORK / 'icon.png')

def helper(arch, least):
    """fn.c, built against hand-written lists of the two system libraries it uses."""
    d = WORK / 'sdk'; d.mkdir(exist_ok=True)
    for name, path, syms in (('System', '/usr/lib/libSystem.B.dylib', '_getppid, _usleep, _write, dyld_stub_binder'), ('AS', '/System/Library/Frameworks/ApplicationServices.framework/Versions/A/ApplicationServices', '_CGEventSourceKeyState, _CGEventSourceFlagsState')):
        (d / f'{name}.tbd').write_text(f"--- !tapi-tbd\ntbd-version: 4\ntargets: [ x86_64-macos, arm64-macos ]\ninstall-name: '{path}'\ncurrent-version: 1\nexports:\n  - targets: [ x86_64-macos, arm64-macos ]\n    symbols: [ {syms} ]\n...\n")
    o = WORK / f'fn-{arch}'; run('clang-18', '-target', f'{arch}-apple-macosx{least}', '-ffreestanding', '-fno-stack-protector', '-Os', '-Wall', '-c', HERE / 'app/fn.c', '-o', f'{o}.o')
    run('ld64.lld-18', '-arch', arch, '-platform_version', 'macos', least, least, '-o', o, f'{o}.o', d / 'System.tbd', d / 'AS.tbd'); return o

def dress(app, exe, least, page_from, gone):
    c = app / 'Contents'; res = c / 'Resources'; f = c / 'Info.plist'; p = plistlib.loads(f.read_bytes())
    for k in ('ElectronAsarIntegrity', 'LSMinimumSystemVersion', 'DTSDKName', 'DTSDKBuild', 'DTXcode', 'DTXcodeBuild', 'NSAudioCaptureUsageDescription', 'NSAppTransportSecurity'): p.pop(k, None)
    p.update(CFBundleName='SHAKE!!', CFBundleDisplayName='SHAKE!!', CFBundleIdentifier='app.shake.mac', CFBundleExecutable=exe, CFBundleIconFile='shake.icns', CFBundleShortVersionString=VERSION, CFBundleVersion=VERSION, LSApplicationCategoryType='public.app-category.social-networking', NSHighResolutionCapable=True, NSHumanReadableCopyright='',
        NSBluetoothAlwaysUsageDescription='SHAKE!! uses Bluetooth to reach phones near you, if you pick it in Settings.', NSBluetoothPeripheralUsageDescription='SHAKE!! uses Bluetooth to reach phones near you, if you pick it in Settings.',
        NSCameraUsageDescription='SHAKE!! uses the camera when you take a photo or video to send.', NSMicrophoneUsageDescription='SHAKE!! uses the microphone when you record a sound or video to send.', NSLocalNetworkUsageDescription='SHAKE!! finds friends on your Wi-Fi and sends things straight to them.')
    if least: p['LSMinimumSystemVersion'] = least
    f.write_bytes(plistlib.dumps(p)); shutil.copy(WORK / 'shake.icns', res / 'shake.icns')
    for x in ('electron.icns', 'default_app.asar'): (res / x).unlink(missing_ok=True)
    to = res / 'app'; to.mkdir()
    for x in ('main.js', 'lan.js', 'blue.js', 'preload.js', 'package.json'): shutil.copy(page_from / x, to / x)
    shutil.copytree(page_from / gone, to / gone)
    for d in [res, *c.glob('Frameworks/Electron Framework.framework/Versions/A/Resources')]:
        for l in d.glob('*.lproj'):
            if l.name[:-6] not in KEEP: shutil.rmtree(l)

def pack(folder, name):
    z = OUT / f'{name}.zip'; z.unlink(missing_ok=True); run('zip', '-qry', '-9', z, '.', '-i', '*', cwd=folder); print(z.name, z.stat().st_size // 1048576, 'MB')

def new(at):
    d = WORK / 'out-new'; shutil.rmtree(d, ignore_errors=True); d.mkdir(); app = d / 'SHAKE!!.app'; shutil.copytree(WORK / 'new-arm/Electron.app', app, symlinks=True); x64 = WORK / 'new-x64/Electron.app'
    for f in sorted(app.rglob('*')):
        if '_CodeSignature' in f.parts: continue
        if macho(f): run('llvm-lipo-18', '-create', f, x64 / f.relative_to(app), '-output', f'{f}.fat'); mode = f.stat().st_mode; os.replace(f'{f}.fat', f); f.chmod(mode)
    for f in x64.rglob('*'):
        t = app / f.relative_to(x64)
        if f.is_file() and not f.is_symlink() and not t.exists(): shutil.copy2(f, t)
    dress(app, 'SHAKE', '11.0', at, 'page'); m = app / 'Contents/MacOS'; (m / 'Electron').rename(m / 'SHAKE')
    run('llvm-lipo-18', '-create', helper('arm64', '11.0'), helper('x86_64', '11.0'), '-output', m / 'fnwatch'); (m / 'fnwatch').chmod(0o755)
    for h in (app / 'Contents/Frameworks').glob('*.app'): # Electron leaves these blank, and then they don't get signed as part of the app
        f = h / 'Contents/Info.plist'; p = plistlib.loads(f.read_bytes()); p.update(CFBundleExecutable=h.stem, CFBundleName=h.stem, CFBundleDisplayName=h.stem, CFBundleIdentifier='app.shake.mac.helper' + h.stem[15:].lower().replace(' (', '.').replace(')', ''), CFBundleShortVersionString=VERSION, CFBundleVersion=VERSION); f.write_bytes(plistlib.dumps(p))
    run(WORK / 'rc/rcodesign', 'sign', app, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL); seal.seal(app); seal.check(app); return d

def old(at):
    d = WORK / 'out-old'; shutil.rmtree(d, ignore_errors=True); d.mkdir(); app = d / 'SHAKE!!.app'; shutil.copytree(WORK / 'v3/Electron.app', app, symlinks=True)
    dress(app, 'SHAKE', None, at, 'page-old'); c = app / 'Contents'; shutil.copy(helper('x86_64', '10.9'), c / 'MacOS/fnwatch'); (c / 'MacOS/fnwatch').chmod(0o755)
    shutil.copy(HERE / 'launcher/SHAKE', c / 'MacOS/SHAKE'); (c / 'MacOS/SHAKE').chmod(0o755)
    for f in ('unsupported.html', 'newer.html'): shutil.copy(HERE / 'launcher' / f, c / 'Resources' / f)
    shutil.copy(WORK / 'icon.png', c / 'Resources/icon.png'); return d

if __name__ == '__main__':
    at = page(); icon(); OUT.mkdir(exist_ok=True); a, b = old(at), new(at); pack(a, 'SHAKE-mac-10.9-to-10.15'); pack(b, 'SHAKE-mac-11-and-newer')
