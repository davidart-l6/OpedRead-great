"""Prepare the pinned Android ARM64 speech runtimes from upstream releases."""

import argparse
from hashlib import sha256
from io import BytesIO
import json
from pathlib import Path
import tarfile
from tempfile import NamedTemporaryFile
from urllib.request import urlopen
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parent.parent
DEPS = ROOT / "local-dependencies"
LOCK = Path(__file__).with_name("runtime-lock.json")


def checked(data, expected, label):
    if sha256(data).hexdigest() != expected:
        raise ValueError(f"SHA-256 mismatch for {label}")
    return data


def atomic_write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=path.parent, prefix=f".{path.name}.", delete=False) as temporary:
        staged = Path(temporary.name)
        try:
            temporary.write(data)
            temporary.close()
            staged.replace(path)
        finally:
            temporary.close()
            staged.unlink(missing_ok=True)


def release(name, spec, directory, offline):
    path = directory / name
    if path.is_file():
        return checked(path.read_bytes(), spec["sha256"], path)
    if offline:
        raise FileNotFoundError(f"Offline runtime archive missing: {path}")
    print(f"Downloading {name}", flush=True)
    with urlopen(spec["url"], timeout=90) as response:
        data = checked(response.read(), spec["sha256"], name)
    atomic_write(path, data)
    return data


def unpack_files(name, data, spec):
    if name.endswith(".tgz"):
        with tarfile.open(fileobj=BytesIO(data), mode="r:gz") as archive:
            for target, (member, digest) in spec["files"].items():
                entry = archive.getmember(member)
                if not entry.isfile():
                    raise ValueError(f"Expected a regular file: {member}")
                with archive.extractfile(entry) as source:
                    atomic_write(DEPS / target, checked(source.read(), digest, member))
        return

    if "nestedAar" in spec:
        member, digest = spec["nestedAar"]
        with ZipFile(BytesIO(data)) as packages:
            data = checked(packages.read(member), digest, member)
    with ZipFile(BytesIO(data)) as archive:
        for target, (member, digest) in spec["files"].items():
            atomic_write(DEPS / target, checked(archive.read(member), digest, member))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--downloads", type=Path, default=DEPS / "downloads",
                        help="Directory for the pinned upstream archives")
    parser.add_argument("--offline", action="store_true",
                        help="Verify and use only archives already in the download directory")
    args = parser.parse_args()

    try:
        for name, spec in json.loads(LOCK.read_text(encoding="utf-8")).items():
            unpack_files(name, release(name, spec, args.downloads, args.offline), spec)
            print(f"Verified {name}", flush=True)
    except (OSError, ValueError, KeyError, tarfile.TarError) as error:
        parser.exit(1, f"Unable to prepare speech runtimes: {error}\n")
    print(f"Speech runtimes prepared in {DEPS}")


if __name__ == "__main__":
    main()
