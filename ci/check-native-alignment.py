#!/usr/bin/env python3
"""Check all 64-bit Android ELF PT_LOAD segment alignments inside an APK."""
import argparse
import struct
import zipfile


def audit(apk):
    failures=[]
    checked=0
    with zipfile.ZipFile(apk) as archive:
        for entry in archive.infolist():
            parts=entry.filename.split("/")
            if len(parts)!=3 or parts[0]!="lib" or parts[1] not in ("arm64-v8a","x86_64") or not parts[2].endswith(".so"):
                continue
            checked+=1
            with archive.open(entry) as stream:
                header=stream.read(64)
                if len(header)!=64 or header[:6]!=b"\x7fELF\x02\x01":
                    failures.append(f"{entry.filename}: not a little-endian ELF64 object")
                    continue
                phoff=struct.unpack_from("<Q",header,32)[0]
                entsize, count=struct.unpack_from("<HH",header,54)
                if not count or entsize<56 or phoff+entsize*count>entry.file_size:
                    failures.append(f"{entry.filename}: invalid program-header table")
                    continue
                stream.seek(phoff)
                loads=0
                alignments=[]
                for _ in range(count):
                    fields=struct.unpack_from("<IIQQQQQQ",stream.read(entsize))
                    kind,flags,offset,address,physical,filesize,memsize,align=fields
                    if kind!=1:continue
                    loads+=1
                    alignments.append(align)
                    if align<16384 or align&(align-1) or (address-offset)%16384!=0:
                        failures.append(f"{entry.filename}: incompatible PT_LOAD alignment {align}, offset {offset}, address {address}")
                if not loads:
                    failures.append(f"{entry.filename}: no PT_LOAD segment")
                print(f"{entry.filename}: PT_LOAD alignments {alignments}")
    if not checked:
        failures.append("No 64-bit Android native libraries found")
    if failures:
        raise SystemExit("\n".join(failures))
    print(f"Checked {checked} 64-bit native libraries")


if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk")
    audit(parser.parse_args().apk)
