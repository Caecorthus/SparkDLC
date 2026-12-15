"""Minimal typed NBT (Java edition, big-endian) for the .sremap converter.

Values keep their tag type so a block entity read from a .sremap is written back unchanged:
compounds are ``dict`` (str -> tag), lists are ``List``, strings ``str``, and the numeric / array
tags are thin wrappers below.
最小的带类型 NBT 读写（Java 版，大端）。数值与数组用包装类型保留原标签类型，读入的方块实体可原样写回。
"""
import io
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class _Num:
    __slots__ = ('v',)
    TAG = None

    def __init__(self, v):
        self.v = v

    def __eq__(self, other):
        return type(other) is type(self) and other.v == self.v

    def __hash__(self):
        return hash((self.TAG, self.v))

    def __repr__(self):
        return '%s(%r)' % (type(self).__name__, self.v)


class Byte(_Num):
    TAG = BYTE


class Short(_Num):
    TAG = SHORT


class Int(_Num):
    TAG = INT


class Long(_Num):
    TAG = LONG


class Float(_Num):
    TAG = FLOAT


class Double(_Num):
    TAG = DOUBLE


class ByteArray(_Num):
    TAG = BYTE_ARRAY


class IntArray(_Num):
    TAG = INT_ARRAY


class LongArray(_Num):
    TAG = LONG_ARRAY


class List(list):
    """A list tag; ``elem`` is the element tag id (END for an empty list). 列表标签，elem 为元素类型。"""

    def __init__(self, elem=END, items=()):
        super().__init__(items)
        self.elem = elem


def tag_of(value):
    if isinstance(value, _Num):
        return value.TAG
    if isinstance(value, str):
        return STRING
    if isinstance(value, List):
        return LIST
    if isinstance(value, dict):
        return COMPOUND
    raise TypeError('not an NBT value: %r' % (value,))


# ---------------------------------------------------------------- reading

def _read_str(f):
    n = struct.unpack('>H', f.read(2))[0]
    return _decode_mutf8(f.read(n))


def _decode_mutf8(b):
    # Java modified UTF-8: NUL as C0 80 and supplementary characters as surrogate pairs.
    # Java 的修改版 UTF-8：NUL 编码为 C0 80，补充平面字符编码为代理对。
    try:
        return b.decode('utf-8')
    except UnicodeDecodeError:
        return b.replace(b'\xc0\x80', b'\x00').decode('utf-8', 'surrogatepass').encode(
            'utf-16', 'surrogatepass').decode('utf-16')


def _read_payload(f, tag):
    if tag == BYTE:
        return Byte(struct.unpack('>b', f.read(1))[0])
    if tag == SHORT:
        return Short(struct.unpack('>h', f.read(2))[0])
    if tag == INT:
        return Int(struct.unpack('>i', f.read(4))[0])
    if tag == LONG:
        return Long(struct.unpack('>q', f.read(8))[0])
    if tag == FLOAT:
        return Float(struct.unpack('>f', f.read(4))[0])
    if tag == DOUBLE:
        return Double(struct.unpack('>d', f.read(8))[0])
    if tag == BYTE_ARRAY:
        n = struct.unpack('>i', f.read(4))[0]
        return ByteArray(f.read(n))
    if tag == STRING:
        return _read_str(f)
    if tag == LIST:
        elem = f.read(1)[0]
        n = struct.unpack('>i', f.read(4))[0]
        return List(elem, [_read_payload(f, elem) for _ in range(n)])
    if tag == COMPOUND:
        out = {}
        while True:
            t = f.read(1)[0]
            if t == END:
                return out
            name = _read_str(f)
            out[name] = _read_payload(f, t)
    if tag == INT_ARRAY:
        n = struct.unpack('>i', f.read(4))[0]
        return IntArray(list(struct.unpack('>%di' % n, f.read(4 * n))))
    if tag == LONG_ARRAY:
        n = struct.unpack('>i', f.read(4))[0]
        return LongArray(list(struct.unpack('>%dq' % n, f.read(8 * n))))
    raise ValueError('bad NBT tag %d' % tag)


def read_root(data):
    """Reads a root compound written by ``NbtIo.write`` (type byte, name, payload). 读取根复合标签。"""
    f = io.BytesIO(data)
    tag = f.read(1)[0]
    if tag != COMPOUND:
        raise ValueError('root tag is %d, not a compound' % tag)
    _read_str(f)
    return _read_payload(f, COMPOUND)


# ---------------------------------------------------------------- writing

def _encode_mutf8(s):
    # Java modified UTF-8: NUL is C0 80, and a character above U+FFFF is written as its two UTF-16 surrogates,
    # three bytes each (a plain 4-byte UTF-8 sequence makes Minecraft reject the whole chunk).
    # Java 修改版 UTF-8：NUL 为 C0 80，U+FFFF 以上的字符写成两个各占三字节的 UTF-16 代理项（普通的四字节 UTF-8
    # 序列会让 Minecraft 拒绝整个区块）。
    out = bytearray()
    for ch in s:
        c = ord(ch)
        units = [c] if c <= 0xFFFF else [0xD800 + ((c - 0x10000) >> 10), 0xDC00 + ((c - 0x10000) & 0x3FF)]
        for u in units:
            if 0 < u < 0x80:
                out.append(u)
            elif u < 0x800:
                out += bytes((0xC0 | (u >> 6), 0x80 | (u & 0x3F)))
            else:
                out += bytes((0xE0 | (u >> 12), 0x80 | ((u >> 6) & 0x3F), 0x80 | (u & 0x3F)))
    return bytes(out)


def _write_str(out, s):
    b = _encode_mutf8(s)
    out.write(struct.pack('>H', len(b)))
    out.write(b)


def _write_payload(out, value):
    tag = tag_of(value)
    if tag == BYTE:
        out.write(struct.pack('>b', value.v))
    elif tag == SHORT:
        out.write(struct.pack('>h', value.v))
    elif tag == INT:
        out.write(struct.pack('>i', value.v))
    elif tag == LONG:
        out.write(struct.pack('>q', value.v))
    elif tag == FLOAT:
        out.write(struct.pack('>f', value.v))
    elif tag == DOUBLE:
        out.write(struct.pack('>d', value.v))
    elif tag == BYTE_ARRAY:
        out.write(struct.pack('>i', len(value.v)))
        out.write(bytes(value.v))
    elif tag == STRING:
        _write_str(out, value)
    elif tag == LIST:
        elem = value.elem if value else END
        if value and elem == END:
            elem = tag_of(value[0])
        out.write(bytes([elem]))
        out.write(struct.pack('>i', len(value)))
        for item in value:
            _write_payload(out, item)
    elif tag == COMPOUND:
        for name, item in value.items():
            out.write(bytes([tag_of(item)]))
            _write_str(out, name)
            _write_payload(out, item)
        out.write(bytes([END]))
    elif tag == INT_ARRAY:
        out.write(struct.pack('>i', len(value.v)))
        out.write(struct.pack('>%di' % len(value.v), *value.v))
    elif tag == LONG_ARRAY:
        out.write(struct.pack('>i', len(value.v)))
        out.write(struct.pack('>%dq' % len(value.v), *value.v))


def write_root(compound, name=''):
    out = io.BytesIO()
    out.write(bytes([COMPOUND]))
    _write_str(out, name)
    _write_payload(out, compound)
    return out.getvalue()
