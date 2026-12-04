#!/usr/bin/env python3
"""Add classes.dex to the resource-only APK while preserving resource entries."""
import sys
import zipfile


def main() -> int:
    if len(sys.argv) != 4:
        print("usage: package_apk.py <resource-apk> <classes.dex> <out.apk>")
        return 2
    src, dex, out = sys.argv[1:]
    with zipfile.ZipFile(src, "r") as zin, zipfile.ZipFile(
        out, "w", compression=zipfile.ZIP_DEFLATED, allowZip64=True
    ) as zout:
        for item in zin.infolist():
            if item.filename == "classes.dex":
                continue
            data = zin.read(item.filename)
            info = zipfile.ZipInfo(item.filename, item.date_time)
            info.compress_type = (
                zipfile.ZIP_STORED
                if item.filename == "resources.arsc"
                else zipfile.ZIP_DEFLATED
            )
            info.external_attr = item.external_attr
            info.create_system = item.create_system
            zout.writestr(info, data)
        info = zipfile.ZipInfo("classes.dex")
        info.compress_type = zipfile.ZIP_DEFLATED
        info.external_attr = 0o644 << 16
        with open(dex, "rb") as fh:
            zout.writestr(info, fh.read())
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
