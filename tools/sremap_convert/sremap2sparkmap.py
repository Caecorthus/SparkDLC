#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""sremap2sparkmap — StarRailExpress .sremap -> SparkDLC .sparkmap (spkm v2) converter.

Standalone Python 3.14+ CLI. No third-party dependencies: uses the standard-library
compression.zstd module. On older interpreters it falls back to uncompressed (raw-block)
zstd frames, which any zstd reader accepts, and says so in the report.

Container formats implemented from byte-level verification against
  - io.wifi.starrailexpress.mapsystem.MapPackageCodec / MapBlockPayload (upstream master)
  - dev.caecorthus.sparkdlc.round.mapreset.slime.storage.SlimeTemplateStore (this repo)

Commands:
  probe   <file.sremap> [...]            inspect and validate input, print a summary
  convert <file-or-dir> [...] [-o DIR]   convert to .sparkmap next to the input (or -o)

Conversion never overwrites an existing output. The verified container is written to
a temporary file in the same directory, fsynced and published atomically. Inputs are
only read.
"""

import argparse
import binascii
import hashlib
import io
import json
import os
import struct
import sys
import tempfile
import zlib

try:
    from compression import zstd as _pyzstd
except ImportError:  # Python < 3.14
    _pyzstd = None

CONVERTER_VERSION = "1.0"
GAME_DATA_VERSION = 3955  # Minecraft 1.21.1

# spkm v2 constants (SlimeTemplateStore)
SPKM_MAGIC = b"spkm"
SPKM_VERSION = 2
SPKM_HEADER_BYTES = 48
SPKM_BLOCK_TARGET = 2 * 1024 * 1024
SPKM_ZSTD_LEVEL = 22
SPKM_MAX_ENTRIES = 1 << 20
SPKM_MAX_ENTRY_BYTES = 1024 * 1024 * 1024

# sremap constants (MapPackageCodec)
SREM_MAGIC = 0x5352454D  # "SREM"
SREM_FORMAT_VERSION = 1
SREM_FLAG_HAS_BLOCKS = 1
SREM_MAX_MANIFEST_BYTES = 16 * 1024 * 1024
SREM_MAX_BLOCKS_BYTES = 256 * 1024 * 1024
SREM_MAX_PALETTE_SIZE = 1_000_000
SREM_MAX_SECTIONS = 1_000_000
SREM_MAX_BLOCK_ENTITIES = 500_000
SREM_MAX_BE_NBT_BYTES = 2 * 1024 * 1024
SECTION_VOLUME = 4096


class ConversionError(Exception):
    """Input or environment problem that must abort conversion with a clear reason."""


# ---------------------------------------------------------------------------
# NBT writer / reader (big-endian, Java/NbtIo layout, no compression)
# ---------------------------------------------------------------------------

TAG_END, TAG_BYTE, TAG_SHORT, TAG_INT, TAG_LONG, TAG_FLOAT, TAG_DOUBLE = 0, 1, 2, 3, 4, 5, 6
TAG_BYTE_ARRAY, TAG_STRING, TAG_LIST, TAG_COMPOUND, TAG_INT_ARRAY, TAG_LONG_ARRAY = 7, 8, 9, 10, 11, 12


class Byte(int):
    """Marker type for TAG_Byte."""


class Short(int):
    """Marker type for TAG_Short."""


class ByteArray(bytes):
    """Marker type for TAG_Byte_Array."""


class IntArray(list):
    """Marker type for TAG_Int_Array."""


class LongArray(list):
    """Marker type for TAG_Long_Array."""


class Float(float):
    """Marker type for TAG_Float (NBT float32)."""


def encode_mutf8(text):
    """Encode Java modified UTF-8 exactly as DataOutput.writeUTF / NBT strings do:
    NUL becomes the two-byte form 0xC0 0x80, supplementary characters are written
    as their UTF-16 surrogate pair (three bytes per unit). Lone surrogates are
    rejected — they cannot survive a round trip."""
    out = bytearray()
    for ch in text:
        cp = ord(ch)
        if cp == 0:
            out += b"\xc0\x80"
        elif cp < 0x80:
            out.append(cp)
        elif cp < 0x800:
            out.append(0xC0 | (cp >> 6))
            out.append(0x80 | (cp & 0x3F))
        elif cp < 0x10000:
            if 0xD800 <= cp <= 0xDFFF:
                raise ConversionError("lone surrogate U+%04X cannot be encoded as modified UTF-8" % cp)
            out.append(0xE0 | (cp >> 12))
            out.append(0x80 | ((cp >> 6) & 0x3F))
            out.append(0x80 | (cp & 0x3F))
        else:
            value = cp - 0x10000
            for unit in (0xD800 | (value >> 10), 0xDC00 | (value & 0x3FF)):
                out.append(0xE0 | (unit >> 12))
                out.append(0x80 | ((unit >> 6) & 0x3F))
                out.append(0x80 | (unit & 0x3F))
    return bytes(out)


def _write_string(buf, text):
    data = encode_mutf8(text)
    if len(data) > 0xFFFF:
        raise ConversionError("NBT string too long: %d bytes" % len(data))
    buf.write(struct.pack(">H", len(data)))
    buf.write(data)


def _tag_of(value):
    if isinstance(value, (bool, Byte)):
        return TAG_BYTE
    if isinstance(value, Short):
        return TAG_SHORT
    if isinstance(value, Long):
        return TAG_LONG
    if isinstance(value, Float):
        return TAG_FLOAT
    if isinstance(value, float):
        return TAG_DOUBLE
    if isinstance(value, int):
        return TAG_INT
    if isinstance(value, str):
        return TAG_STRING
    if isinstance(value, ByteArray):
        return TAG_BYTE_ARRAY
    if isinstance(value, IntArray):
        return TAG_INT_ARRAY
    if isinstance(value, LongArray):
        return TAG_LONG_ARRAY
    if isinstance(value, dict):
        return TAG_COMPOUND
    if isinstance(value, (list, tuple)):
        return TAG_LIST
    raise ConversionError("cannot encode NBT value of type %s" % type(value).__name__)


class Long(int):
    """Marker type for TAG_Long (NBT int64)."""


def _write_payload(buf, tag, value):
    if tag == TAG_BYTE:
        buf.write(struct.pack(">b", int(value)))
    elif tag == TAG_SHORT:
        buf.write(struct.pack(">h", value))
    elif tag == TAG_INT:
        buf.write(struct.pack(">i", int(value)))
    elif tag == TAG_LONG:
        buf.write(struct.pack(">q", int(value)))
    elif tag == TAG_FLOAT:
        buf.write(struct.pack(">f", float(value)))
    elif tag == TAG_DOUBLE:
        buf.write(struct.pack(">d", float(value)))
    elif tag == TAG_BYTE_ARRAY:
        buf.write(struct.pack(">i", len(value)))
        buf.write(bytes(value))
    elif tag == TAG_STRING:
        _write_string(buf, value)
    elif tag == TAG_LIST:
        if len(value) == 0:
            buf.write(struct.pack(">bi", TAG_END, 0))
            return
        elem_tag = _unify_list_tag(value)
        buf.write(struct.pack(">bi", elem_tag, len(value)))
        for item in value:
            _write_payload(buf, elem_tag, item)
    elif tag == TAG_COMPOUND:
        for key, item in value.items():
            item_tag = _tag_of(item)
            buf.write(struct.pack(">b", item_tag))
            _write_string(buf, key)
            _write_payload(buf, item_tag, item)
        buf.write(struct.pack(">b", TAG_END))
    elif tag == TAG_INT_ARRAY:
        buf.write(struct.pack(">i", len(value)))
        for item in value:
            buf.write(struct.pack(">i", int(item)))
    elif tag == TAG_LONG_ARRAY:
        buf.write(struct.pack(">i", len(value)))
        for item in value:
            v = int(item) & 0xFFFFFFFFFFFFFFFF
            if v >= 1 << 63:
                v -= 1 << 64
            buf.write(struct.pack(">q", v))
    else:
        raise ConversionError("unsupported NBT tag %d" % tag)


_NUMERIC_ORDER = [TAG_BYTE, TAG_SHORT, TAG_INT, TAG_LONG, TAG_FLOAT, TAG_DOUBLE]


def _unify_list_tag(values):
    """NBT lists are homogeneous. JSON data mixes ints/floats freely, so numeric
    lists coerce to the widest numeric type present; mixed compound/string content
    is refused rather than silently mangled."""
    tags = {_tag_of(item) for item in values}
    if len(tags) == 1:
        return tags.pop()
    if tags <= set(_NUMERIC_ORDER):
        for candidate in reversed(_NUMERIC_ORDER):
            if candidate in tags:
                return candidate
    raise ConversionError("heterogeneous NBT list cannot be encoded faithfully")


def nbt_encode(compound):
    """Encode a root compound with an empty name, exactly as NbtIo.writeCompound does."""
    if not isinstance(compound, dict):
        raise ConversionError("NBT root must be a compound")
    buf = io.BytesIO()
    buf.write(struct.pack(">b", TAG_COMPOUND))
    _write_string(buf, "")
    _write_payload(buf, TAG_COMPOUND, compound)
    return buf.getvalue()


class NbtReader:
    """Minimal reader used for round-trip verification."""

    def __init__(self, data):
        self.data = memoryview(data)
        self.pos = 0

    def _take(self, n):
        if n < 0 or self.pos + n > len(self.data):
            raise ConversionError("NBT truncated")
        out = bytes(self.data[self.pos:self.pos + n])
        self.pos += n
        return out

    def u8(self):
        return self._take(1)[0]

    def i16(self):
        return struct.unpack(">h", self._take(2))[0]

    def i32(self):
        return struct.unpack(">i", self._take(4))[0]

    def utf(self):
        length = struct.unpack(">H", self._take(2))[0]
        # NBT strings are Java modified UTF-8: decoding must rejoin surrogate pairs and
        # honor the two-byte NUL, and malformed input is a hard error — never silently
        # replaced, or a hostile or corrupt archive would be rewritten into wrong data.
        return decode_java_utf(self._take(length))

    def read_payload(self, tag):
        if tag == TAG_BYTE:
            return Byte(struct.unpack(">b", self._take(1))[0])
        if tag == TAG_SHORT:
            return Short(self.i16())
        if tag == TAG_INT:
            return self.i32()
        if tag == TAG_LONG:
            return Long(struct.unpack(">q", self._take(8))[0])
        if tag == TAG_FLOAT:
            return Float(struct.unpack(">f", self._take(4))[0])
        if tag == TAG_DOUBLE:
            return struct.unpack(">d", self._take(8))[0]
        if tag == TAG_BYTE_ARRAY:
            length = self.i32()
            return ByteArray(self._take(length))
        if tag == TAG_STRING:
            return self.utf()
        if tag == TAG_LIST:
            elem = self.u8()
            length = self.i32()
            if length < 0:
                raise ConversionError("negative NBT list length")
            return [self.read_payload(elem) for _ in range(length)]
        if tag == TAG_COMPOUND:
            obj = {}
            while True:
                key_tag = self.u8()
                if key_tag == TAG_END:
                    break
                name = self.utf()
                obj[name] = self.read_payload(key_tag)
            return obj
        if tag == TAG_INT_ARRAY:
            length = self.i32()
            return IntArray(struct.unpack(">%di" % length, self._take(4 * length)))
        if tag == TAG_LONG_ARRAY:
            length = self.i32()
            return LongArray(struct.unpack(">%dq" % length, self._take(8 * length)))
        raise ConversionError("unknown NBT tag %d" % tag)


def nbt_decode(data, unnamed_root=False):
    """Decode a root compound. Both NbtIo.writeCompound and the sremap block entity
    frames (verified against real package bytes) write the type byte followed by a
    u16 root name — usually empty — so the named form is the default. unnamed_root
    exists for raw NbtIo.write payloads only; the caller states the layout because
    guessing would silently corrupt one of the two forms."""
    reader = NbtReader(data)
    tag = reader.u8()
    if tag != TAG_COMPOUND:
        raise ConversionError("NBT root is not a compound")
    if not unnamed_root:
        reader.utf()  # root name
    out = reader.read_payload(TAG_COMPOUND)
    if reader.pos != len(data):
        raise ConversionError("trailing bytes after NBT root")
    return out


# ---------------------------------------------------------------------------
# zstd helpers (standard library with fallback to uncompressed frames)
# ---------------------------------------------------------------------------

_RAW_FRAME = b"\x28\xb5\x2f\xfd\xa0"  # single segment, four-byte content size, no checksum
_RAW_BLOCK_SIZE = 128 * 1024


def zstd_compress(data, level=SPKM_ZSTD_LEVEL):
    if _pyzstd is not None:
        return _pyzstd.compress(data, level), False
    # Fallback: a spec-valid zstd frame of raw (uncompressed) blocks.
    out = io.BytesIO()
    out.write(_RAW_FRAME)
    out.write(struct.pack("<I", len(data)))
    for pos in range(0, max(1, len(data)), _RAW_BLOCK_SIZE):
        chunk = data[pos:pos + _RAW_BLOCK_SIZE]
        last = int(pos + len(chunk) == len(data))
        header = (len(chunk) << 3) | last  # block type 0 = raw
        out.write(header.to_bytes(3, "little"))
        out.write(chunk)
    return out.getvalue(), True


def _read_raw_frame(data):
    """Read only the raw-block subset written above, for verification on Python < 3.14."""
    if len(data) < 9 or not data.startswith(_RAW_FRAME):
        raise ConversionError("reading compressed zstd frames requires Python 3.14+")
    size = struct.unpack_from("<I", data, 5)[0]
    pos = 9
    out = bytearray()
    while pos + 3 <= len(data):
        header = int.from_bytes(data[pos:pos + 3], "little")
        pos += 3
        length = header >> 3
        if header & 6 or length > _RAW_BLOCK_SIZE or pos + length > len(data):
            raise ConversionError("invalid raw zstd block")
        out.extend(data[pos:pos + length])
        pos += length
        if header & 1:
            if len(out) != size or pos != len(data):
                raise ConversionError("raw zstd frame length mismatch")
            return bytes(out)
    raise ConversionError("incomplete raw zstd frame")


def zstd_decompress(data, expected=None):
    if _pyzstd is not None:
        out = _pyzstd.decompress(data)
    else:
        out = _read_raw_frame(data)
    if expected is not None and len(out) != expected:
        raise ConversionError("zstd frame decoded to %d bytes, expected %d" % (len(out), expected))
    return out


# ---------------------------------------------------------------------------
# .sremap input parsing
# ---------------------------------------------------------------------------

def decode_java_utf(raw):
    """Decode Java modified UTF-8 (DataInput.readUTF / NBT strings).

    The two-byte null (0xC0 0x80) becomes U+0000; supplementary characters arrive
    as surrogate pairs and are rejoined. Anything structurally invalid — truncated
    sequences, bad continuation bytes, 4-byte standard-UTF-8 forms — is refused
    with a hard error instead of replacement characters.
    """
    units = []
    i = 0
    n = len(raw)
    while i < n:
        b = raw[i]
        if b < 0x80:
            units.append(b)
            i += 1
        elif (b & 0xE0) == 0xC0:
            if i + 1 >= n or (raw[i + 1] & 0xC0) != 0x80:
                raise ConversionError("malformed modified UTF-8")
            value = ((b & 0x1F) << 6) | (raw[i + 1] & 0x3F)
            units.append(value)
            i += 2
        elif (b & 0xF0) == 0xE0:
            if i + 2 >= n or (raw[i + 1] & 0xC0) != 0x80 or (raw[i + 2] & 0xC0) != 0x80:
                raise ConversionError("malformed modified UTF-8")
            value = ((b & 0x0F) << 12) | ((raw[i + 1] & 0x3F) << 6) | (raw[i + 2] & 0x3F)
            units.append(value)
            i += 3
        else:
            raise ConversionError("malformed modified UTF-8")
    # rejoin surrogate pairs
    chars = []
    j = 0
    while j < len(units):
        u = units[j]
        if 0xD800 <= u <= 0xDBFF and j + 1 < len(units) and 0xDC00 <= units[j + 1] <= 0xDFFF:
            chars.append(chr(0x10000 + ((u - 0xD800) << 10) + (units[j + 1] - 0xDC00)))
            j += 2
        else:
            chars.append(chr(u))
            j += 1
    return "".join(chars)


class SremapReader:
    def __init__(self, data):
        self.data = memoryview(data)
        self.pos = 0

    def take(self, n, what):
        if n < 0 or self.pos + n > len(self.data):
            raise ConversionError("sremap truncated while reading " + what)
        out = bytes(self.data[self.pos:self.pos + n])
        self.pos += n
        return out

    def u8(self):
        return self.take(1, "byte")[0]

    def i16(self):
        return struct.unpack(">h", self.take(2, "int16"))[0]

    def u16(self):
        return struct.unpack(">H", self.take(2, "uint16"))[0]

    def i32(self):
        return struct.unpack(">i", self.take(4, "int32"))[0]

    def i64(self):
        return struct.unpack(">q", self.take(8, "int64"))[0]

    def utf(self):
        length = self.u16()
        return decode_java_utf(self.take(length, "palette string"))

    def varint(self, what):
        result = 0
        for shift in range(0, 35, 7):
            b = self.u8()
            result |= (b & 0x7F) << shift
            if not (b & 0x80):
                return result
        raise ConversionError("unterminated varint in " + what)


def inflate_exact(frame, expected_len, what):
    if len(frame) == 0:
        raise ConversionError(what + " frame is empty")
    decompressor = zlib.decompressobj()
    try:
        out = decompressor.decompress(frame, expected_len + 1)
    except zlib.error as exc:
        raise ConversionError(what + " zlib stream is corrupt: " + str(exc))
    if not decompressor.eof:
        raise ConversionError(what + " zlib stream is incomplete or exceeds its declared length")
    if decompressor.unused_data:
        raise ConversionError(what + " zlib stream has trailing garbage")
    if len(out) != expected_len:
        raise ConversionError(what + " decompressed to %d bytes, header declared %d" % (len(out), expected_len))
    return out


class Sremap:
    """Parsed .sremap package: manifest JSON plus the sparse block payload."""

    def __init__(self, manifest, size, palette, sections, block_entities, sha256_hex, flags):
        self.manifest = manifest
        self.manifest_raw = None  # bytes, set by parse
        self.size = size
        self.palette = palette
        self.sections = sections  # list of (sx, sy, sz, indices4096)
        self.block_entities = block_entities  # list of (lx, ly, lz, nbt_bytes)
        self.sha256 = sha256_hex
        self.flags = flags

    @staticmethod
    def parse(data):
        if len(data) < 48:
            raise ConversionError("file too small to be a .sremap package")
        reader = SremapReader(data)
        magic = struct.unpack(">I", reader.take(4, "magic"))[0]
        if magic != SREM_MAGIC:
            raise ConversionError("bad magic: not a .sremap file")
        version = reader.u16()
        if version != SREM_FORMAT_VERSION:
            raise ConversionError("unsupported .sremap format version %d (this converter reads %d)"
                                  % (version, SREM_FORMAT_VERSION))
        flags = reader.u16()
        embedded_hash = reader.take(32, "sha-256")

        manifest_raw_len = reader.i32()
        manifest_comp_len = reader.i32()
        if not (0 < manifest_raw_len <= SREM_MAX_MANIFEST_BYTES) or not (0 < manifest_comp_len <= SREM_MAX_MANIFEST_BYTES):
            raise ConversionError("invalid manifest frame lengths (%d/%d)" % (manifest_raw_len, manifest_comp_len))
        manifest_frame = reader.take(manifest_comp_len, "manifest frame")
        manifest_raw = inflate_exact(manifest_frame, manifest_raw_len, "manifest")
        try:
            manifest = json.loads(manifest_raw.decode("utf-8"))
        except (ValueError, UnicodeDecodeError) as exc:
            raise ConversionError("manifest is not valid UTF-8 JSON: " + str(exc))

        sections = []
        block_entities = []
        palette = []
        size = (0, 0, 0)
        blocks_compressed = b""
        if flags & SREM_FLAG_HAS_BLOCKS:
            blocks_raw_len = reader.i32()
            blocks_comp_len = reader.i32()
            if not (0 <= blocks_raw_len <= SREM_MAX_BLOCKS_BYTES) or not (0 < blocks_comp_len <= SREM_MAX_BLOCKS_BYTES):
                raise ConversionError("invalid block frame lengths (%d/%d)" % (blocks_raw_len, blocks_comp_len))
            blocks_compressed = reader.take(blocks_comp_len, "block frame")
            blocks_raw = inflate_exact(blocks_compressed, blocks_raw_len, "block volume")
            size, palette, sections, block_entities = parse_block_payload(blocks_raw)

        actual = hashlib.sha256(manifest_frame + blocks_compressed).digest()
        if actual != embedded_hash:
            raise ConversionError("SHA-256 mismatch: the package is corrupt or truncated")
        if reader.pos != len(data):
            raise ConversionError("%d trailing bytes after the block frame" % (len(data) - reader.pos))

        out = Sremap(manifest, size, palette, sections, block_entities, binascii.hexlify(embedded_hash).decode(), flags)
        out.manifest_raw = manifest_raw
        return out


def parse_block_payload(raw):
    reader = SremapReader(raw)
    size_x = reader.i32()
    size_y = reader.i32()
    size_z = reader.i32()
    if min(size_x, size_y, size_z) < 0:
        raise ConversionError("negative map dimensions")
    if (size_x or size_y or size_z) and size_x * size_y * size_z > SREM_MAX_BLOCKS_BYTES:
        raise ConversionError("implausible map volume %dx%dx%d" % (size_x, size_y, size_z))

    palette_size = reader.i32()
    if not (1 <= palette_size <= SREM_MAX_PALETTE_SIZE):
        raise ConversionError("invalid palette size %d" % palette_size)
    palette = [reader.utf() for _ in range(palette_size)]
    for spec in palette:
        if not spec or spec.count("[") > 1 or " " in spec:
            raise ConversionError("palette entry is not a normalized block state: %r" % spec)

    section_count = reader.i32()
    if not (0 <= section_count <= SREM_MAX_SECTIONS):
        raise ConversionError("invalid section count %d" % section_count)
    max_sections = ((size_x + 15) // 16) * ((size_y + 15) // 16) * ((size_z + 15) // 16)
    if section_count > max_sections:
        raise ConversionError("section count %d exceeds the %d sections the volume can hold"
                              % (section_count, max_sections))

    sections = []
    seen = set()
    for index in range(section_count):
        sx = reader.i16()
        sy = reader.i16()
        sz = reader.i16()
        if not (0 <= sx * 16 < size_x and 0 <= sy * 16 < size_y and 0 <= sz * 16 < size_z):
            raise ConversionError("section %d coordinate (%d,%d,%d) leaves the volume" % (index, sx, sy, sz))
        if (sx, sy, sz) in seen:
            raise ConversionError("duplicate section (%d,%d,%d)" % (sx, sy, sz))
        seen.add((sx, sy, sz))
        mode = reader.u8()
        if mode == 0:  # uniform
            idx = reader.varint("uniform palette index")
            if idx >= palette_size:
                raise ConversionError("uniform palette index out of bounds")
            sections.append((sx, sy, sz, [idx] * SECTION_VOLUME))
        elif mode == 1:  # RLE
            run_count = reader.varint("rle run count")
            indices = []
            total = 0
            for _ in range(run_count):
                value = reader.varint("rle value")
                length = reader.varint("rle length")
                if value >= palette_size or length <= 0 or total + length > SECTION_VOLUME:
                    raise ConversionError("corrupt RLE section data at section (%d,%d,%d)" % (sx, sy, sz))
                indices.extend([value] * length)
                total += length
            if total != SECTION_VOLUME:
                raise ConversionError("incomplete RLE section (%d/%d) at (%d,%d,%d)" % (total, SECTION_VOLUME, sx, sy, sz))
            sections.append((sx, sy, sz, indices))
        elif mode == 2:  # bit-packed continuous stream across longs
            bits = reader.u8()
            if not (1 <= bits <= 24):
                raise ConversionError("invalid bits-per-entry %d" % bits)
            long_count = reader.i32()
            expected = (SECTION_VOLUME * bits + 63) // 64
            if long_count != expected:
                raise ConversionError("bit-packed long count mismatch %d != %d" % (long_count, expected))
            packed = struct.unpack(">%dq" % long_count, reader.take(8 * long_count, "bit-packed data"))
            indices = unpack_continuous(packed, bits, SECTION_VOLUME)
            for value in indices:
                if value >= palette_size:
                    raise ConversionError("bit-packed palette index out of bounds")
            sections.append((sx, sy, sz, indices))
        else:
            raise ConversionError("unknown section encoding mode %d" % mode)

    be_count = reader.i32()
    if not (0 <= be_count <= SREM_MAX_BLOCK_ENTITIES):
        raise ConversionError("invalid block entity count %d" % be_count)
    block_entities = []
    for _ in range(be_count):
        lx = reader.i32()
        ly = reader.i32()
        lz = reader.i32()
        nbt_len = reader.i32()
        if not (0 < nbt_len <= SREM_MAX_BE_NBT_BYTES):
            raise ConversionError("invalid block entity NBT length %d" % nbt_len)
        nbt = reader.take(nbt_len, "block entity NBT")
        if not (0 <= lx < size_x and 0 <= ly < size_y and 0 <= lz < size_z):
            raise ConversionError("block entity at (%d,%d,%d) leaves the volume" % (lx, ly, lz))
        block_entities.append((lx, ly, lz, nbt))
    if reader.pos != len(raw):
        raise ConversionError("%d trailing bytes in the block payload" % (len(raw) - reader.pos))
    return (size_x, size_y, size_z), palette, sections, block_entities


def unpack_continuous(packed, bits, count):
    """Decode the sremap bit-packed mode: a continuous MSB-first bitstream where
    values may straddle long boundaries (unlike vanilla paletted storage)."""
    out = []
    mask = (1 << bits) - 1
    bit_pos = 0
    total_bits = len(packed) * 64
    for _ in range(count):
        if bit_pos + bits > total_bits:
            raise ConversionError("bit-packed stream underrun")
        word = bit_pos >> 6
        offset = bit_pos & 63
        value = (packed[word] >> (64 - bits - offset)) & mask if offset + bits <= 64 else 0
        if offset + bits > 64:
            # straddles into the next word
            first = 64 - offset
            high = packed[word] & ((1 << first) - 1)
            low = packed[word + 1] >> (64 - (bits - first))
            value = ((high << (bits - first)) | low) & mask
        out.append(value)
        bit_pos += bits
    return out


# ---------------------------------------------------------------------------
# Vanilla paletted storage packing (entries never straddle longs)
# ---------------------------------------------------------------------------

def pack_vanilla(indices, bits):
    per_long = 64 // bits
    longs = (len(indices) + per_long - 1) // per_long
    out = []
    mask = (1 << bits) - 1
    acc = 0
    slot = 0
    for value in indices:
        if slot == per_long:
            out.append(acc)
            acc = 0
            slot = 0
        acc |= (value & mask) << (slot * bits)
        slot += 1
    if slot or not out:
        out.append(acc)
    while len(out) < longs:
        out.append(0)
    return out


# ---------------------------------------------------------------------------
# Block state spec handling
# ---------------------------------------------------------------------------

def parse_state_spec(spec):
    """'minecraft:grass_block[snowy=false]' -> ('minecraft:grass_block', {'snowy': 'false'})"""
    if "[" not in spec:
        return spec, None
    name, rest = spec.split("[", 1)
    if not rest.endswith("]"):
        raise ConversionError("malformed block state spec %r" % spec)
    props = {}
    body = rest[:-1]
    if body:
        for pair in body.split(","):
            if "=" not in pair:
                raise ConversionError("malformed block state property in %r" % spec)
            key, value = pair.split("=", 1)
            props[key] = value
    return name, props


def state_spec_to_nbt(spec):
    name, props = parse_state_spec(spec)
    entry = {"Name": name}
    if props:
        entry["Properties"] = {k: v for k, v in sorted(props.items())}
    return entry


# ---------------------------------------------------------------------------
# Chunk synthesis (Minecraft 1.21.1, DataVersion 3955)
# ---------------------------------------------------------------------------

CHUNK_MIN_SECTION_Y = -4   # overworld min y -64
CHUNK_SECTION_COUNT = 24   # overworld height 384
MIN_BUILD_HEIGHT = -64     # overworld bottom; heightmap values are stored biased against it

# non-air leaves set for MOTION_BLOCKING_NO_LEAVES approximation
def _is_leaf(spec):
    return spec.split("[")[0].endswith("_leaves")


def _is_liquid(spec):
    name = spec.split("[")[0]
    return name in ("minecraft:water", "minecraft:lava", "minecraft:bubble_column")


def build_chunks(srem):
    """Assemble 1.21.1 chunk NBT bytes keyed by (cx, cz). Returns dict and statistics."""
    size_x, size_y, size_z = srem.size
    palette = srem.palette

    # group sections per chunk column; sremap section grid == chunk/section grid at anchor origin
    columns = {}
    for sx, sy, sz, indices in srem.sections:
        columns.setdefault((sx, sz), {})[sy] = indices

    # block entities per chunk
    be_per_chunk = {}
    for lx, ly, lz, nbt in srem.block_entities:
        be_per_chunk.setdefault((lx >> 4, lz >> 4), []).append((lx, ly, lz, nbt))

    chunks = {}
    stats = {
        "columns": 0,
        "sections_written": 0,
        "heightmap_approximation": True,
    }
    for (cx, cz), section_map in sorted(columns.items()):
        sections_out = []
        heightmaps = {
            "WORLD_SURFACE": [0] * 256,
            "MOTION_BLOCKING": [0] * 256,
            "MOTION_BLOCKING_NO_LEAVES": [0] * 256,
            "OCEAN_FLOOR": [0] * 256,
        }
        for sy in sorted(section_map):
            indices = section_map[sy]
            # per-section palette remap
            remap = {}
            section_palette = []
            ordered = []
            for idx in indices:
                if idx not in remap:
                    remap[idx] = len(section_palette)
                    section_palette.append(idx)
                ordered.append(remap[idx])
            non_air = any(i != 0 for i in section_palette)
            if not non_air:
                continue  # all-air sections are omitted like in native captures of untouched space
            pal_nbt = [state_spec_to_nbt(palette[i]) for i in section_palette]
            block_states = {"palette": pal_nbt}
            if len(pal_nbt) > 1:
                bits = max(4, (len(pal_nbt) - 1).bit_length())
                block_states["data"] = LongArray(pack_vanilla(ordered, bits))
            # The volume is anchored at world y=0, so sremap section sy already IS the world
            # section index (world y = sy*16). It must not be offset by the chunk's own yPos.
            section_y = sy
            sections_out.append({
                "Y": Byte(section_y),
                "block_states": block_states,
                "biomes": {"palette": ["minecraft:plains"]},
            })
            stats["sections_written"] += 1

            # heightmaps: highest non-air y + 1 as stored heightmap values. Vanilla stores
            # them biased by the dimension's minimum build height: the serialized 9-bit value
            # is (world y + 1 - minY), i.e. a column whose top is world y=3 stores 3+1+64=68
            # in the overworld. Confirmed by native GameTest (expected 3, actual -61 when the
            # bias was missing). Entries pack 9 bits, never straddle longs, index = x | (z << 4).
            base_y = sy * 16
            for ry in range(16):
                row = ry << 8
                for rz in range(16):
                    for rx in range(16):
                        idx = section_palette[ordered[row | (rz << 4) | rx]]
                        if idx == 0:
                            continue
                        spec = palette[idx]
                        xz = rx | (rz << 4)
                        y_stored = base_y + ry + 1 - MIN_BUILD_HEIGHT
                        if y_stored > heightmaps["WORLD_SURFACE"][xz]:
                            heightmaps["WORLD_SURFACE"][xz] = y_stored
                        if y_stored > heightmaps["MOTION_BLOCKING"][xz]:
                            heightmaps["MOTION_BLOCKING"][xz] = y_stored
                        if not _is_leaf(spec) and y_stored > heightmaps["MOTION_BLOCKING_NO_LEAVES"][xz]:
                            heightmaps["MOTION_BLOCKING_NO_LEAVES"][xz] = y_stored
                        if not _is_liquid(spec) and y_stored > heightmaps["OCEAN_FLOOR"][xz]:
                            heightmaps["OCEAN_FLOOR"][xz] = y_stored

        if not sections_out and (cx, cz) not in be_per_chunk:
            continue

        hm_nbt = {}
        for key, values in heightmaps.items():
            hm_nbt[key] = LongArray(pack_vanilla(values, 9))

        block_entities_out = []
        for lx, ly, lz, nbt_bytes in be_per_chunk.get((cx, cz), []):
            try:
                compound = nbt_decode(nbt_bytes)
            except ConversionError as exc:
                raise ConversionError("block entity at (%d,%d,%d) carries unreadable NBT: %s" % (lx, ly, lz, exc))
            if "x" in compound or "y" in compound or "z" in compound:
                raise ConversionError("block entity at (%d,%d,%d) still carries absolute coordinates" % (lx, ly, lz))
            compound["x"] = lx
            compound["y"] = ly
            compound["z"] = lz
            block_entities_out.append(compound)

        chunk = {
            "DataVersion": GAME_DATA_VERSION,
            "xPos": cx,
            "yPos": CHUNK_MIN_SECTION_Y,
            "zPos": cz,
            "Status": "minecraft:full",
            "LastUpdate": Long(0),
            "InhabitedTime": Long(0),
            # The source format carries no lighting data, so the chunk must not claim its light
            # is computed: isLightOn stays 0 and the lighting engine initializes on first load.
            # Writing 1 here without light arrays would freeze every block in darkness.
            "isLightOn": False,
            "sections": sections_out,
            "block_entities": block_entities_out,
            "block_ticks": [],
            "fluid_ticks": [],
            "PostProcessing": [],
            "structures": {"References": {}, "starts": {}},
            "Heightmaps": hm_nbt,
        }
        chunks[(cx, cz)] = nbt_encode(chunk)
        stats["columns"] += 1
    return chunks, stats


# ---------------------------------------------------------------------------
# metadata.nbt synthesis
# ---------------------------------------------------------------------------

def json_to_nbt(value):
    if isinstance(value, bool):
        return int(value)
    if isinstance(value, int):
        if not -(1 << 63) <= value < 1 << 63:
            raise ConversionError("integer outside the NBT long range")
        return value if -(1 << 31) <= value < 1 << 31 else Long(value)
    if isinstance(value, float):
        return value
    if isinstance(value, str):
        return value
    if isinstance(value, list):
        return [json_to_nbt(v) for v in value]
    if isinstance(value, dict):
        return {str(k): json_to_nbt(v) for k, v in value.items()}
    if value is None:
        return ""
    raise ConversionError("cannot carry JSON value %r into NBT" % (value,))


def build_metadata(srem, map_id, notes):
    manifest = srem.manifest
    vote = manifest.get("vote") or {}
    settings = manifest.get("settings") or {}
    size_x, size_y, size_z = srem.size

    def box(key):
        b = manifest.get(key) or {}
        return (float(b.get("minX", 0.0)), float(b.get("minY", 0.0)), float(b.get("minZ", 0.0)),
                float(b.get("maxX", 0.0)), float(b.get("maxY", 0.0)), float(b.get("maxZ", 0.0)))

    # --- MapVariables ---
    variables = {}
    pa_min_x, pa_min_y, pa_min_z, pa_max_x, pa_max_y, pa_max_z = box("playArea")
    offset = manifest.get("playAreaOffset") or {}
    ox, oy, oz = float(offset.get("x", 0.0)), float(offset.get("y", 0.0)), float(offset.get("z", 0.0))
    if (ox, oy, oz) != (0.0, 0.0, 0.0):
        pa_min_x += ox; pa_max_x += ox
        pa_min_y += oy; pa_max_y += oy
        pa_min_z += oz; pa_max_z += oz
        notes.append(("defaulted", "playArea",
                      "playAreaOffset (%g,%g,%g) was applied to the play area bounds" % (ox, oy, oz)))
    variables["playAreaMinX"] = pa_min_x
    variables["playAreaMinY"] = pa_min_y
    variables["playAreaMinZ"] = pa_min_z
    variables["playAreaMaxX"] = pa_max_x
    variables["playAreaMaxY"] = pa_max_y
    variables["playAreaMaxZ"] = pa_max_z

    spec_spawn = manifest.get("spectatorSpawnPos") or {}
    for prefix, pos in (("spectatorSpawnPos", spec_spawn),):
        variables[prefix + "X"] = float(pos.get("x", 0.0))
        variables[prefix + "Y"] = float(pos.get("y", 0.0))
        variables[prefix + "Z"] = float(pos.get("z", 0.0))
        variables[prefix + "Yaw"] = Float(float(pos.get("yaw", 0.0)))
        variables[prefix + "Pitch"] = Float(float(pos.get("pitch", 0.0)))

    # --- MapConfiguration ---
    rooms = []
    room_positions = manifest.get("roomPositions") or {}
    try:
        ordered_rooms = sorted(room_positions.items(), key=lambda kv: int(kv[0]))
    except (TypeError, ValueError):
        ordered_rooms = sorted(room_positions.items(), key=lambda kv: str(kv[0]))
    max_count = int(vote.get("maxCount", 0) or 0)
    for index, (_key, pos) in enumerate(ordered_rooms):
        spawn = {
            "x": float(pos.get("x", 0.0)),
            "y": float(pos.get("y", 0.0)),
            "z": float(pos.get("z", 0.0)),
            "yaw": Float(0.0),
            "pitch": Float(0.0),
        }
        room = {
            "name": "Room %s" % str(_key),
            "spawn_points": [spawn],
            # The source format carries no per-room capacity. Writing the target's explicit
            # unconfigured value 0 keeps the import in the closed-for-voting pending-setup
            # state (MapEditValidation reports room_no_capacity); splitting vote.maxCount
            # across rooms would fabricate a playable configuration the author never made.
            "max_players": 0,
        }
        rooms.append(room)
    if rooms:
        notes.append(("unconfigured", "rooms",
                      "room max_players is 0 (explicit pending-setup value): the source format stores neither"
                      " capacity nor orientation; spawn yaw/pitch are 0 and names are generated."
                      " vote.minCount/maxCount (%s/%s) are preserved under SparkDLCImport.vote for the"
                      " administrator's real capacity assignment"
                      % (vote.get("minCount"), vote.get("maxCount"))))

    configuration = {"rooms": rooms}

    # The source scene system has no counterpart subtree in wathe; the SparkDLC custom
    # environment subtree expresses exactly what the source states. An unconfigured scene
    # (empty id, NONE scroll) is static terrain — without an explicit motion='static' the
    # INHERIT fallback would fold the map into the classic moving-train exterior.
    scene_configured = bool(manifest.get("sceneAreaConfigured"))
    scene_scroll = manifest.get("sceneScroll") or "NONE"
    snow_enabled = bool(settings.get("snowEnabled"))
    environment = {}
    if not scene_configured and scene_scroll == "NONE":
        environment["motion"] = "static"
        notes.append(("mapped", "sparkdlc_environment.motion",
                      "source scene is unconfigured (sceneId empty, sceneAreaConfigured=false,"
                      " sceneScroll=NONE): motion='static' written so the terrain never inherits"
                      " the moving-train exterior"))
    elif scene_scroll == "NONE":
        environment["motion"] = "static"
        notes.append(("mapped", "sparkdlc_environment.motion",
                      "sceneScroll=NONE: motion='static'; the configured sceneArea itself is preserved"
                      " verbatim under SparkDLCImport but not wired (no target counterpart)"))
    else:
        notes.append(("unmapped", "sparkdlc_environment.motion",
                      "sceneScroll=%r has no target counterpart; the scene configuration is preserved"
                      " verbatim under SparkDLCImport and motion is left unset" % scene_scroll))
    environment["snow"] = "on" if snow_enabled else "off"
    notes.append(("mapped", "sparkdlc_environment.snow",
                  "source snowEnabled=%s mapped to snow='%s'" % (snow_enabled, environment["snow"])))
    configuration["sparkdlc_environment"] = environment

    fog_end = settings.get("fogEnd")
    if settings.get("fogEnabled") and isinstance(fog_end, (int, float)) and fog_end > 0:
        configuration["fog"] = {
            "start": Float(32.0),
            "end_moving": Float(float(fog_end)),
            "end_stationary": Float(float(fog_end)),
        }
        notes.append(("defaulted", "fog",
                      "fog start 32.0 and night_color use target defaults; source fogEnd %g mapped to both end_moving/end_stationary"
                      % float(fog_end)))

    # --- MapDefinition ---
    definition = {}
    display_name = vote.get("displayName") or ""
    description = vote.get("description") or ""
    min_count = int(vote.get("minCount", 0) or 0)
    if display_name:
        definition["DisplayName"] = display_name
    if description:
        definition["Description"] = description
    definition["MapId"] = map_id
    definition["DimensionId"] = map_id
    if min_count >= 1 and max_count >= min_count:
        definition["MinPlayers"] = min_count
        definition["MaxPlayers"] = max_count

    # --- spawnPos fallback: first room spawn (inside the play area) ---
    if rooms:
        first = rooms[0]["spawn_points"][0]
        variables["spawnPosX"] = first["x"]
        variables["spawnPosY"] = first["y"]
        variables["spawnPosZ"] = first["z"]
        variables["spawnPosYaw"] = first["yaw"]
        variables["spawnPosPitch"] = first["pitch"]
        notes.append(("defaulted", "spawnPos",
                      "spawnPos falls back to the first room position; the source format has no global spawn"))

    # --- Properties: inert vanilla scaffolding so LevelProperties decodes ---
    time_of_day = settings.get("time")
    day_time = int(time_of_day) if isinstance(time_of_day, (int, float)) else 18000
    weather = settings.get("weather")
    raining = 1 if weather in ("rain", "thunder") else 0
    thundering = 1 if weather == "thunder" else 0
    spawn_block_x = int(variables.get("spawnPosX", 0.0))
    spawn_block_y = int(variables.get("spawnPosY", 64.0))
    spawn_block_z = int(variables.get("spawnPosZ", 0.0))
    properties = {
        "DataVersion": GAME_DATA_VERSION,
        "version": 19133,
        "Version": {"Id": GAME_DATA_VERSION, "Name": "1.21.1", "Series": "main", "Snapshot": 0},
        "LevelName": display_name or map_id,
        "GameType": 2,
        "Difficulty": 0,
        "DifficultyLocked": 0,
        "allowCommands": 1,
        "hardcore": 0,
        "initialized": 1,
        "WasModded": 1,
        "Time": Long(0),
        "DayTime": Long(day_time),
        "clearWeatherTime": 0,
        "rainTime": 0,
        "thunderTime": 0,
        "raining": raining,
        "thundering": thundering,
        "SpawnX": spawn_block_x,
        "SpawnY": spawn_block_y,
        "SpawnZ": spawn_block_z,
        "SpawnAngle": Float(0.0),
        "GameRules": {},
        "BorderCenterX": 0.0,
        "BorderCenterZ": 0.0,
        "BorderSize": 59999968.0,
        "BorderSafeZone": 5.0,
        "BorderDamagePerBlock": 0.2,
        "BorderWarningBlocks": 5.0,
        "BorderWarningTime": 15.0,
        "BorderSizeLerpTarget": 59999968.0,
        "BorderSizeLerpTime": Long(0),
        "DataPacks": {"Enabled": ["vanilla"], "Disabled": []},
        "CustomBossEvents": {},
        "ScheduledEvents": [],
        "DragonFight": {"NeedsStateScanning": 1},
        "WanderingTraderSpawnChance": 75,
        "WanderingTraderSpawnDelay": 15600,
        "WorldGenSettings": {
            "bonus_chest": 0,
            "generate_features": 0,
            "seed": Long(0),
        },
    }
    notes.append(("defaulted", "Properties",
                  "level properties are inert scaffolding (adventure/peaceful, vanilla borders, empty game rules);"
                  " weather/time come from source settings (DayTime=%d, raining=%d)" % (day_time, raining)))

    dimension_options = {
        "type": "minecraft:overworld",
        "generator": {
            "type": "minecraft:flat",
            "settings": {
                "biome": "minecraft:plains",
                "layers": [],
                "features": 0,
                "lakes": 0,
                "structure_overrides": ["minecraft:strongholds", "minecraft:mineshafts"],
            },
        },
    }

    import_info = {
        "converter": "sremap2sparkmap/" + CONVERTER_VERSION,
        "sourceFileName": srem.manifest.get("id", ""),
        "sourceSha256": srem.sha256,
        "coordinateSpace": manifest.get("coordinateSpace", "LOCAL"),
        "defaultOrigin": json_to_nbt(manifest.get("defaultOrigin") or {}),
        "blockSize": json_to_nbt(manifest.get("blockSize") or {}),
        "vote": json_to_nbt(vote),
        "resetPasteArea": json_to_nbt(manifest.get("resetPasteArea") or {}),
        "resetTemplateArea": json_to_nbt(manifest.get("resetTemplateArea") or {}),
        "sceneAreaConfigured": int(bool(manifest.get("sceneAreaConfigured"))),
        "sceneArea": json_to_nbt(manifest.get("sceneArea") or {}),
        "sceneId": manifest.get("sceneId", ""),
        "sceneScroll": manifest.get("sceneScroll", "NONE"),
        "sceneDisplayOffset": json_to_nbt(manifest.get("sceneDisplayOffset") or {}),
        "sceneAssetHash": manifest.get("sceneAssetHash", ""),
        "sceneAssetRemoteUrl": manifest.get("sceneAssetRemoteUrl", ""),
        "sceneAssetTrusted": int(bool(manifest.get("sceneAssetTrusted", True))),
        "updatedAtEpochMs": Long(int(manifest.get("updatedAtEpochMs", 0) or 0)),
        "author": manifest.get("author", ""),
    }
    # raw point lists: kept verbatim for later tooling
    raw_points = {
        "resetPoints": json_to_nbt(manifest.get("resetPoints") or []),
        "taskPoints": json_to_nbt(manifest.get("taskPoints") or []),
        "waypoints": json_to_nbt(manifest.get("waypoints") or []),
        "gameModes": json_to_nbt(manifest.get("gameModes") or []),
        "sabotageMinigameIds": json_to_nbt(sorted(manifest.get("sabotageMinigameIds") or [])),
        "settings": json_to_nbt(settings),
        "meetingPosition": json_to_nbt((settings.get("meetingPosition")) or {}),
    }
    # MapTaskConfiguration treats an absent list as defaults, an empty list as no games.
    if manifest.get("availableMinigameIds") is not None:
        raw_points["availableMinigameIds"] = json_to_nbt(sorted(manifest["availableMinigameIds"]))
    import_info["sourceData"] = raw_points

    metadata = {
        "MapId": map_id,
        "DataVersion": GAME_DATA_VERSION,
        "TemplateSchema": 2,
        "Seed": Long(0),
        "DimensionOptions": dimension_options,
        "MapConfiguration": configuration,
        "MapDefinition": definition,
        "Properties": properties,
        "MapVariables": variables,
        "MapEnhancements": {},
        "GameSettings": {},
        "AssetPaths": {},
        "SparkDLCImport": import_info,
    }
    return metadata


# ---------------------------------------------------------------------------
# spkm v2 container writer + reader (verification)
# ---------------------------------------------------------------------------

def write_varint(buf, value):
    v = value
    while True:
        bits = v & 0x7F
        v >>= 7
        if v == 0:
            buf.write(bytes([bits]))
            return
        buf.write(bytes([bits | 0x80]))


def crc32(data):
    return zlib.crc32(data) & 0xFFFFFFFF


def encode_container(map_id, entries):
    """entries: list of (name, bytes). Returns the complete container bytes."""
    if len(entries) > SPKM_MAX_ENTRIES:
        raise ConversionError("too many entries: %d" % len(entries))
    for name, payload in entries:
        if len(payload) > SPKM_MAX_ENTRY_BYTES:
            raise ConversionError("entry %s exceeds the 1 GiB entry limit" % name)

    payload_out = io.BytesIO()
    payload_out.write(b"\x00" * SPKM_HEADER_BYTES)
    block_sizes = []
    entry_stats = []  # (uncLen, crc)
    block_plain = io.BytesIO()
    fallback_used = False

    def flush_block():
        nonlocal fallback_used
        data = block_plain.getvalue()
        if not data:
            return
        frame, fb = zstd_compress(data, SPKM_ZSTD_LEVEL)
        fallback_used = fallback_used or fb
        payload_out.write(frame)
        block_sizes.append((len(frame), len(data)))
        block_plain.seek(0)
        block_plain.truncate(0)

    for name, payload in entries:
        length = len(payload)
        if 0 < length < SPKM_BLOCK_TARGET and block_plain.tell() + length > SPKM_BLOCK_TARGET:
            flush_block()
        pos = 0
        while pos < length or (length == 0 and pos == 0):
            piece = min(length - pos, SPKM_BLOCK_TARGET - block_plain.tell())
            if piece <= 0:
                flush_block()
                if length == 0:
                    break
                continue
            block_plain.write(payload[pos:pos + piece])
            pos += piece
            if block_plain.tell() == SPKM_BLOCK_TARGET:
                flush_block()
            if length == 0:
                break
        entry_stats.append((length, crc32(payload)))
    flush_block()

    # dense index body
    body = io.BytesIO()
    encoded_id = map_id.encode("utf-8")
    write_varint(body, len(encoded_id))
    body.write(encoded_id)
    write_varint(body, 0)  # empty source revision
    write_varint(body, len(block_sizes))
    for comp, unc in block_sizes:
        write_varint(body, comp)
        write_varint(body, unc)
    write_varint(body, len(entries))
    previous = b""
    for (name, payload), (length, crc) in zip(entries, entry_stats):
        encoded = name.encode("utf-8")
        prefix = 0
        limit = min(len(previous), len(encoded))
        while prefix < limit and previous[prefix] == encoded[prefix]:
            prefix += 1
        write_varint(body, prefix)
        write_varint(body, len(encoded) - prefix)
        body.write(encoded[prefix:])
        write_varint(body, length)
        body.write(struct.pack("<I", crc))
        previous = encoded
    body_bytes = body.getvalue()
    index_plain = hashlib.sha256(body_bytes).digest() + body_bytes
    index_frame, fb = zstd_compress(index_plain, SPKM_ZSTD_LEVEL)
    fallback_used = fallback_used or fb

    index_offset = payload_out.tell()
    payload_out.write(index_frame)

    # backfill header (little-endian)
    out = io.BytesIO(payload_out.getvalue())
    header = io.BytesIO()
    header.write(SPKM_MAGIC)
    header.write(bytes([SPKM_VERSION, 0]))
    header.write(struct.pack("<H", SPKM_HEADER_BYTES))
    header.write(struct.pack("<q", index_offset))
    header.write(struct.pack("<q", len(index_frame)))
    header.write(struct.pack("<q", len(index_plain)))
    header.write(struct.pack("<i", len(block_sizes)))
    header.write(struct.pack("<i", len(entries)))
    header_bytes = header.getvalue()
    if len(header_bytes) != SPKM_HEADER_BYTES - 2:
        # account: magic4 + version2 + hdrlen2 = 8, then 8+8+8+4+4 = 32 -> total 40? pad to 48
        pass
    header_bytes = header_bytes.ljust(SPKM_HEADER_BYTES, b"\x00")
    final = bytearray(out.getvalue())
    final[:SPKM_HEADER_BYTES] = header_bytes

    whole_hash = hashlib.sha256(bytes(final)).digest()
    final.extend(whole_hash)
    return bytes(final), fallback_used


class SparkmapReader:
    """Strict-enough re-implementation of the v2 reader for round-trip verification."""

    def __init__(self, data):
        self.data = data
        if len(data) < SPKM_HEADER_BYTES + 32:
            raise ConversionError("container too small")
        if data[:4] != SPKM_MAGIC or data[4] != SPKM_VERSION:
            raise ConversionError("bad container magic/version")
        header = struct.unpack_from("<H qqq ii", data, 6)
        (self.header_len, self.index_offset, self.index_comp, self.index_unc,
         self.block_count, self.entry_count) = header
        plain = zstd_decompress(data[self.index_offset:self.index_offset + self.index_comp])
        if len(plain) != self.index_unc:
            raise ConversionError("index length mismatch")
        if hashlib.sha256(plain[32:]).digest() != plain[:32]:
            raise ConversionError("index body hash mismatch")
        self._parse_index(memoryview(plain)[32:])
        # trailing whole-file hash
        if hashlib.sha256(data[:-32]).digest() != data[-32:]:
            raise ConversionError("whole-file SHA-256 mismatch")

    def _parse_index(self, body):
        pos = 0

        def varint():
            nonlocal pos
            result = 0
            shift = 0
            while True:
                b = body[pos]
                pos += 1
                result |= (b & 0x7F) << shift
                if not (b & 0x80):
                    return result
                shift += 7
                if shift > 35:
                    raise ConversionError("index varint overflow")

        def take(n):
            nonlocal pos
            out = bytes(body[pos:pos + n])
            pos += n
            return out

        id_len = varint()
        self.map_id = take(id_len).decode()
        rev_len = varint()
        self.source_revision = take(rev_len).decode()
        nblocks = varint()
        self.blocks = [(varint(), varint()) for _ in range(nblocks)]
        nentries = varint()
        self.entries = []
        previous = b""
        for _ in range(nentries):
            prefix = varint()
            rest_len = varint()
            name = previous[:prefix] + take(rest_len)
            length = varint()
            crc = struct.unpack("<I", take(4))[0]
            self.entries.append((name.decode(), length, crc))
            previous = name
        if pos != len(body):
            raise ConversionError("index has %d trailing bytes" % (len(body) - pos))




def verify_container_roundtrip(container, expected_entries):
    """Full independent re-read: structure, hashes, CRC-32, exact entry bytes."""
    reader = SparkmapReader(container)
    # replay placement exactly like the encoder to locate entries
    comp_offsets = []
    off = SPKM_HEADER_BYTES
    for comp, unc in reader.blocks:
        comp_offsets.append(off)
        off += comp

    decoded_cache = {}

    def block_bytes(b):
        if b not in decoded_cache:
            comp, unc = reader.blocks[b]
            raw = zstd_decompress(reader.data[comp_offsets[b]:comp_offsets[b] + comp])
            if len(raw) != unc:
                raise ConversionError("block %d length mismatch" % b)
            decoded_cache[b] = raw
        return decoded_cache[b]

    block_index = 0
    block_fill = 0
    reconstructed = {}
    for name, length, crc in reader.entries:
        if 0 < length < SPKM_BLOCK_TARGET and block_fill + length > SPKM_BLOCK_TARGET:
            block_index += 1
            block_fill = 0
        parts = []
        remaining = length
        b = block_index
        offset = block_fill
        while remaining > 0:
            raw = block_bytes(b)
            take = min(len(raw) - offset, remaining)
            if take <= 0:
                raise ConversionError("entry %s overruns block geometry" % name)
            parts.append(raw[offset:offset + take])
            remaining -= take
            block_fill += take
            if block_fill == SPKM_BLOCK_TARGET:
                block_index += 1
                block_fill = 0
            b = block_index
            offset = block_fill
        payload = b"".join(parts)
        if len(payload) != length:
            raise ConversionError("entry %s length mismatch on re-read" % name)
        if crc32(payload) != crc:
            raise ConversionError("entry %s CRC mismatch on re-read" % name)
        reconstructed[name] = payload
    expected = dict(expected_entries)
    if set(reconstructed) != set(expected):
        missing = set(expected) - set(reconstructed)
        extra = set(reconstructed) - set(expected)
        raise ConversionError("entry set mismatch (missing %d, extra %d)" % (len(missing), len(extra)))
    mismatches = [n for n in expected if expected[n] != reconstructed[n]]
    if mismatches:
        raise ConversionError("entry %s content mismatch on re-read" % mismatches[0])
    return reader


# ---------------------------------------------------------------------------
# Conversion driver
# ---------------------------------------------------------------------------

def derive_map_id(path, manifest):
    raw = os.path.basename(path)
    if raw.lower().endswith(".sremap"):
        raw = raw[:-len(".sremap")]
    # Minecraft identifiers use ASCII. Preserve readable names, disambiguating
    # non-ASCII and overlong stems even when all of their letters are removed.
    leaf = "".join(c if c.isascii() and (c.isalnum() or c in "_-") else "_" for c in raw.lower())
    if not raw.isascii() or len(leaf) > 180:
        digest = hashlib.sha256(raw.encode("utf-8")).hexdigest()[:12]
        leaf = (leaf[:167].strip("_") or "converted") + "_" + digest
    return "sparkdlc:" + (leaf or "converted")


def convert_file(input_path, output_dir=None, report=True):
    with open(input_path, "rb") as handle:
        data = handle.read()
    input_sha = hashlib.sha256(data).hexdigest()
    srem = Sremap.parse(data)
    manifest = srem.manifest
    size_x, size_y, size_z = srem.size
    if size_x == 0 or size_y == 0 or size_z == 0:
        raise ConversionError("the package carries no block volume")
    # Local y=0 is world y=0. The bottom 64 blocks of the overworld are below this anchor.
    if size_y > MIN_BUILD_HEIGHT + CHUNK_SECTION_COUNT * 16:
        raise ConversionError("map height %d exceeds the overworld window" % size_y)

    map_id = derive_map_id(input_path, manifest)
    notes = []
    chunks, chunk_stats = build_chunks(srem)
    metadata = build_metadata(srem, map_id, notes)
    metadata_bytes = nbt_encode(metadata)

    entries = []
    for (cx, cz), payload in sorted(chunks.items()):
        entries.append(("region/%d.%d.nbt" % (cx, cz), payload))
    entries.append(("metadata.nbt", metadata_bytes))

    container, fallback_used = encode_container(map_id, entries)
    verify_container_roundtrip(container, entries)

    # output placement
    out_dir = output_dir or os.path.dirname(os.path.abspath(input_path))
    os.makedirs(out_dir, exist_ok=True)
    base = map_id.split(":", 1)[1]
    final_path = os.path.join(out_dir, base + ".sparkmap")
    write_new_file(final_path, container)

    report_data = build_report(input_path, input_sha, srem, map_id, final_path, container,
                               chunks, chunk_stats, notes, fallback_used)
    if report:
        report_path = final_path + ".report.json"
        try:
            text = json.dumps(report_data, ensure_ascii=False, indent=2, sort_keys=True)
            write_new_file(report_path, text.encode("utf-8"))
        except (ConversionError, OSError) as exc:
            # The package is already published. Preserve existing diagnostics and tell the caller.
            print("warning: could not publish %s: %s" % (report_path, exc), file=sys.stderr)
    return report_data


def write_new_file(final_path, payload):
    handle = tempfile.NamedTemporaryFile(dir=os.path.dirname(final_path), delete=False)
    try:
        with handle:
            handle.write(payload)
            handle.flush()
            os.fsync(handle.fileno())
        atomic_commit_noclobber(handle.name, final_path)
    except BaseException:
        try:
            os.unlink(handle.name)
        except FileNotFoundError:
            pass
        raise


def atomic_commit_noclobber(tmp_path, final_path):
    """Publish in one exclusive operation. POSIX rename could overwrite a concurrent output."""
    try:
        if os.name == "nt":
            os.rename(tmp_path, final_path)
            return
        os.link(tmp_path, final_path)
    except FileExistsError:
        raise ConversionError("refusing to overwrite existing output: " + final_path)
    except OSError as exc:
        raise ConversionError("could not publish %s exclusively: %s" % (final_path, exc)) from exc
    os.unlink(tmp_path)


def census_ids(srem):
    """Namespace census of palette blocks and block entity ids, for the resolvability report."""
    from collections import Counter
    block_ns = Counter()
    for spec in srem.palette:
        block_ns[spec.split("[")[0].split(":")[0]] += 1
    be_ids = Counter()
    for _lx, _ly, _lz, nbt in srem.block_entities:
        try:
            compound = nbt_decode(nbt)
        except ConversionError:
            be_ids["<unreadable>"] += 1
            continue
        ident = compound.get("id", "?")
        be_ids[ident] += 1
    be_ns = Counter()
    for ident, count in be_ids.items():
        be_ns[ident.split(":")[0]] += count
    return block_ns, be_ids, be_ns


def build_report(input_path, input_sha, srem, map_id, final_path, container, chunks, chunk_stats, notes, fallback_used):
    manifest = srem.manifest
    block_ns, be_ids, be_ns = census_ids(srem)
    size_x, size_y, size_z = srem.size
    non_minecraft = {ns: count for ns, count in sorted(block_ns.items()) if ns != "minecraft"}
    non_minecraft_be = {ns: count for ns, count in sorted(be_ns.items()) if ns != "minecraft"}

    missing = []
    missing.append("entities channel: the source format carries no entity data (no entities/*.nbt written)")
    missing.append("poi channel: not present in the source format")
    missing.append("data/assets channel: the source format has no data pack asset payload")
    missing.append("lighting: the source format carries no light data; chunks are written isLightOn=0 so the"
                   " lighting engine computes light on first load instead of freezing the map in darkness")
    missing.append("room orientation: source roomPositions store xyz only; spawn yaw/pitch are 0 until configured in the editor")
    missing.append("task/reset/meeting/waypoint gameplay wiring: preserved verbatim under SparkDLCImport.sourceData but not wired into wathe configuration")

    warnings = []
    for kind, key, message in notes:
        warnings.append({"kind": kind, "subject": key, "detail": message})

    return {
        "converter": "sremap2sparkmap/" + CONVERTER_VERSION,
        "input": {
            "path": os.path.abspath(input_path),
            "sha256": input_sha,
            "sizeBytes": os.path.getsize(input_path),
        },
        "output": {
            "path": os.path.abspath(final_path),
            "sha256": hashlib.sha256(container).hexdigest(),
            "sizeBytes": len(container),
        },
        "mapId": map_id,
        "source": {
            "embeddedSha256": srem.sha256,
            "schemaVersion": manifest.get("schemaVersion"),
            "id": manifest.get("id"),
            "coordinateSpace": manifest.get("coordinateSpace"),
            "defaultOrigin": manifest.get("defaultOrigin"),
            "blockSize": manifest.get("blockSize"),
            "volume": {"x": size_x, "y": size_y, "z": size_z},
            "paletteEntries": len(srem.palette),
            "sections": len(srem.sections),
            "blockEntities": len(srem.block_entities),
        },
        "written": {
            "chunks": len(chunks),
            "chunkColumns": chunk_stats["columns"],
            "sectionsWritten": chunk_stats["sections_written"],
            "entries": len(chunks) + 1,
            "metadataEntries": ["metadata.nbt"],
        },
        "registryResolvability": {
            "note": "Container/NBT bytes preserve every source id verbatim; whether an id resolves on the"
                    " target depends on the installed mods. No rename was applied: tools/unify/legacy-ids.tsv"
                    " carries no block-id migration for these namespaces.",
            "blockNamespaces": dict(sorted(block_ns.items())),
            "nonMinecraftBlockNamespaces": non_minecraft,
            "blockEntityNamespaces": dict(sorted(be_ns.items())),
            "nonMinecraftBlockEntityNamespaces": non_minecraft_be,
            "blockEntityIds": dict(sorted(be_ids.items())),
        },
        "defaultsAndWarnings": warnings,
        "missingChannels": missing,
        "heightmapNote": "Heightmaps are approximated as highest non-air block per column (leaves excluded for"
                         " MOTION_BLOCKING_NO_LEAVES, liquids excluded for OCEAN_FLOOR), stored biased by the"
                         " overworld minimum build height: value = worldY + 1 - (-64). The source format carries"
                         " no heightmap data.",
        "zstdFallback": fallback_used,
        "votingState": "The map imports as ACTIVE-with-missing-configuration: editable, closed for voting until"
                       " an administrator completes the setup (spawn orientation and room review).",
    }


# ---------------------------------------------------------------------------
# probe command
# ---------------------------------------------------------------------------

def probe_file(path):
    with open(path, "rb") as handle:
        data = handle.read()
    srem = Sremap.parse(data)
    manifest = srem.manifest
    size_x, size_y, size_z = srem.size
    block_ns, be_ids, be_ns = census_ids(srem)
    info = {
        "file": os.path.abspath(path),
        "sizeBytes": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),
        "embeddedSha256": srem.sha256,
        "formatVersion": 1,
        "flags": srem.flags,
        "manifestBytes": len(srem.manifest_raw),
        "id": manifest.get("id"),
        "coordinateSpace": manifest.get("coordinateSpace"),
        "defaultOrigin": manifest.get("defaultOrigin"),
        "blockSize": manifest.get("blockSize"),
        "volume": {"x": size_x, "y": size_y, "z": size_z},
        "paletteEntries": len(srem.palette),
        "sections": len(srem.sections),
        "blockEntities": len(srem.block_entities),
        "blockNamespaces": dict(sorted(block_ns.items())),
        "blockEntityNamespaces": dict(sorted(be_ns.items())),
        "vote": {k: manifest.get("vote", {}).get(k) for k in ("displayName", "minCount", "maxCount", "canSelect")},
        "roomCount": manifest.get("roomCount"),
        "rooms": len(manifest.get("roomPositions") or {}),
        "taskPoints": len(manifest.get("taskPoints") or []),
        "resetPoints": len(manifest.get("resetPoints") or []),
        "sceneConfigured": manifest.get("sceneAreaConfigured"),
        "sceneId": manifest.get("sceneId"),
    }
    return info


def collect_inputs(paths):
    files = []
    for path in paths:
        if os.path.isdir(path):
            for name in sorted(os.listdir(path)):
                if name.lower().endswith(".sremap"):
                    files.append(os.path.join(path, name))
        elif os.path.isfile(path):
            files.append(path)
        else:
            raise ConversionError("input does not exist: " + path)
    return files


def main(argv=None):
    parser = argparse.ArgumentParser(prog="sremap2sparkmap",
                                     description="Convert StarRailExpress .sremap packages into SparkDLC .sparkmap templates.")
    sub = parser.add_subparsers(dest="command", required=True)
    probe = sub.add_parser("probe", help="inspect .sremap files without converting")
    probe.add_argument("inputs", nargs="+")
    convert = sub.add_parser("convert", help="convert .sremap files or folders of them")
    convert.add_argument("inputs", nargs="+")
    convert.add_argument("-o", "--output-dir", default=None)
    args = parser.parse_args(argv)

    try:
        files = collect_inputs(args.inputs)
        if not files:
            print("no .sremap inputs found", file=sys.stderr)
            return 2
        failures = 0
        for path in files:
            try:
                if args.command == "probe":
                    info = probe_file(path)
                    # JSON needs its own surrogate escapes on legacy terminals. The console's
                    # backslash replacement for a supplementary character is not valid JSON.
                    utf8 = (sys.stdout.encoding or "").lower() in ("utf-8", "utf8")
                    print(json.dumps(info, ensure_ascii=not utf8, indent=2, sort_keys=True))
                else:
                    report = convert_file(path, args.output_dir)
                    print("converted %s" % path)
                    print("  output:  %s (%d bytes)" % (report["output"]["path"], report["output"]["sizeBytes"]))
                    print("  sha256:  %s" % report["output"]["sha256"])
                    print("  map id:  %s" % report["mapId"])
                    print("  chunks:  %d, sections: %d, block entities: %d"
                          % (report["written"]["chunks"], report["written"]["sectionsWritten"],
                             report["source"]["blockEntities"]))
                    non_mc = report["registryResolvability"]["nonMinecraftBlockNamespaces"]
                    if non_mc:
                        print("  non-vanilla block namespaces (resolvability depends on installed mods):")
                        for ns, count in non_mc.items():
                            print("    %s: %d palette entries" % (ns, count))
                    print("  warnings: %d (see %s.report.json)" % (len(report["defaultsAndWarnings"]),
                                                                    report["output"]["path"]))
            except (ConversionError, OSError) as exc:
                failures += 1
                print("FAILED %s: %s" % (path, exc), file=sys.stderr)
        return 1 if failures else 0
    except ConversionError as exc:
        print("error: " + str(exc), file=sys.stderr)
        return 2


if __name__ == "__main__":
    # A Windows pipe may use an older code page than the filesystem. Reporting a
    # completed file must not abort the rest of a drag-and-drop batch.
    sys.stdout.reconfigure(errors="backslashreplace")
    sys.exit(main())
