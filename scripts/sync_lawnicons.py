#!/usr/bin/env python3
"""Sync vendored Lawnicons from a fetched local upstream checkout."""
import argparse
import json
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET


def sync(source: Path, destination: Path) -> None:
    index = source / 'app/assets/appfilter.xml'
    names = {node.attrib['drawable'] for node in ET.parse(index).iter('item')}
    for name in names:
        if Path(name).name != name or not (source / 'svgs' / f'{name}.svg').is_file():
            raise ValueError(f'Missing or invalid SVG: {name}')
    revision = subprocess.check_output(['git', '-C', str(source), 'rev-parse', 'HEAD'], text=True).strip()
    destination.mkdir(parents=True, exist_ok=True)
    target = destination / 'svgs'
    target.mkdir(exist_ok=True)
    for old in target.glob('*.svg'):
        if old.stem not in names:
            old.unlink()
    for name in sorted(names):
        shutil.copyfile(source / 'svgs' / f'{name}.svg', target / f'{name}.svg')
    shutil.copyfile(index, destination / 'appfilter.xml')
    shutil.copyfile(source / 'LICENSE', destination / 'LICENSE')
    (destination / 'source.json').write_text(json.dumps({
        'repository': 'https://github.com/LawnchairLauncher/lawnicons',
        'revision': revision, 'icons': len(names),
    }, indent=2) + '\n')
    print(f'Synced {len(names)} icons at {revision}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, default=Path('lawnicons'))
    args = parser.parse_args()
    sync(args.source, Path(__file__).resolve().parent.parent / 'app/src/main/assets/lawnicons')
