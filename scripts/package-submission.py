#!/usr/bin/env python3
"""Export committed source and documentation without local configuration or build output."""
import argparse
import hashlib
import io
from pathlib import Path, PurePosixPath
import subprocess
import tarfile
import time
import zipfile

ROOT = Path(__file__).resolve().parent.parent
SOURCE_ROOTS = {'backend', 'faculty-web', 'company-web', 'student-web', 'docs', 'scripts', 'config'}
ROOT_FILES = {'README.md', 'pom.xml', 'compose.yaml', '.gitignore'}
EXCLUDED_PARTS = {'target', 'node_modules', 'dist', '.angular', '__pycache__', '.git'}


def included(name):
    path = PurePosixPath(name)
    return ((path.parts[0] in SOURCE_ROOTS or name in ROOT_FILES)
            and not EXCLUDED_PARTS.intersection(path.parts)
            and path.name.lower() not in {'agents.md', 'skill.md', '.env'}
            and not path.name.endswith(('.local.properties', '.log', '.pyc'))
            and not path.name.startswith('.env.'))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('output', type=Path, help='ZIP destination outside the project directory')
    args = parser.parse_args()
    output = args.output.expanduser().resolve()
    if output.is_relative_to(ROOT):
        parser.error('Choose an output path outside the project directory.')
    if output.exists() or output.with_suffix(output.suffix + '.sha256').exists():
        parser.error('The output or checksum already exists; choose a new filename.')
    revision = subprocess.check_output(['git', 'rev-parse', 'HEAD'], cwd=ROOT, text=True).strip()
    source = subprocess.check_output(['git', 'archive', '--format=tar', revision], cwd=ROOT)
    output.parent.mkdir(parents=True, exist_ok=True)
    count = 0
    with tarfile.open(fileobj=io.BytesIO(source)) as archive, zipfile.ZipFile(output, 'x', zipfile.ZIP_DEFLATED) as bundle:
        for entry in archive.getmembers():
            if not entry.isfile() or not included(entry.name):
                continue
            data = archive.extractfile(entry).read()
            item = zipfile.ZipInfo('InternHub/' + entry.name, time.gmtime(entry.mtime)[:6])
            item.create_system = 3
            item.external_attr = (entry.mode | 0o100000) << 16
            item.compress_type = zipfile.ZIP_DEFLATED
            bundle.writestr(item, data)
            count += 1
    checksum = hashlib.sha256(output.read_bytes()).hexdigest()
    output.with_suffix(output.suffix + '.sha256').write_text(checksum + '  ' + output.name + '\n')
    print(f'Created {output} with {count} committed files from {revision}.')
    print('Local and uncommitted changes are excluded. SHA-256: ' + checksum)


if __name__ == '__main__':
    main()
