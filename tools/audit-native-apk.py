"""Check the machine, PT_LOAD alignment and identity of OpedRead's native files."""

import argparse
from hashlib import sha256
import json
from pathlib import Path
import struct
from zipfile import ZIP_STORED, ZipFile


PAGE_SIZE = 16384
ARM64 = 183


def elf_details(data):
    if data[:6] != b"\x7fELF\x02\x01":
        raise ValueError("Expected a little-endian ELF64 file")
    machine = struct.unpack_from("<H", data, 18)[0]
    program_headers, section_headers = struct.unpack_from("<QQ", data, 32)
    program_size, program_count, section_size, section_count, name_index = struct.unpack_from("<HHHHH", data, 54)
    alignment = []
    for index in range(program_count):
        kind, _, offset, address, _, _, _, page = struct.unpack_from(
            "<IIQQQQQQ", data, program_headers + index * program_size)
        if kind == 1:
            alignment.append((page, offset, address))
    symbols = []
    if section_count and name_index < section_count:
        names_offset, names_size = struct.unpack_from("<QQ", data, section_headers + name_index * section_size + 24)
        names = data[names_offset:names_offset + names_size]
        for index in range(section_count):
            name_offset = struct.unpack_from("<I", data, section_headers + index * section_size)[0]
            name = names[name_offset:names.find(b"\0", name_offset)].decode("ascii", errors="replace")
            if name in (".symtab", ".debug_info", ".zdebug_info"):
                symbols.append(name)
    return machine, alignment, symbols


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    options = parser.parse_args()
    lock = json.loads(Path(__file__).with_name("runtime-lock.json").read_text(encoding="utf-8"))
    files = {name.replace("jniLibs/", "lib/", 1): digest
             for archive in lock.values() for name, (_, digest) in archive["files"].items()
             if name.endswith((".so", ".bin"))}
    with ZipFile(options.apk) as apk, options.apk.open("rb") as raw_apk:
        native_files = {name for name in apk.namelist() if name.startswith("lib/") and name.endswith(".so")}
        if native_files != {name for name in files if name.startswith("lib/")}:
            raise SystemExit("The APK's native library list differs from the runtime lock")
        for name, digest in files.items():
            entry = apk.getinfo(name)
            data = apk.read(entry)
            if sha256(data).hexdigest() != digest:
                raise SystemExit(f"Packaged bytes differ from the runtime lock: {name}")
            machine, segments, symbols = elf_details(data)
            if machine != ARM64 or not segments:
                raise SystemExit(f"Packaged library is not a loadable ARM64 ELF: {name}")
            aligned = all(page >= PAGE_SIZE and (offset - address) % PAGE_SIZE == 0
                          for page, offset, address in segments)
            if name.startswith("lib/") and not aligned:
                raise SystemExit(f"Primary library does not support 16 KiB pages: {name}")
            if entry.compress_type == ZIP_STORED and name.startswith("lib/"):
                raw_apk.seek(entry.header_offset + 26)
                names, extras = struct.unpack("<HH", raw_apk.read(4))
                if (entry.header_offset + 30 + names + extras) % PAGE_SIZE:
                    raise SystemExit(f"Uncompressed library lacks 16 KiB ZIP alignment: {name}")
            format_name = "stored" if entry.compress_type == ZIP_STORED else "compressed"
            alignments = ", ".join(hex(value) for value, _, _ in segments)
            print(f"{name} | ARM64 | PT_LOAD {alignments} | {format_name} | "
                  f"symbols {', '.join(symbols) or 'stripped'} | SHA-256 {digest}")


if __name__ == "__main__":
    main()
