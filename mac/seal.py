"""Finishes and checks the signature rcodesign puts on the new Mac app.
rcodesign signs the helper apps inside Frameworks, but leaves them off the main app's list of sealed contents, and macOS then calls the app "damaged". seal() adds them; check() goes through what macOS looks at."""
import hashlib, os, plistlib, struct
from pathlib import Path
sha = lambda b: hashlib.sha256(b).digest()
FAT, THIN = b'\xca\xfe\xba\xbe', b'\xcf\xfa\xed\xfe'
def macho(p): return p.is_file() and not p.is_symlink() and p.open('rb').read(4) in (FAT, THIN)

def signatures(d):
    """One for each chip: where the code directory is, its bytes, and where that chip's part starts."""
    starts = [0] if d[:4] == THIN else [struct.unpack_from('>I', d, 16 + 20 * i)[0] for i in range(struct.unpack_from('>I', d, 4)[0])]; found = []
    for o in starts:
        q = o + 32; link = sig = None
        for _ in range(struct.unpack_from('<I', d, o + 16)[0]):
            c, s = struct.unpack_from('<II', d, q)
            if c == 0x19 and d[q + 8:q + 24].rstrip(b'\0') == b'__LINKEDIT': link = sum(struct.unpack_from('<QQ', d, q + 40))
            if c == 0x1d: sig = struct.unpack_from('<II', d, q + 8)
            q += s
        assert sig, 'not signed'; assert sum(sig) == link, 'the signature is not at the very end'
        b = o + sig[0]
        for i in range(struct.unpack_from('>I', d, b + 8)[0]):
            kind, off = struct.unpack_from('>II', d, b + 12 + 8 * i)
            if kind == 0: at = b + off; found.append((at, bytes(d[at:at + struct.unpack_from('>I', d, at + 4)[0]]), o))
    assert len(found) == len(starts); return found

def main_file(bundle):
    """The signed program of an .app or .framework, its Info.plist and its list of contents."""
    c = bundle / 'Contents' if bundle.suffix == '.app' else bundle / 'Versions/A'; info = c / 'Info.plist' if bundle.suffix == '.app' else c / 'Resources/Info.plist'
    exe = plistlib.loads(info.read_bytes())['CFBundleExecutable']; return (c / 'MacOS' / exe if bundle.suffix == '.app' else c / exe), info, c / '_CodeSignature/CodeResources'

def nested(f):
    h = [sha(cd)[:20] for _, cd, _ in signatures(f.read_bytes())]; return {'cdhash': h[0], 'requirement': ' or '.join(f'cdhash H"{x.hex()}"' for x in h)}

def seal(app):
    exe, _, res = main_file(app); r = plistlib.loads(res.read_bytes()); old = sha(res.read_bytes())
    for h in sorted((app / 'Contents/Frameworks').glob('*.app')): r['files2'][f'Frameworks/{h.name}'] = nested(main_file(h)[0])
    r['files2'] = dict(sorted(r['files2'].items())); res.write_bytes(plistlib.dumps(r)); new = sha(res.read_bytes()); d = bytearray(exe.read_bytes())
    for at, cd, _ in signatures(d): # the program's signature holds the fingerprint of that list
        spot = at + struct.unpack_from('>I', cd, 16)[0] - 32 * 3; assert d[spot:spot + 32] == old; d[spot:spot + 32] = new
    exe.write_bytes(d)

def check(app):
    bundles = [app, *(app / 'Contents/Frameworks').glob('*.app'), *(app / 'Contents/Frameworks').glob('*.framework')]
    for f in app.rglob('*'):
        if not macho(f): continue
        d = f.read_bytes()
        for _, cd, o in signatures(d):
            hashes, _, _, n, limit = struct.unpack_from('>IIIII', cd, 16); page = 1 << cd[39]
            for k in range(n): assert sha(d[o + k * page:o + min((k + 1) * page, limit)]) == cd[hashes + 32 * k:hashes + 32 * k + 32], f'{f}: changed after signing'
    for b in bundles:
        exe, info, res = main_file(b); base = res.parent.parent; r = plistlib.loads(res.read_bytes())['files2']
        for _, cd, _ in signatures(exe.read_bytes()):
            h = struct.unpack_from('>I', cd, 16)[0]; assert cd[h - 32:h] == sha(info.read_bytes()), f'{b.name}: Info.plist'; assert cd[h - 96:h - 64] == sha(res.read_bytes()), f'{b.name}: list of contents'
        inside = [base / k for k, v in r.items() if isinstance(v, dict) and 'cdhash' in v]
        for k, v in r.items():
            p = base / k; v = v if isinstance(v, dict) else {}
            if 'cdhash' in v:
                n = nested(main_file(p)[0] if p.suffix in ('.app', '.framework') else p); assert v['cdhash'] == n['cdhash'] and all(x in v['requirement'] for x in n['requirement'].split(' or ')), f'{b.name}: {k} is another version'
            elif 'symlink' in v: assert os.readlink(p) == v['symlink'], k
            elif 'hash2' in v: assert sha(p.read_bytes()) == v['hash2'], f'{b.name}: {k} changed'
        for p in base.rglob('*'): # everything there must be on the list
            if (p.is_dir() and not p.is_symlink()) or p in (exe, res) or any(i == p or i in p.parents for i in inside): continue
            k = str(p.relative_to(base))
            if b.suffix == '.app' and k in ('Info.plist', 'PkgInfo'): continue
            assert k in r, f'{b.name}: {k} is not on the list'
    print('signature ok:', app.name, len(bundles), 'bundles')
