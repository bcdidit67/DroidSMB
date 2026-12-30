#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-2.0-or-later
"""Prepare the pinned ARM64 runtime without installing or executing a .deb."""

import argparse
import hashlib
import io
from pathlib import Path
import subprocess
import tarfile
import tempfile
from urllib.request import urlopen


ROOT = Path(__file__).resolve().parent
OUTPUT = ROOT / 'app/src/main/jniLibs/arm64-v8a'
MIRRORS = ('https://packages.termux.dev/apt/termux-main',
           'https://mirrors.tuna.tsinghua.edu.cn/termux/apt/termux-main')
# Paths and package SHA-256 from termux-main, stable/main/binary-aarch64/Packages.
PACKAGES = (
    ('p/proot/proot_5.1.107.106_aarch64.deb',
     '0ac16044ed235e085e9f18ad834ae96220ef46d60a81449b60a65aa18de7c5fa',
     {'bin/proot': 'libproot_exec.so', 'libexec/proot/loader': 'libproot_loader.so'}),
    ('libt/libtalloc/libtalloc_2.6.0_aarch64.deb',
     '9e1a28ccd53d96cf3f45ee51275f006f642cada4ee551dc38a1a96d4978d753d',
     {'lib/libtalloc.so.2.6.0': 'libtalloc.so'}),
    ('liba/libandroid-shmem/libandroid-shmem_0.7_aarch64.deb',
     '0da3a24d558b93c92bcf8d611e0826a99ff96e396b148e6cdf33b47c47c57ff6',
     {'lib/libandroid-shmem.so': 'libandroid-shmem.so'}),
)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def get_package(path, expected, local):
    name = Path(path).name
    if local:
        data = (local / name).read_bytes()
        if digest(data) != expected:
            raise ValueError(f'{name}: SHA-256 mismatch')
        return data
    for base in MIRRORS:
        url = f'{base}/pool/main/{path}'
        print(f'Fetching {url}')
        try:
            with urlopen(url, timeout=30) as response:
                data = response.read(1024 * 1024)
            if digest(data) == expected:
                return data
            print(f'{name}: SHA-256 mismatch')
        except OSError as exc:
            print(exc)
    raise ValueError(f'No verified copy of {name}; use --deb-dir with the pinned packages')


def adapt(data, name):
    # Only for these exact package hashes. Shorten unique .dynstr entries in
    # place, preserving ELF offsets and 16 KiB segment alignment. The loader
    # is static. Android extracts lib*.so, not versioned lib*.so.2 names.
    if name == 'libproot_loader.so':
        return data
    changes = [(b'/data/data/com.termux/files/usr/lib\0', b'$ORIGIN\0')]
    if name in ('libproot_exec.so', 'libtalloc.so'):
        changes.append((b'libtalloc.so.2\0', b'libtalloc.so\0'))  # NEEDED / SONAME
    for old, new in changes:
        if data.count(old) != 1 or len(new) > len(old):
            raise ValueError(f'{name}: unexpected ELF string table')
        data = data.replace(old, new.ljust(len(old), b'\0'))
    return data


def checksums(directory):
    return {p.name: digest(p.read_bytes()) for p in directory.glob('*.so')}


def prepare(local):
    expected = {name: sha for sha, name in (line.split() for line in
                (ROOT / 'native.sha256').read_text(encoding='ascii').splitlines())}
    if OUTPUT.exists() and any(OUTPUT.iterdir()):
        if checksums(OUTPUT) == expected:
            print('Verified existing ARM64 runtime.')
            return
        raise ValueError(f'Not overwriting existing files. Back up and move {OUTPUT} first.')

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=OUTPUT.parent) as tmp:
        package = Path(tmp) / 'package.deb'
        stage = Path(tmp) / 'arm64-v8a'
        stage.mkdir()
        for path, sha, files in PACKAGES:
            package.write_bytes(get_package(path, sha, local))
            payload = subprocess.check_output(['ar', 'p', package, 'data.tar.xz'])
            with tarfile.open(fileobj=io.BytesIO(payload), mode='r:xz') as archive:
                for member, name in files.items():
                    info = archive.getmember('./data/data/com.termux/files/usr/' + member)
                    if not info.isfile():
                        raise ValueError(f'{member}: expected regular file')
                    with archive.extractfile(info) as stream:
                        (stage / name).write_bytes(adapt(stream.read(), name))
        if checksums(stage) != expected:
            raise ValueError('Prepared files do not match native.sha256')
        stage.rename(OUTPUT)
    print('Verified and installed ARM64 runtime in app/src/main/jniLibs/arm64-v8a.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--deb-dir', type=Path, help='read the three pinned .deb files locally; no network')
    try:
        prepare(parser.parse_args().deb_dir)
    except (OSError, ValueError, KeyError, tarfile.TarError, subprocess.CalledProcessError) as err:
        parser.exit(1, f'Native preparation failed: {err}\n')
