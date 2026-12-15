"""Reader for StarRailExpress ``.sremap`` map packages.

Layout (written by SRE's ``io.wifi.starrailexpress.mapsystem.MapPackageCodec``, format version 1):
``int magic 'SREM'``, ``u16 version``, ``u16 flags`` (bit 0: has blocks), 32-byte SHA-256 over the two compressed
frames, then the manifest frame (``int rawLen, int compressedLen``, DEFLATE of UTF-8 JSON) and, with blocks, the block
frame in the same shape. The block frame holds ``int sizeX/Y/Z``, a palette of block-state strings
(``writeUTF``, index 0 is air), 16^3 sections (``short sx, sy, sz`` + mode 0 uniform varint / 1 RLE varint pairs /
2 bit-packed longs, index ``(y << 8) | (z << 4) | x``) and block entities (``int x, y, z`` local, NBT root).
This is an independent reader of that documented layout; no SRE code is used.
StarRailExpress .sremap 地图包读取器：按上面描述的公开格式独立实现，没有使用 SRE 的代码。
"""
import hashlib
import io
import json
import struct
import zlib

from nbt import read_root

SECTION_VOLUME = 4096


class Section:
    __slots__ = ('sx', 'sy', 'sz', 'uniform', 'indices')

    def __init__(self, sx, sy, sz, uniform=-1, indices=None):
        self.sx, self.sy, self.sz = sx, sy, sz
        self.uniform = uniform
        self.indices = indices

    def at(self, x, y, z):
        return self.uniform if self.uniform >= 0 else self.indices[(y << 8) | (z << 4) | x]


class MapPackage:
    def __init__(self, manifest, size, palette, sections, block_entities, sha256):
        self.manifest = manifest
        self.size = size
        self.palette = palette
        self.sections = sections
        self.block_entities = block_entities  # list of (x, y, z, compound)
        self.sha256 = sha256

    def iter_blocks(self):
        """Yields ``(x, y, z, palette_index)`` for every non-air block inside the volume. 遍历所有非空气方块。"""
        sx_max, sy_max, sz_max = self.size
        for sec in self.sections:
            bx, by, bz = sec.sx * 16, sec.sy * 16, sec.sz * 16
            if sec.uniform == 0:
                continue
            for y in range(16):
                if by + y >= sy_max:
                    break
                for z in range(16):
                    if bz + z >= sz_max:
                        break
                    base = (y << 8) | (z << 4)
                    for x in range(16):
                        if bx + x >= sx_max:
                            break
                        i = sec.uniform if sec.uniform >= 0 else sec.indices[base | x]
                        if i:
                            yield bx + x, by + y, bz + z, i


def _varint(f):
    value = shift = 0
    while True:
        b = f.read(1)[0]
        value |= (b & 0x7F) << shift
        if not b & 0x80:
            return value
        shift += 7
        if shift > 35:
            raise ValueError('varint too long')


def _read_utf(f):
    n = struct.unpack('>H', f.read(2))[0]
    return f.read(n).decode('utf-8')


def _decode_blocks(raw):
    f = io.BytesIO(raw)
    size = struct.unpack('>iii', f.read(12))
    (palette_size,) = struct.unpack('>i', f.read(4))
    palette = [_read_utf(f) for _ in range(palette_size)]
    (section_count,) = struct.unpack('>i', f.read(4))
    sections = []
    for _ in range(section_count):
        sx, sy, sz = struct.unpack('>hhh', f.read(6))
        mode = f.read(1)[0]
        if mode == 0:
            sections.append(Section(sx, sy, sz, uniform=_varint(f)))
        elif mode == 1:
            runs = _varint(f)
            indices = []
            for _ in range(runs):
                value = _varint(f)
                indices.extend([value] * _varint(f))
            if len(indices) != SECTION_VOLUME:
                raise ValueError('RLE section has %d entries' % len(indices))
            sections.append(Section(sx, sy, sz, indices=indices))
        elif mode == 2:
            bits = f.read(1)[0]
            (count,) = struct.unpack('>i', f.read(4))
            words = struct.unpack('>%dQ' % count, f.read(8 * count))
            packed = 0
            for i, w in enumerate(words):
                packed |= w << (64 * i)
            mask = (1 << bits) - 1
            # Entries may straddle two longs (bitPos runs on), unlike vanilla chunk storage.
            # 条目可以跨两个 long（与原版区块存储不同）。
            sections.append(Section(sx, sy, sz, indices=[(packed >> (i * bits)) & mask
                                                         for i in range(SECTION_VOLUME)]))
        else:
            raise ValueError('unknown section mode %d' % mode)
    (be_count,) = struct.unpack('>i', f.read(4))
    block_entities = []
    for _ in range(be_count):
        x, y, z, n = struct.unpack('>iiii', f.read(16))
        block_entities.append((x, y, z, read_root(f.read(n))))
    if f.read():
        raise ValueError('trailing bytes after block entities')
    return size, palette, sections, block_entities


def read(path):
    data = open(path, 'rb').read()
    f = io.BytesIO(data)
    magic, version, flags = struct.unpack('>4sHH', f.read(8))
    if magic != b'SREM':
        raise ValueError('%s is not a .sremap file' % path)
    if version != 1:
        raise ValueError('unsupported .sremap version %d' % version)
    digest = f.read(32)
    raw_len, comp_len = struct.unpack('>ii', f.read(8))
    manifest_comp = f.read(comp_len)
    manifest_raw = zlib.decompress(manifest_comp)
    if len(manifest_raw) != raw_len:
        raise ValueError('manifest length mismatch')
    blocks_comp = b''
    size, palette, sections, block_entities = (0, 0, 0), ['minecraft:air'], [], []
    if flags & 1:
        raw_len, comp_len = struct.unpack('>ii', f.read(8))
        blocks_comp = f.read(comp_len)
        blocks_raw = zlib.decompress(blocks_comp)
        if len(blocks_raw) != raw_len:
            raise ValueError('block frame length mismatch')
        size, palette, sections, block_entities = _decode_blocks(blocks_raw)
    if hashlib.sha256(manifest_comp + blocks_comp).digest() != digest:
        raise ValueError('%s failed its SHA-256 check' % path)
    manifest = json.loads(manifest_raw.decode('utf-8'))
    return MapPackage(manifest, size, palette, sections, block_entities, digest.hex())


def parse_state(spec):
    """``ns:id[a=b,c=d]`` -> (``ns:id``, {a: b, c: d}). 解析方块状态字符串。"""
    if '[' not in spec:
        return spec, {}
    name, body = spec.split('[', 1)
    props = {}
    for pair in body.rstrip(']').split(','):
        if '=' in pair:
            k, v = pair.split('=', 1)
            props[k] = v
    return name, props
