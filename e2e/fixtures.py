#!/usr/bin/env python3
"""Files a developer may build, download or produce and then commit by mistake, written the way their tools write
them: the same format, the same first bytes. e2e.sh pushes them and checks which rule rejects each one.

    python3 -I e2e/fixtures.py KIND > PATH
    python3 -I e2e/fixtures.py --list

Small on purpose: only what the files hook reads matters, the path and the first 8000 bytes.
"""
import bz2
import gzip
import io
import lzma
import struct
import sys
import tarfile
import zipfile


def zipped(entries):
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, data in entries.items():
            archive.writestr(name, data)
    return buffer.getvalue()


def tarred(entries):
    buffer = io.BytesIO()
    with tarfile.open(fileobj=buffer, mode="w") as archive:
        for name, data in entries.items():
            info = tarfile.TarInfo(name)
            info.size = len(data)
            info.mtime = 1700000000
            archive.addfile(info, io.BytesIO(data))
    return buffer.getvalue()


def java_class():
    """A valid class file: public class App, compiled for Java 21 (major version 65)."""
    def utf8(text):
        return b"\x01" + struct.pack(">H", len(text)) + text.encode()
    pool = utf8("App") + b"\x07\x00\x01" + utf8("java/lang/Object") + b"\x07\x00\x03"
    return (b"\xca\xfe\xba\xbe" + struct.pack(">HHH", 0, 65, 5) + pool
            + struct.pack(">HHHHHHH", 0x0021, 2, 4, 0, 0, 0, 0))


MANIFEST = b"Manifest-Version: 1.0\r\nCreated-By: 21 (Eclipse Adoptium)\r\n\r\n"


def jar():
    return zipped({"META-INF/MANIFEST.MF": MANIFEST, "com/example/App.class": java_class()})


def war():
    return zipped({"META-INF/MANIFEST.MF": MANIFEST, "WEB-INF/web.xml": b"<web-app/>\n",
                   "WEB-INF/classes/com/example/App.class": java_class(), "WEB-INF/lib/lib.jar": jar()})


def ear():
    return zipped({"META-INF/application.xml": b"<application/>\n", "web.war": war()})


def aar():
    return zipped({"AndroidManifest.xml": b"<manifest package=\"com.example\"/>\n", "classes.jar": jar()})


def dex():
    return b"dex\n035\x00" + bytes(104)


def apk():
    return zipped({"AndroidManifest.xml": b"\x03\x00\x08\x00" + bytes(60), "classes.dex": dex(),
                   "META-INF/MANIFEST.MF": MANIFEST})


def ipa():
    return zipped({"Payload/App.app/Info.plist": b"bplist00" + bytes(40), "Payload/App.app/App": macho()})


def wheel():
    return zipped({"app/__init__.py": b"VERSION = '1.0'\n",
                   "app-1.0.dist-info/METADATA": b"Metadata-Version: 2.1\nName: app\nVersion: 1.0\n",
                   "app-1.0.dist-info/WHEEL": b"Wheel-Version: 1.0\nTag: py3-none-any\n",
                   "app-1.0.dist-info/RECORD": b""})


def egg():
    return zipped({"app/__init__.py": b"VERSION = '1.0'\n", "EGG-INFO/PKG-INFO": b"Name: app\nVersion: 1.0\n"})


def nupkg():
    return zipped({"App.nuspec": b"<package><metadata><id>App</id><version>1.0.0</version></metadata></package>\n",
                   "[Content_Types].xml": b"<Types/>\n", "lib/net8.0/App.dll": pe()})


def gem():
    return tarred({"metadata.gz": gzip.compress(b"--- !ruby/object:Gem::Specification\nname: app\n", mtime=0),
                   "data.tar.gz": gzip.compress(tarred({"lib/app.rb": b"module App; end\n"}), mtime=0)})


def npm_package():
    """What `npm pack` writes: a gzipped tar of package/."""
    return gzip.compress(tarred({"package/package.json": b'{"name":"app","version":"1.0.0"}\n',
                   "package/index.js": b"module.exports = 42;\n"}), mtime=0)


def zip_archive():
    return zipped({"release/app.js": b"console.log(42);\n", "release/README.txt": b"Release 1.0\n"})


def tar_archive():
    return tarred({"backup/db.sql": b"CREATE TABLE t (id INT);\n"})


def tar_gz():
    return gzip.compress(tar_archive(), mtime=0)


def tar_bz2():
    return bz2.compress(tar_archive())


def tar_xz():
    return lzma.compress(tar_archive())


def zstd():
    """A zstd frame header (magic, then a frame header): tarfile cannot write zstd before Python 3.14."""
    return b"\x28\xb5\x2f\xfd\x24\x10\x81\x00\x00" + bytes(64)


def seven_zip():
    return b"7z\xbc\xaf\x27\x1c\x00\x04" + bytes(24)


def rar():
    return b"Rar!\x1a\x07\x01\x00" + bytes(24)


def docker_image():
    """What `docker save` writes: a tar of the image manifest and its layers."""
    layer = tarred({"app/server": elf()})
    return tarred({"manifest.json": b'[{"Config":"blobs/sha256/c0","RepoTags":["app:1.0"],"Layers":["blobs/sha256/l0"]}]',
                   "blobs/sha256/c0": b'{"architecture":"amd64","os":"linux"}', "blobs/sha256/l0": layer,
                   "oci-layout": b'{"imageLayoutVersion":"1.0.0"}'})


def rpm():
    lead = b"\xed\xab\xee\xdb\x03\x00\x00\x00\x00\x01" + b"app-1.0-1".ljust(66, b"\x00") + b"\x00\x01\x00\x05" + bytes(16)
    return lead + b"\x8e\xad\xe8\x01" + bytes(12)


def ar_member(name, data):
    header = f"{name:<16}{0:<12}{0:<6}{0:<6}{100644:<8}{len(data):<10}`\n".encode()
    return header + data + (b"\n" if len(data) % 2 else b"")


def deb():
    control = gzip.compress(tarred({"./control": b"Package: app\nVersion: 1.0\n"}), mtime=0)
    data = gzip.compress(tarred({"./usr/bin/app": elf()}), mtime=0)
    return (b"!<arch>\n" + ar_member("debian-binary", b"2.0\n") + ar_member("control.tar.gz", control)
            + ar_member("data.tar.gz", data))


def msi():
    """A Windows Installer database is an OLE compound file."""
    return b"\xd0\xcf\x11\xe0\xa1\xb1\x1a\xe1" + bytes(16) + b"\x3e\x00\x03\x00\xfe\xff\x09\x00" + bytes(480)


def dmg():
    """A disk image: its data, then the 512-byte "koly" trailer."""
    return bytes(1024) + b"koly" + struct.pack(">II", 4, 512) + bytes(500)


def snap():
    return b"hsqs" + struct.pack("<I", 1) + bytes(88)


def appimage():
    return elf(b"AI\x02")


def iso():
    """An ISO 9660 image: 32 KiB of system area, then the primary volume descriptor."""
    return bytes(32768) + b"\x01CD001\x01\x00" + b"LINUX".ljust(32) + b"UBUNTU".ljust(32) + bytes(1960)


def disk_image():
    """A raw disk image: a master boot record."""
    return bytes(446) + b"\x80" + bytes(15) + bytes(48) + b"\x55\xaa"


def vmdk():
    return b"KDMV\x01\x00\x00\x00" + bytes(504)


def vdi():
    return b"<<< Oracle VM VirtualBox Disk Image >>>\n".ljust(64, b"\x00") + b"\x7f\x10\xda\xbe" + bytes(444)


def vhd():
    """A dynamic virtual hard disk starts with a copy of its footer."""
    return b"conectix" + struct.pack(">IIQ", 2, 0x00010000, 512) + bytes(492)


def vhdx():
    return b"vhdxfile" + "Microsoft Windows".encode("utf-16-le") + bytes(480)


def qcow2():
    return b"QFI\xfb" + struct.pack(">I", 3) + bytes(96)


def ova():
    return tarred({"appliance.ovf": b"<Envelope/>\n", "appliance-disk1.vmdk": vmdk()})


def elf(osabi=b"\x00", file_type=2):
    """A 64-bit little-endian ELF header for x86-64: an executable (2), a shared object (3) or an object file (1)."""
    ident = b"\x7fELF\x02\x01\x01" + osabi.ljust(9, b"\x00")
    return ident + struct.pack("<HHIQQQIHHHHHH", file_type, 0x3E, 1, 0x401000, 64, 0, 0, 64, 56, 1, 64, 0, 0) + bytes(64)


def go_binary():
    """A Go build for Linux: an ELF executable that carries the Go build information."""
    return elf() + b"\xff Go buildinf:\x08\x02" + bytes(6) + b"go1.23.4" + bytes(64)


def macho():
    """A 64-bit Mach-O executable for arm64, as `GOOS=darwin GOARCH=arm64 go build` writes it."""
    return struct.pack("<IIIIIIII", 0xFEEDFACF, 0x0100000C, 0, 2, 0, 0, 0x00200085, 0) + b"__PAGEZERO" + bytes(64)


def pe():
    """A Windows PE file: the MZ header, its DOS stub, then the PE header for x86-64."""
    dos = b"MZ" + bytes(58) + struct.pack("<I", 64)
    return dos + b"PE\x00\x00" + struct.pack("<HHIIIHH", 0x8664, 1, 0, 0, 0, 240, 0x22) + b"\x0b\x02" + bytes(238)


def static_library():
    return b"!<arch>\n" + ar_member("main.o/", elf(file_type=1))


def coff_object():
    """An object file of the Microsoft compiler (COFF, x86-64)."""
    return struct.pack("<HHIIIHH", 0x8664, 1, 0, 0, 0, 0, 0) + b".text\x00\x00\x00" + bytes(32)


def wasm():
    return b"\x00asm\x01\x00\x00\x00\x01\x04\x01\x60\x00\x00"


def pyc():
    """Python 3.12 bytecode: its magic number, flags, then the marshalled code."""
    return b"\xcb\x0d\x0d\x0a" + bytes(12) + b"\xe3" + bytes(64)


def sqlite():
    return b"SQLite format 3\x00" + struct.pack(">HBBBBBB", 4096, 1, 1, 0, 64, 32, 32) + bytes(4072)


def hprof():
    return b"JAVA PROFILE 1.0.2\x00" + struct.pack(">IQ", 8, 1700000000000) + bytes(32)


def pdb():
    return b"Microsoft C/C++ MSF 7.00\r\n\x1aDS\x00\x00\x00" + struct.pack("<I", 4096) + bytes(64)


KINDS = {
    "class": java_class, "jar": jar, "war": war, "ear": ear, "aar": aar, "apk": apk, "ipa": ipa,
    "wheel": wheel, "egg": egg, "nupkg": nupkg, "gem": gem, "npm-package": npm_package,
    "zip": zip_archive, "tar": tar_archive, "tar-gz": tar_gz, "tar-bz2": tar_bz2, "tar-xz": tar_xz, "zstd": zstd,
    "7z": seven_zip, "rar": rar, "docker-image": docker_image,
    "rpm": rpm, "deb": deb, "msi": msi, "dmg": dmg, "snap": snap, "appimage": appimage,
    "iso": iso, "disk-image": disk_image, "vmdk": vmdk, "vdi": vdi, "vhd": vhd, "vhdx": vhdx, "qcow2": qcow2,
    "ova": ova,
    "elf": elf, "go-binary": go_binary, "macho": macho, "pe": pe, "shared-library": lambda: elf(file_type=3),
    "object": lambda: elf(file_type=1), "static-library": static_library, "coff-object": coff_object,
    "wasm": wasm, "pyc": pyc, "pdb": pdb, "sqlite": sqlite, "hprof": hprof,
}

if __name__ == "__main__":
    if sys.argv[1:] == ["--list"]:
        print("\n".join(KINDS))
    else:
        sys.stdout.buffer.write(KINDS[sys.argv[1]]())
