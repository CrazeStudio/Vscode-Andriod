#!/usr/bin/env python3
# Fetches aarch64 proot from the Termux repo together with EVERY shared library it needs
# (libtalloc, libandroid-shmem, ...), renames them to lib*.so (Android only unpacks those)
# and re-links them so they find each other inside the app's native lib folder.
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request

NL = chr(10)
BASE = 'https://packages.termux.dev/apt/termux-main'
JNI = 'app/src/main/jniLibs/arm64-v8a'
SYSTEM = {'libc.so', 'libm.so', 'libdl.so', 'liblog.so', 'libz.so', 'libstdc++.so', 'libandroid.so'}
SKIP = {'termux-exec', 'termux-tools', 'termux-core', 'termux-keyring', 'dpkg', 'apt', 'bash', 'coreutils'}

tmp = tempfile.mkdtemp()


def download(url, dest):
    with urllib.request.urlopen(url, timeout=180) as r, open(dest, 'wb') as f:
        shutil.copyfileobj(r, f)


download(BASE + '/dists/stable/main/binary-aarch64/Packages', os.path.join(tmp, 'Packages'))
pk = {}
with open(os.path.join(tmp, 'Packages'), encoding='utf-8') as fh:
    for block in fh.read().split(NL + NL):
        d = {}
        for line in block.split(NL):
            if not line.startswith(' ') and ': ' in line:
                k, v = line.split(': ', 1)
                d[k] = v
        if 'Package' in d:
            pk[d['Package']] = d


def norm(n):
    return re.sub('[.]so.*$', '.so', n)


libs = {}
roots = {}
seen = set()


def visit(name):
    if name in seen or name in SKIP or name not in pk:
        return
    seen.add(name)
    deb = os.path.join(tmp, name + '.deb')
    print('Downloading', name, pk[name]['Filename'])
    download(BASE + '/' + pk[name]['Filename'], deb)
    out = os.path.join(tmp, 'x_' + name)
    os.makedirs(out)
    subprocess.check_call(['dpkg-deb', '-x', deb, out])
    roots[name] = out
    for dp, dn, fn in os.walk(out):
        for f in fn:
            if re.search('[.]so([.]|$)', f):
                real = os.path.realpath(os.path.join(dp, f))
                if os.path.isfile(real):
                    libs.setdefault(f, real)
    for item in pk[name].get('Depends', '').split(','):
        item = item.strip()
        if item:
            visit(item.split('|')[0].strip().split(' ')[0])


def find(root, name, parent=None):
    for dp, dn, fn in os.walk(root):
        if name in fn and (parent is None or os.path.basename(dp) == parent):
            return os.path.join(dp, name)
    return None


def run(*a):
    return subprocess.run(a, capture_output=True, text=True)


def needed(path):
    return run('patchelf', '--print-needed', path).stdout.split()


visit('proot')
if 'proot' not in roots:
    sys.exit('proot not found in Termux repo')
proot_src = find(roots['proot'], 'proot', 'bin')
loader_src = find(roots['proot'], 'loader')
if not proot_src or not loader_src:
    sys.exit('proot or loader missing in the package')

os.makedirs(JNI, exist_ok=True)
targets = []
for attempt in range(8):
    shutil.copy(proot_src, os.path.join(JNI, 'libproot.so'))
    shutil.copy(loader_src, os.path.join(JNI, 'libproot-loader.so'))
    targets = [os.path.join(JNI, 'libproot.so')]
    for name, real in libs.items():
        dst = os.path.join(JNI, norm(name))
        shutil.copy(real, dst)
        if dst not in targets:
            targets.append(dst)
    for t in targets:
        run('patchelf', '--remove-rpath', t)
        if not t.endswith('libproot.so'):
            run('patchelf', '--set-soname', os.path.basename(t), t)
        for n in needed(t):
            if n in libs and norm(n) != n:
                subprocess.check_call(['patchelf', '--replace-needed', n, norm(n), t])
    missing = set()
    for t in targets:
        for n in needed(t):
            if n not in SYSTEM and not os.path.exists(os.path.join(JNI, n)):
                missing.add(n)
    if not missing:
        break
    progress = False
    for m in sorted(missing):
        guess = norm(m)[:-3]
        if guess in pk and guess not in seen:
            visit(guess)
            progress = True
    if not progress:
        print('Unresolved libraries:', sorted(missing))
        sys.exit(1)

for t in targets:
    os.chmod(t, 0o755)
    print(os.path.basename(t), '->', ' '.join(needed(t)))
os.chmod(os.path.join(JNI, 'libproot-loader.so'), 0o755)
print('proot payload ready')
