"""Writes Minecraft 1.21.1 Anvil region files (``r.<x>.<z>.mca``) from a sparse block store.

Chunks are written as ``minecraft:full`` with ``isLightOn`` 0 and no heightmaps, so the server computes light and
heightmaps when it first loads them. Biome is one value for the whole chunk.
从稀疏方块存储写出 1.21.1 区域文件。区块写为 full 状态且 isLightOn=0、无高度图，由服务器首次加载时计算光照与高度图。
"""
import os
import struct
import zlib

from nbt import ByteArray, Byte, Int, List, Long, LongArray, COMPOUND, STRING, write_root  # noqa: F401

DATA_VERSION = 3955  # Minecraft 1.21.1


def _signed64(v):
    return v - (1 << 64) if v >= 1 << 63 else v


class World:
    """Sparse blocks: ``chunks[(cx, cz)][section_y]`` is a 4096-long list of state ids (0 = air).
    稀疏方块：chunks[(cx, cz)][section_y] 为 4096 个状态 id（0 为空气）。"""

    def __init__(self, biome='minecraft:plains'):
        self.states = [('minecraft:air', ())]
        self._state_ids = {self.states[0]: 0}
        self.chunks = {}
        self.block_entities = {}  # (cx, cz) -> list of compounds with absolute x/y/z
        self.biome = biome

    def state_id(self, name, props=None):
        key = (name, tuple(sorted((props or {}).items())))
        sid = self._state_ids.get(key)
        if sid is None:
            sid = self._state_ids[key] = len(self.states)
            self.states.append(key)
        return sid

    def set(self, x, y, z, sid):
        cx, cz, sy = x >> 4, z >> 4, y >> 4
        sections = self.chunks.setdefault((cx, cz), {})
        sec = sections.get(sy)
        if sec is None:
            if sid == 0:
                return
            sec = sections[sy] = [0] * 4096
        sec[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)] = sid

    def get(self, x, y, z):
        sec = self.chunks.get((x >> 4, z >> 4), {}).get(y >> 4)
        return 0 if sec is None else sec[((y & 15) << 8) | ((z & 15) << 4) | (x & 15)]

    def add_block_entity(self, compound):
        x, z = compound['x'].v, compound['z'].v
        self.block_entities.setdefault((x >> 4, z >> 4), []).append(compound)

    # ------------------------------------------------------------ chunk NBT

    def _section_nbt(self, sy, sec):
        local = {}
        palette = List(COMPOUND)
        for sid in sec:
            if sid not in local:
                local[sid] = len(palette)
                name, props = self.states[sid]
                entry = {'Name': name}
                if props:
                    entry['Properties'] = dict(props)
                palette.append(entry)
        block_states = {'palette': palette}
        if len(palette) > 1:
            bits = max(4, (len(palette) - 1).bit_length())
            per_long = 64 // bits
            longs = []
            for start in range(0, 4096, per_long):
                word = 0
                for j, sid in enumerate(sec[start:start + per_long]):
                    word |= local[sid] << (j * bits)
                longs.append(_signed64(word))
            block_states['data'] = LongArray(longs)
        return {
            'Y': Byte(sy),
            'block_states': block_states,
            'biomes': {'palette': List(STRING, [self.biome])},
        }

    def chunk_nbt(self, cx, cz, min_section, max_section):
        sections = self.chunks.get((cx, cz), {})
        out = List(COMPOUND)
        for sy in range(min_section, max_section + 1):
            sec = sections.get(sy)
            if sec is None or not any(sec):
                # Empty sections still carry a biome so the chunk is uniform. 空段也写入生物群系。
                out.append({'Y': Byte(sy),
                            'block_states': {'palette': List(COMPOUND, [{'Name': 'minecraft:air'}])},
                            'biomes': {'palette': List(STRING, [self.biome])}})
            else:
                out.append(self._section_nbt(sy, sec))
        return {
            'DataVersion': Int(DATA_VERSION),
            'xPos': Int(cx),
            'zPos': Int(cz),
            'yPos': Int(min_section),
            'Status': 'minecraft:full',
            'LastUpdate': Long(0),
            'InhabitedTime': Long(0),
            'isLightOn': Byte(0),
            'sections': out,
            'block_entities': List(COMPOUND, self.block_entities.get((cx, cz), [])),
            'block_ticks': List(),
            'fluid_ticks': List(),
            'PostProcessing': List(),
            'structures': {'References': {}, 'starts': {}},
        }

    # ------------------------------------------------------------ region files

    def write_regions(self, region_dir, min_y, height):
        """Writes every touched chunk; returns the list of region files written. 写出所有涉及的区块。"""
        os.makedirs(region_dir, exist_ok=True)
        min_section, max_section = min_y >> 4, (min_y + height - 1) >> 4
        regions = {}
        for cx, cz in set(self.chunks) | set(self.block_entities):
            regions.setdefault((cx >> 5, cz >> 5), []).append((cx, cz))
        written = []
        for (rx, rz), chunks in sorted(regions.items()):
            header = bytearray(8192)
            body = bytearray()
            sector = 2
            for cx, cz in sorted(chunks):
                data = zlib.compress(write_root(self.chunk_nbt(cx, cz, min_section, max_section)), 6)
                blob = struct.pack('>IB', len(data) + 1, 2) + data
                blob += b'\x00' * (-len(blob) % 4096)
                count = len(blob) // 4096
                if count > 255:
                    raise ValueError('chunk %d,%d too large for a region sector entry' % (cx, cz))
                idx = (cx & 31) + (cz & 31) * 32
                header[idx * 4:idx * 4 + 4] = struct.pack('>I', (sector << 8) | count)
                body += blob
                sector += count
            path = os.path.join(region_dir, 'r.%d.%d.mca' % (rx, rz))
            with open(path, 'wb') as f:
                f.write(header)
                f.write(body)
            written.append(path)
        return written
