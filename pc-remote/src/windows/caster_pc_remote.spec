# -*- mode: python ; coding: utf-8 -*-

a = Analysis(
    ['../caster_pc_remote/app.py'],
    pathex=['..'],
    binaries=[],
    datas=[
        ('../caster_pc_remote/caster.png', 'caster_pc_remote'),
        ('../caster_pc_remote/caster.ico', 'caster_pc_remote'),
    ],
    hiddenimports=['caster_pc_remote.input_backend', 'caster_pc_remote.qr'],
    hookspath=[],
    hooksconfig={},
    runtime_hooks=[],
    excludes=[],
    noarchive=False,
)
pyz = PYZ(a.pure)
exe = EXE(
    pyz,
    a.scripts,
    a.binaries,
    a.datas,
    [],
    name='Caster',
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=True,
    console=False,
    icon='../caster_pc_remote/caster.ico',
)
