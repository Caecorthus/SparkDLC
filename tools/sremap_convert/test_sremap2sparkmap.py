#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Unit tests for sremap2sparkmap. Pure stdlib: python -m unittest discover."""

import hashlib
import io
import json
import os
from pathlib import Path
import struct
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import sremap2sparkmap as c


def deflate(data, level=6):
    compressor = zlib.compressobj(level)
    return compressor.compress(data) + compressor.flush()


def make_sremap(manifest, size=(16, 16, 16), palette=None, sections=None, block_entities=()):
    """Build a valid in-memory .sremap package."""
    if palette is None:
        palette = ["minecraft:air", "minecraft:stone"]
    if sections is None:
        sections = [(0, 0, 0, [1] * 4096)]  # uniform stone via RLE shape
    manifest_raw = json.dumps(manifest).encode("utf-8")
    manifest_comp = deflate(manifest_raw)

    payload = io.BytesIO()
    payload.write(struct.pack(">iii", *size))
    payload.write(struct.pack(">i", len(palette)))
    for spec in palette:
        data = spec.encode("utf-8")
        payload.write(struct.pack(">H", len(data)))
        payload.write(data)
    payload.write(struct.pack(">i", len(sections)))
    for sx, sy, sz, indices in sections:
        payload.write(struct.pack(">hhh", sx, sy, sz))
        # always encode as RLE for test simplicity
        runs = []
        current = indices[0]
        count = 1
        for value in indices[1:]:
            if value == current:
                count += 1
            else:
                runs.append((current, count))
                current = value
                count = 1
        runs.append((current, count))
        payload.write(struct.pack(">b", 1))
        write_varint_be(payload, len(runs))
        for value, run_len in runs:
            write_varint_be(payload, value)
            write_varint_be(payload, run_len)
    payload.write(struct.pack(">i", len(block_entities)))
    for lx, ly, lz, nbt in block_entities:
        payload.write(struct.pack(">iii", lx, ly, lz))
        payload.write(struct.pack(">i", len(nbt)))
        payload.write(nbt)
    blocks_raw = payload.getvalue()
    blocks_comp = deflate(blocks_raw)

    digest = hashlib.sha256(manifest_comp + blocks_comp).digest()
    out = io.BytesIO()
    out.write(struct.pack(">IHH", c.SREM_MAGIC, 1, 1))
    out.write(digest)
    out.write(struct.pack(">ii", len(manifest_raw), len(manifest_comp)))
    out.write(manifest_comp)
    out.write(struct.pack(">ii", len(blocks_raw), len(blocks_comp)))
    out.write(blocks_comp)
    return out.getvalue()


def write_varint_be(buf, value):
    v = value
    while True:
        bits = v & 0x7F
        v >>= 7
        if v == 0:
            buf.write(bytes([bits]))
            return
        buf.write(bytes([bits | 0x80]))


MINIMAL_MANIFEST = {
    "schemaVersion": 1,
    "id": "test_map",
    "coordinateSpace": "LOCAL",
    "defaultOrigin": {"x": 100, "y": 0, "z": 200},
    "blockSize": {"x": 16, "y": 16, "z": 16},
    "vote": {"displayName": "Test", "description": "", "minCount": 2, "maxCount": 8, "canSelect": True},
    "spectatorSpawnPos": {"x": 8.5, "y": 10.0, "z": 8.5, "yaw": 90.0, "pitch": 0.0},
    "playAreaOffset": {"x": 0.0, "y": 0.0, "z": 0.0},
    "playArea": {"minX": 0.0, "minY": 0.0, "minZ": 0.0, "maxX": 15.0, "maxY": 15.0, "maxZ": 15.0},
    "resetPasteArea": {"minX": 0.0, "minY": 0.0, "minZ": 0.0, "maxX": 15.0, "maxY": 15.0, "maxZ": 15.0},
    "resetTemplateArea": {"minX": 0.0, "minY": 0.0, "minZ": 0.0, "maxX": 15.0, "maxY": 15.0, "maxZ": 15.0},
    "roomCount": 1,
    "roomPositions": {"1": {"x": 8.5, "y": 5.0, "z": 8.5}},
    "gameModes": [],
    "sceneId": "",
    "sceneAreaConfigured": False,
    "sceneArea": {"minX": 0.0, "minY": 0.0, "minZ": 0.0, "maxX": 0.0, "maxY": 0.0, "maxZ": 0.0},
    "sceneScroll": "NONE",
    "sceneDisplayOffset": {"x": 0.0, "y": 0.0, "z": 0.0},
    "settings": {"time": 6000, "weather": "clear", "fogEnabled": False},
    "resetPoints": [],
    "taskPoints": [],
    "waypoints": [],
}


class TestNbt(unittest.TestCase):
    def test_block_entity_numeric_types_survive_chunk_conversion(self):
        # An actual TAG_Byte, TAG_Short, TAG_Long and list of TAG_Float. Value
        # equality alone misses silent tag changes when decoding and re-encoding.
        raw = (b"\x0a\x00\x00\x01\x00\x01b\xfe\x02\x00\x01s\x01\x00"
               b"\x04\x00\x01l" + struct.pack(">q", 2 ** 45) +
               b"\x09\x00\x01f\x05\x00\x00\x00\x01" + struct.pack(">f", 1.5) + b"\x00")
        srem = c.Sremap.parse(make_sremap(MINIMAL_MANIFEST, block_entities=[(2, 3, 4, raw)]))
        chunks, _ = c.build_chunks(srem)
        entity = c.nbt_decode(chunks[(0, 0)])["block_entities"][0]
        self.assertEqual([entity.pop(axis) for axis in "xyz"], [2, 3, 4])
        self.assertEqual(c.nbt_encode(entity), raw)

    def test_scalar_roundtrip(self):
        compound = {
            "byte": 1,
            "long": c.Long(2 ** 40),
            "float": c.Float(1.5),
            "double": 2.5,
            "string": "hello 世界",
            "empty_list": [],
            "nested": {"x": 1},
        }
        decoded = c.nbt_decode(c.nbt_encode(compound))
        self.assertEqual(decoded["byte"], 1)
        self.assertEqual(decoded["long"], 2 ** 40)
        self.assertAlmostEqual(decoded["float"], 1.5, places=5)
        self.assertEqual(decoded["double"], 2.5)
        self.assertEqual(decoded["string"], "hello 世界")
        self.assertEqual(decoded["nested"]["x"], 1)

    def test_numeric_list_coercion(self):
        compound = {"mixed": [1, 2.5, 3]}
        decoded = c.nbt_decode(c.nbt_encode(compound))
        self.assertEqual(decoded["mixed"], [1.0, 2.5, 3.0])

    def test_compound_list(self):
        compound = {"rooms": [{"x": 1.0}, {"x": 2.0}]}
        decoded = c.nbt_decode(c.nbt_encode(compound))
        self.assertEqual(len(decoded["rooms"]), 2)

    def test_long_array(self):
        compound = {"data": c.LongArray([1, -1, 2 ** 63 - 1])}
        decoded = c.nbt_decode(c.nbt_encode(compound))
        self.assertEqual(list(decoded["data"]), [1, -1, 2 ** 63 - 1])


class TestBitPacking(unittest.TestCase):
    def test_vanilla_packing_roundtrip(self):
        indices = [0, 1, 2, 3, 3, 2, 1, 0] * 512
        bits = 4
        packed = c.pack_vanilla(indices, bits)
        per_long = 64 // bits
        out = []
        mask = (1 << bits) - 1
        for word in packed:
            for slot in range(per_long):
                out.append((word >> (slot * bits)) & mask)
        self.assertEqual(out[:len(indices)], indices)

    def test_vanilla_entries_never_straddle(self):
        # with 11 bits per entry, 5 entries per long: entry 5 must start a new long
        bits = 11
        indices = list(range(6))
        packed = c.pack_vanilla(indices, bits)
        self.assertEqual(len(packed), 2)
        per_long = 64 // bits
        self.assertEqual(per_long, 5)
        # entries 0..4 in word 0, entry 5 in word 1
        for i in range(5):
            self.assertEqual((packed[0] >> (i * bits)) & ((1 << bits) - 1), indices[i])
        self.assertEqual(packed[1] & ((1 << bits) - 1), indices[5])

    def test_sremap_continuous_straddles(self):
        # sremap bitpacked streams straddle longs; verify roundtrip
        bits = 11
        count = 4096
        import random
        random.seed(7)
        indices = [random.randrange(1090) for _ in range(count)]
        total_bits = count * bits
        longs = [0] * ((total_bits + 63) // 64)
        bitpos = 0
        for value in indices:
            word = bitpos >> 6
            off = bitpos & 63
            if off + bits <= 64:
                longs[word] |= (value & ((1 << bits) - 1)) << (64 - bits - off)
            else:
                first = 64 - off
                high = value >> (bits - first)
                low = value & ((1 << (bits - first)) - 1)
                longs[word] |= high
                longs[word + 1] |= low << (64 - (bits - first))
            bitpos += bits
        decoded = c.unpack_continuous(longs, bits, count)
        self.assertEqual(decoded, indices)


class TestSremapParse(unittest.TestCase):
    def test_section_outside_exact_volume_rejected(self):
        data = make_sremap(MINIMAL_MANIFEST, sections=[(1, 0, 0, [1] * 4096)])
        with self.assertRaisesRegex(c.ConversionError, "leaves the volume"):
            c.Sremap.parse(data)

    def test_valid_package(self):
        data = make_sremap(MINIMAL_MANIFEST)
        srem = c.Sremap.parse(data)
        self.assertEqual(srem.size, (16, 16, 16))
        self.assertEqual(srem.palette, ["minecraft:air", "minecraft:stone"])
        self.assertEqual(len(srem.sections), 1)
        self.assertEqual(srem.manifest["id"], "test_map")

    def test_bad_magic_rejected(self):
        data = make_sremap(MINIMAL_MANIFEST)
        with self.assertRaises(c.ConversionError):
            c.Sremap.parse(b"XXXX" + data[4:])

    def test_hash_mismatch_rejected(self):
        data = bytearray(make_sremap(MINIMAL_MANIFEST))
        data[-1] ^= 0xFF
        with self.assertRaises(c.ConversionError):
            c.Sremap.parse(bytes(data))

    def test_truncated_rejected(self):
        data = make_sremap(MINIMAL_MANIFEST)
        with self.assertRaises(c.ConversionError):
            c.Sremap.parse(data[:-20])

    def test_java_utf_null_and_bmp(self):
        # two-byte null encodes U+0000
        self.assertEqual(c.decode_java_utf(b"\xc0\x80"), "\x00")
        self.assertEqual(c.decode_java_utf("minecraft:stone".encode()), "minecraft:stone")


class TestModifiedUtf8(unittest.TestCase):
    def test_encode_null_uses_two_byte_form(self):
        encoded = c.encode_mutf8("a\x00b")
        self.assertEqual(encoded, b"a\xc0\x80b")
        self.assertEqual(c.decode_java_utf(encoded), "a\x00b")

    def test_supplementary_roundtrip(self):
        text = " emoji \U0001F600 汉字 \U00020000 end"
        encoded = c.encode_mutf8(text)
        # U+1F600 must appear as its surrogate pair ED A0 BD ED B8 80, never a 4-byte form
        self.assertIn(bytes.fromhex("eda0bdedb880"), encoded)
        self.assertNotIn(b"\xf0\x9f\x98\x80", encoded)
        self.assertEqual(c.decode_java_utf(encoded), text)

    def test_lone_surrogate_rejected(self):
        with self.assertRaises(c.ConversionError):
            c.encode_mutf8("\ud800")
        with self.assertRaises(c.ConversionError):
            c.encode_mutf8("ok\udfff")

    def test_malformed_input_rejected_not_replaced(self):
        # truncated two-byte sequence
        with self.assertRaises(c.ConversionError):
            c.decode_java_utf(b"\xc3")
        # bad continuation byte
        with self.assertRaises(c.ConversionError):
            c.decode_java_utf(b"\xc3\x28")
        # four-byte standard UTF-8 form is not valid modified UTF-8
        with self.assertRaises(c.ConversionError):
            c.decode_java_utf(b"\xf0\x9f\x98\x80")
        # truncated three-byte sequence
        with self.assertRaises(c.ConversionError):
            c.decode_java_utf(b"\xe0\xa0")

    def test_nbt_string_roundtrip_preserves_specials(self):
        compound = {"key\x00withNull": "value \U0001F600 \x00 end"}
        decoded = c.nbt_decode(c.nbt_encode(compound))
        self.assertEqual(decoded["key\x00withNull"], "value \U0001F600 \x00 end")

    def test_rle_incomplete_rejected(self):
        # build a package whose RLE runs do not fill 4096
        manifest_raw = json.dumps(MINIMAL_MANIFEST).encode()
        manifest_comp = deflate(manifest_raw)
        payload = io.BytesIO()
        payload.write(struct.pack(">iii", 16, 16, 16))
        payload.write(struct.pack(">i", 2))
        for spec in ("minecraft:air", "minecraft:stone"):
            b = spec.encode()
            payload.write(struct.pack(">H", len(b)))
            payload.write(b)
        payload.write(struct.pack(">i", 1))
        payload.write(struct.pack(">hhh", 0, 0, 0))
        payload.write(struct.pack(">b", 1))  # RLE
        write_varint_be(payload, 1)
        write_varint_be(payload, 1)
        write_varint_be(payload, 100)  # only 100 of 4096
        payload.write(struct.pack(">i", 0))
        blocks_raw = payload.getvalue()
        blocks_comp = deflate(blocks_raw)
        digest = hashlib.sha256(manifest_comp + blocks_comp).digest()
        out = io.BytesIO()
        out.write(struct.pack(">IHH", c.SREM_MAGIC, 1, 1))
        out.write(digest)
        out.write(struct.pack(">ii", len(manifest_raw), len(manifest_comp)))
        out.write(manifest_comp)
        out.write(struct.pack(">ii", len(blocks_raw), len(blocks_comp)))
        out.write(blocks_comp)
        with self.assertRaises(c.ConversionError):
            c.Sremap.parse(out.getvalue())


class TestContainer(unittest.TestCase):
    def test_raw_fallback_verifies_its_own_frames(self):
        for payload in (b"", b"a" * 131072, b"b" * 131073):
            with patch.object(c, "_pyzstd", None):
                frame, fallback = c.zstd_compress(payload)
                self.assertTrue(fallback)
                self.assertEqual(c.zstd_decompress(frame), payload)
                for bad in (frame[:-1], frame + b"x", frame[:9] + b"\x03" + frame[10:]):
                    with self.assertRaises(c.ConversionError):
                        c.zstd_decompress(bad)
            if c._pyzstd is not None:
                self.assertEqual(c._pyzstd.decompress(frame), payload)

    def test_roundtrip_small_entries(self):
        entries = [
            ("region/0.0.nbt", os.urandom(5000)),
            ("region/0.1.nbt", os.urandom(3000)),
            ("metadata.nbt", os.urandom(10000)),
        ]
        container, fallback = c.encode_container("sparkdlc:test", entries)
        self.assertEqual(fallback, c._pyzstd is None)
        reader = c.verify_container_roundtrip(container, entries)
        self.assertEqual(reader.map_id, "sparkdlc:test")

    def test_roundtrip_large_entry_spanning_blocks(self):
        big = os.urandom(c.SPKM_BLOCK_TARGET + 500000)
        entries = [("region/big.nbt", big), ("metadata.nbt", b"small")]
        container, _ = c.encode_container("sparkdlc:test", entries)
        c.verify_container_roundtrip(container, entries)

    def test_whole_file_hash_detects_corruption(self):
        entries = [("metadata.nbt", os.urandom(1000))]
        container, _ = c.encode_container("sparkdlc:test", entries)
        corrupted = bytearray(container)
        corrupted[100] ^= 0xFF
        with self.assertRaises(c.ConversionError):
            c.verify_container_roundtrip(bytes(corrupted), entries)

    def test_header_layout(self):
        entries = [("metadata.nbt", b"x" * 10)]
        container, _ = c.encode_container("sparkdlc:test", entries)
        self.assertEqual(container[:4], b"spkm")
        self.assertEqual(container[4], 2)
        header_len, index_off, index_comp, index_unc, blocks, count = struct.unpack_from("<H qqq ii", container, 6)
        self.assertEqual(header_len, 48)
        self.assertEqual(count, 1)
        self.assertGreater(index_off, 48)


class TestConversion(unittest.TestCase):
    def test_cli_keeps_processing_unicode_filenames_on_legacy_output_streams(self):
        with tempfile.TemporaryDirectory() as directory:
            src = Path(directory) / "a🚂.sremap"
            src.write_bytes(make_sremap(MINIMAL_MANIFEST))
            (src.parent / "b.sremap").write_bytes(src.read_bytes())
            env = dict(os.environ, PYTHONIOENCODING="ascii:strict")
            cli = [sys.executable, "-B", c.__file__]
            run = subprocess.run(cli + ["convert", directory], capture_output=True, env=env)
            self.assertEqual(run.returncode, 0, run.stderr)
            self.assertEqual(len(list(src.parent.glob("*.sparkmap"))), 2)
            probe = subprocess.run(cli + ["probe", str(src)], capture_output=True, env=env)
            self.assertEqual(probe.returncode, 0, probe.stderr)
            self.assertEqual(json.loads(probe.stdout)["file"], str(src.absolute()))

    def test_missing_minigame_list_does_not_disable_every_game(self):
        def source_data(manifest):
            srem = c.Sremap.parse(make_sremap(manifest))
            return c.build_metadata(srem, "sparkdlc:games", [])["SparkDLCImport"]["sourceData"]

        self.assertNotIn("availableMinigameIds", source_data(MINIMAL_MANIFEST))
        for games in ([], ["math"]):
            self.assertEqual(source_data(dict(MINIMAL_MANIFEST, availableMinigameIds=games))["availableMinigameIds"], games)

    def test_portable_file_ids(self):
        names = ["雪原.sremap", "草原.sremap", "A" * 250 + ".sremap"]
        ids = [c.derive_map_id(name, MINIMAL_MANIFEST) for name in names]
        self.assertEqual(len(set(ids)), len(names))
        for ident in ids:
            self.assertRegex(ident, r"^sparkdlc:[a-z0-9_-]{1,180}$")
        self.assertEqual(c.derive_map_id("Test_Map.SREMAP", MINIMAL_MANIFEST), "sparkdlc:test_map")

    def test_volume_anchored_at_zero_cannot_extend_above_overworld(self):
        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "tall.sremap"
            src.write_bytes(make_sremap(MINIMAL_MANIFEST, size=(16, 321, 16),
                                        sections=[(0, 20, 0, [1] * 4096)]))
            with self.assertRaisesRegex(c.ConversionError, "height"):
                c.convert_file(src, tmp)
            self.assertFalse((Path(tmp) / "tall.sparkmap").exists())

    def test_convert_minimal(self):
        data = make_sremap(MINIMAL_MANIFEST)
        with tempfile.TemporaryDirectory() as tmp:
            src = os.path.join(tmp, "test_map.sremap")
            with open(src, "wb") as handle:
                handle.write(data)
            report = c.convert_file(src, tmp)
            self.assertTrue(os.path.exists(report["output"]["path"]))
            self.assertEqual(report["mapId"], "sparkdlc:test_map")
            # re-read output container
            with open(report["output"]["path"], "rb") as handle:
                container = handle.read()
            reader = c.SparkmapReader(container)
            names = [name for name, _ln, _crc in reader.entries]
            self.assertIn("metadata.nbt", names)
            self.assertIn("region/0.0.nbt", names)
            # input unchanged
            with open(src, "rb") as handle:
                self.assertEqual(hashlib.sha256(handle.read()).hexdigest(), report["input"]["sha256"])

    def test_no_overwrite(self):
        data = make_sremap(MINIMAL_MANIFEST)
        with tempfile.TemporaryDirectory() as tmp:
            src = os.path.join(tmp, "test_map.sremap")
            with open(src, "wb") as handle:
                handle.write(data)
            report = c.convert_file(src, tmp)
            output = Path(report["output"]["path"])
            before = output.read_bytes()
            with self.assertRaises(c.ConversionError):
                c.convert_file(src, tmp)
            # the existing output must survive the refused conversion byte for byte
            after = output.read_bytes()
            self.assertEqual(before, after)

    def test_unrelated_staging_file_survives_conversion(self):
        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "map.sremap"
            src.write_bytes(make_sremap(MINIMAL_MANIFEST))
            other = Path(tmp) / ("map.sparkmap.tmp-%d" % os.getpid())
            other.write_bytes(b"unfinished work")
            c.convert_file(src, tmp)
            self.assertEqual(other.read_bytes(), b"unfinished work")

    def test_unsupported_links_never_fall_back_to_overwriting_rename(self):
        with tempfile.TemporaryDirectory() as tmp:
            src = Path(tmp) / "staged"
            src.write_bytes(b"new data")
            with patch.object(c.os, "name", "posix"), patch.object(c.os, "link", side_effect=OSError("no hard links")):
                with self.assertRaises(c.ConversionError):
                    c.atomic_commit_noclobber(str(src), str(src) + ".out")
            self.assertTrue(src.exists())

    def test_atomic_commit_never_clobbers(self):
        with tempfile.TemporaryDirectory() as tmp:
            final = os.path.join(tmp, "out.sparkmap")
            with open(final, "wb") as handle:
                handle.write(b"original-bytes")
            staging = os.path.join(tmp, "out.sparkmap.tmp-test")
            with open(staging, "wb") as handle:
                handle.write(b"new-bytes")
            with self.assertRaises(c.ConversionError):
                c.atomic_commit_noclobber(staging, final)
            self.assertEqual(Path(final).read_bytes(), b"original-bytes")
            # the failed staging file is still there for the caller's cleanup
            self.assertTrue(os.path.exists(staging))
            # The same staging file publishes to a free name.
            c.atomic_commit_noclobber(staging, final + ".free")
            self.assertEqual(Path(final + ".free").read_bytes(), b"new-bytes")

    def test_metadata_contents(self):
        data = make_sremap(MINIMAL_MANIFEST)
        with tempfile.TemporaryDirectory() as tmp:
            src = os.path.join(tmp, "test_map.sremap")
            with open(src, "wb") as handle:
                handle.write(data)
            report = c.convert_file(src, tmp)
            with open(report["output"]["path"], "rb") as handle:
                container = handle.read()
            reader = c.SparkmapReader(container)
            # locate and decode metadata via the roundtrip replayer
            entries_meta = reader.entries
            # reuse verify helper logic: reconstruct payloads
            comp_offsets = []
            off = c.SPKM_HEADER_BYTES
            for comp, unc in reader.blocks:
                comp_offsets.append(off)
                off += comp
            block_index = 0
            block_fill = 0
            payloads = {}
            for name, length, crc in entries_meta:
                if 0 < length < c.SPKM_BLOCK_TARGET and block_fill + length > c.SPKM_BLOCK_TARGET:
                    block_index += 1
                    block_fill = 0
                parts = []
                remaining = length
                while remaining > 0:
                    comp, unc = reader.blocks[block_index]
                    raw = c.zstd_decompress(reader.data[comp_offsets[block_index]:comp_offsets[block_index] + comp])
                    take = min(len(raw) - block_fill, remaining)
                    parts.append(raw[block_fill:block_fill + take])
                    remaining -= take
                    block_fill += take
                    if block_fill == c.SPKM_BLOCK_TARGET:
                        block_index += 1
                        block_fill = 0
                payloads[name] = b"".join(parts)
            metadata = c.nbt_decode(payloads["metadata.nbt"])
            self.assertEqual(metadata["MapId"], "sparkdlc:test_map")
            self.assertEqual(metadata["DataVersion"], 3955)
            self.assertEqual(metadata["TemplateSchema"], 2)
            self.assertIn("DimensionOptions", metadata)
            self.assertIn("Properties", metadata)
            self.assertAlmostEqual(metadata["MapVariables"]["playAreaMaxX"], 15.0)
            self.assertAlmostEqual(metadata["MapVariables"]["spectatorSpawnPosX"], 8.5)
            rooms = metadata["MapConfiguration"]["rooms"]
            self.assertEqual(len(rooms), 1)
            # capacity is the explicit unconfigured value: source stores none, the map must
            # stay in the pending-setup closed-for-voting state instead of passing validation
            self.assertEqual(rooms[0]["max_players"], 0)
            # unconfigured scene terrain is explicitly static, snow follows the source switch
            environment = metadata["MapConfiguration"]["sparkdlc_environment"]
            self.assertEqual(environment["motion"], "static")
            self.assertEqual(environment["snow"], "off")
            self.assertIn("SparkDLCImport", metadata)
            self.assertEqual(metadata["SparkDLCImport"]["defaultOrigin"]["x"], 100)

            # chunk contents: stone uniform section
            chunk = c.nbt_decode(payloads["region/0.0.nbt"])
            self.assertEqual(chunk["DataVersion"], 3955)
            self.assertEqual(chunk["Status"], "minecraft:full")
            self.assertEqual(chunk["yPos"], -4)
            sections = chunk["sections"]
            self.assertEqual(len(sections), 1)
            palette_names = [p["Name"] for p in sections[0]["block_states"]["palette"]]
            self.assertEqual(palette_names, ["minecraft:stone"])
            self.assertNotIn("data", sections[0]["block_states"])  # uniform sections carry no data array
            # world-anchored sections: sremap section 0 covers world y 0..15, not the chunk floor
            self.assertEqual(sections[0]["Y"], 0)
            # heightmap values are biased by the overworld minimum build height (-64):
            # the uniform stone floor fills world y 0..15, so its top is y=15 and the
            # stored value must be 15 + 1 + 64 = 80 in every column.
            ws = list(chunk["Heightmaps"]["WORLD_SURFACE"])
            values = []
            for word in ws:
                wu = word & 0xFFFFFFFFFFFFFFFF
                for slot in range(7):
                    values.append((wu >> (slot * 9)) & 0x1FF)
            values = values[:256]
            self.assertTrue(all(v == 80 for v in values),
                            "heightmap must store worldY+1-minY (got %s)" % sorted(set(values)))


if __name__ == "__main__":
    unittest.main()
