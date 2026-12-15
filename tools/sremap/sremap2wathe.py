"""Converts a StarRailExpress ``.sremap`` map package into a Wathe map for the SparkDLC server.

Output (``<out>/<id>/``), laid out like the CS maps installed on the test server (see the README):
  ``datapack/``         dimension + dimension_type (stage 1, needs a restart)
  ``stage2/maps/<id>.json``  the vote entry, added to the pack only after the map variables are set
  ``dimensions/wathe/<id>/region/*.mca``  play area at the origin, reset template at x + 1024, lobby past the play area
  ``commands.txt``      RCON lines that set the map variables
  ``report.md``         every block substitution, what was dropped, and the SRE features that do not carry over
把 StarRailExpress 的 .sremap 地图包转换为 SparkDLC 服务器可用的 Wathe 地图；输出布局与测试服上的 CS 地图一致。
"""
import argparse
import collections
import glob
import json
import math
import os
import shutil
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import anvil  # noqa: E402
import nbt  # noqa: E402
import sremap  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
TEMPLATE_SHIFT = 1024  # template = play area + 1024 x (two regions over), paste offset -1024 / 模板在游玩区 x+1024
GRAVITY = {'minecraft:sand', 'minecraft:red_sand', 'minecraft:gravel', 'minecraft:suspicious_sand',
           'minecraft:suspicious_gravel', 'minecraft:anvil', 'minecraft:chipped_anvil', 'minecraft:damaged_anvil',
           'minecraft:dragon_egg', 'minecraft:pointed_dripstone'}
GRAVITY_SUFFIX = '_concrete_powder'
KEEP_ITEM_NAMESPACES = {'minecraft', 'wathe'}
# Player-written books are removed unless --keep-books: their text is unreviewed content from another server, and at
# least one map shipped a book with sexual content involving a minor. 玩家书写的书默认删除：其文字是未经审核的外服内容。
BOOKS = {'minecraft:written_book', 'minecraft:writable_book'}


# ------------------------------------------------------------------ block rules

class Rule:
    def __init__(self, target, prop_rule, note):
        self.target = target
        self.note = note
        self.mode = prop_rule.strip() or 'drop'
        self.keep = {}    # source prop -> target prop
        self.fixed = {}   # target prop -> value
        if self.mode not in ('keep', 'drop'):
            for part in self.mode.split(','):
                part = part.strip()
                if not part:
                    continue
                if '=' in part:
                    k, v = part.split('=', 1)
                    self.fixed[k.strip()] = v.strip()
                elif '>' in part:
                    a, b = part.split('>', 1)
                    self.keep[a.strip()] = b.strip()
                else:
                    self.keep[part] = part
            self.mode = 'list'

    def apply(self, props):
        if self.mode == 'keep':
            out = dict(props)
        elif self.mode == 'drop':
            out = {}
        else:
            out = {self.keep[k]: v for k, v in props.items() if k in self.keep}
        out.update(self.fixed)
        return out


def load_rules(path):
    rules = {}
    with open(path, encoding='utf-8') as f:
        for line in f:
            if not line.strip() or line.startswith('#'):
                continue
            cols = line.rstrip('\n').split('\t')
            if cols[0] == 'source_id':
                continue
            cols += [''] * (4 - len(cols))
            rules[cols[0]] = Rule(cols[1], cols[2], cols[3])
    return rules


def load_wathe_blocks(jar):
    """Block ids Wathe registers, read from its blockstate files. 从 Wathe 的 blockstate 文件读取方块 id。"""
    with zipfile.ZipFile(jar) as z:
        return {n[len('assets/wathe/blockstates/'):-5] for n in z.namelist()
                if n.startswith('assets/wathe/blockstates/') and n.endswith('.json')}


def load_be_rules(path):
    out = {}
    if not os.path.exists(path):
        return out
    with open(path, encoding='utf-8') as f:
        for line in f:
            cols = line.rstrip('\n').split('\t')
            if len(cols) >= 2 and cols[0] and not cols[0].startswith('#') and cols[0] != 'source_id':
                out[cols[0]] = cols[1]
    return out


# ------------------------------------------------------------------ block entities

def _is_stack(c):
    return isinstance(c.get('id'), str) and ('count' in c or 'Count' in c)


def _clean_items(value, dropped, keep_books=False):
    """Renames TMM item ids to Wathe and removes item stacks from mods the server lacks; returns False to drop.
    将 TMM 物品 id 改为 Wathe，并移除服务器没有的模组物品；返回 False 表示删除该值。"""
    if isinstance(value, dict):
        if _is_stack(value):
            ns, _, path = value['id'].partition(':')
            if ns == 'trainmurdermystery':
                value['id'] = 'wathe:' + path
            elif value['id'] in BOOKS and not keep_books:
                dropped[value['id']] += 1
                return False
            elif ns not in KEEP_ITEM_NAMESPACES:
                dropped[value['id']] += 1
                return False
            # Preserve the tray flag and its removal form on kept stacks only.
            # 仅转换保留的物品堆上的餐盘标记及其移除形式。
            components = value.get('components')
            if isinstance(components, dict):
                for prefix in ('', '!'):
                    old = prefix + 'starrailexpress:from_tray_item'
                    if old in components:
                        components[prefix + 'sparkdlc:from_tray_item'] = components.pop(old)
        for k in list(value):
            if not _clean_items(value[k], dropped, keep_books):
                del value[k]
        return True
    if isinstance(value, nbt.List):
        value[:] = [v for v in value if _clean_items(v, dropped, keep_books)]
        return True
    return True


# ------------------------------------------------------------------ conversion

def convert(args):
    pkg = sremap.read(args.input)
    man = pkg.manifest
    map_id = args.id or man['id'].replace('areas_', '')
    rules = load_rules(args.blocks)
    wathe_blocks = load_wathe_blocks(args.wathe_jar)
    be_rules = load_be_rules(args.block_entities)
    out = os.path.join(args.out, map_id)
    if os.path.exists(out):
        shutil.rmtree(out)
    os.makedirs(out)

    ox, oy, oz = args.origin
    sx, sy, sz = pkg.size
    report = collections.defaultdict(collections.Counter)

    # Translate the palette once. 一次性翻译调色板。
    world = anvil.World(biome=args.biome)
    targets = []          # palette index -> (state id, target name)
    for spec in pkg.palette:
        name, props = sremap.parse_state(spec)
        ns = name.split(':', 1)[0]
        rule = rules.get(name)
        if rule is not None:
            tname, tprops = rule.target, rule.apply(props)
            report['substituted'][(name, tname, rule.note)] += 0
        elif ns == 'minecraft':
            tname, tprops = name, props
        elif ns == 'trainmurdermystery' and name.split(':', 1)[1] in wathe_blocks:
            tname, tprops = 'wathe:' + name.split(':', 1)[1], props
            report['renamed'][(name, tname)] += 0
        else:
            tname, tprops = 'minecraft:air', {}
            report['unmapped'][name] += 0
        targets.append((world.state_id(tname, tprops) if tname != 'minecraft:air' else 0, tname))

    # Place play area and template. 放置游玩区与模板。
    counts = collections.Counter()
    gravity_support = 0
    barrier = world.state_id('minecraft:barrier')
    for x, y, z, i in pkg.iter_blocks():
        sid, tname = targets[i]
        src = pkg.palette[i].split('[', 1)[0]
        counts[src] += 1
        if sid == 0:
            continue
        for dx in (0, TEMPLATE_SHIFT):
            world.set(ox + dx + x, oy + y, oz + z, sid)
    for (name, tname, note) in list(report['substituted']):
        report['substituted'][(name, tname, note)] = counts[name]
    for name in list(report['unmapped']):
        report['unmapped'][name] = counts[name]
    for key in list(report['renamed']):
        report['renamed'][key] = counts[key[0]]

    # A fake block draws the block state stored in its block entity: place that state instead.
    # 伪装方块显示其方块实体里保存的方块状态：直接放置该状态。
    fakes = 0
    for lx, ly, lz, tag in pkg.block_entities:
        state = tag.get('BlockState')
        if tag.get('id') == 'noellesroles:breaking_bridge' and isinstance(state, dict) and 'Name' in state:
            name = state['Name']
            if name.split(':', 1)[0] != 'minecraft':
                continue
            sid = world.state_id(name, dict(state.get('Properties', {})))
            for dx in (0, TEMPLATE_SHIFT):
                world.set(ox + dx + lx, oy + ly, oz + lz, sid)
            fakes += 1
    report['fake_blocks'][('noellesroles:fake_block', 'stored block state', '')] = fakes

    # Floating gravity blocks get a barrier underneath, as on the hand-built maps.
    # 悬空的重力方块下方垫屏障，与手工搭建的地图一致。
    if not args.no_gravity_support:
        for x, y, z, i in list(pkg.iter_blocks()):
            tname = targets[i][1]
            if tname in GRAVITY or tname.endswith(GRAVITY_SUFFIX):
                if y > 0 and world.get(ox + x, oy + y - 1, oz + z) == 0:
                    for dx in (0, TEMPLATE_SHIFT):
                        world.set(ox + dx + x, oy + y - 1, oz + z, barrier)
                    gravity_support += 1

    # Block entities. 方块实体。
    be_kept = collections.Counter()
    be_dropped = collections.Counter()
    items_dropped = collections.Counter()
    pos_index = {}
    for sec in pkg.sections:
        pos_index[(sec.sx, sec.sy, sec.sz)] = sec
    for lx, ly, lz, tag in pkg.block_entities:
        be_id = tag.get('id', '')
        sec = pos_index.get((lx >> 4, ly >> 4, lz >> 4))
        src_block = pkg.palette[sec.at(lx & 15, ly & 15, lz & 15)] if sec else 'minecraft:air'
        sid, tname = targets[pkg.palette.index(src_block)]
        new_id = be_rules.get(be_id)
        if new_id is None:
            ns = be_id.split(':', 1)[0]
            if ns == 'minecraft' and src_block.split('[', 1)[0] == tname:
                new_id = be_id
            elif ns == 'trainmurdermystery' and tname.startswith('wathe:'):
                new_id = 'wathe:' + be_id.split(':', 1)[1]
            else:
                new_id = 'drop'
        if new_id == 'drop' or sid == 0:
            be_dropped[be_id] += 1
            continue
        tag['id'] = new_id
        _clean_items(tag, items_dropped, args.keep_books)
        if new_id == 'minecraft:lectern' and 'Book' not in tag:
            # Its book was removed: show an empty lectern. 书已移除：显示空讲台。
            name, props = world.states[sid]
            if dict(props).get('has_book') == 'true':
                sid = world.state_id(name, dict(props, has_book='false'))
                for dx in (0, TEMPLATE_SHIFT):
                    world.set(ox + dx + lx, oy + ly, oz + lz, sid)
        be_kept[new_id] += 1
        for dx in (0, TEMPLATE_SHIFT):
            copy = nbt.read_root(nbt.write_root(tag))
            copy['x'] = nbt.Int(ox + dx + lx)
            copy['y'] = nbt.Int(oy + ly)
            copy['z'] = nbt.Int(oz + lz)
            world.add_block_entity(copy)

    # Lobby past the play area's far z edge, facing the map. 大厅放在游玩区 z 方向外侧，面朝地图。
    lobby = build_lobby(world, pkg, targets, args, sx, sz)

    # Region files. 区域文件。
    region_dir = os.path.join(out, 'dimensions', 'wathe', map_id, 'region')
    regions = world.write_regions(region_dir, args.min_y, args.height)

    # Datapack (stage 1) and vote entry (stage 2). 数据包（第一步）与投票条目（第二步）。
    settings = man.get('settings', {})
    write_datapack(out, map_id, args, settings)
    write_map_json(out, map_id, man, settings, args)
    commands = write_commands(out, map_id, man, args, lobby, sx, sy, sz)
    write_report(out, map_id, pkg, report, counts, be_kept, be_dropped, items_dropped, gravity_support,
                 regions, commands, settings, man, args)
    print('wrote', out)
    return out


def edge_ground(world, args, sx, sy, sz):
    """Highest non-barrier block along the play area's far z edge, so the lobby sits at ground level.
    游玩区 z 外缘最高的非屏障方块高度，使大厅与地面齐平。"""
    ox, oy, oz = args.origin
    barrier = world.state_id('minecraft:barrier')
    best = oy
    for x in range(ox + sx // 4, ox + 3 * sx // 4):
        for y in range(oy + sy - 1, oy - 1, -1):
            sid = world.get(x, y, oz + sz - 1)
            if sid and sid != barrier:
                best = max(best, y)
                break
    return best


def build_lobby(world, pkg, targets, args, sx, sz):
    ox, oy, oz = args.origin
    width, depth, height = args.lobby_size
    x0 = ox + sx // 2 - width // 2
    z0 = oz + sz + args.lobby_gap
    floor_y = (oy + args.lobby_floor) if args.lobby_floor is not None else edge_ground(world, args, sx, pkg.size[1], sz)
    floor = world.state_id('minecraft:smooth_sandstone')
    rim = world.state_id('minecraft:cut_sandstone')
    light = world.state_id('minecraft:sea_lantern')
    wall = world.state_id('minecraft:barrier')
    glass = world.state_id('minecraft:glass')
    for x in range(x0 - 1, x0 + width + 1):
        for z in range(z0 - 1, z0 + depth + 1):
            edge = x in (x0 - 1, x0 + width) or z in (z0 - 1, z0 + depth)
            inner_x, inner_z = x - x0, z - z0
            if edge:
                world.set(x, floor_y, z, rim)
                for y in range(floor_y + 1, floor_y + height + 1):
                    # The side facing the map is glass so the lobby looks onto it. 面向地图的一侧用玻璃。
                    world.set(x, y, z, glass if z == z0 - 1 and y <= floor_y + 3 else wall)
            else:
                world.set(x, floor_y, z, light if inner_x % 6 == 3 and inner_z % 6 == 3 else floor)
            world.set(x, floor_y + height + 1, z, wall)
    centre = (x0 + width / 2.0, floor_y + 1, z0 + depth / 2.0)
    return {
        'spawn': centre,
        'ready_min': (float(x0), float(floor_y + 1), float(z0)),
        'ready_max': (float(x0 + width), float(floor_y + height), float(z0 + depth)),
    }


def write_datapack(out, map_id, args, settings):
    root = os.path.join(out, 'datapack')
    dim_dir = os.path.join(root, 'data', 'wathe', 'dimension')
    type_dir = os.path.join(root, 'data', 'wathe', 'dimension_type')
    os.makedirs(dim_dir)
    os.makedirs(type_dir)
    with open(os.path.join(root, 'pack.mcmeta'), 'w', encoding='utf-8') as f:
        json.dump({'pack': {'pack_format': 48, 'description': 'Wathe map %s (converted from StarRailExpress)' % map_id}},
                  f, ensure_ascii=False, indent=2)
    dim_type = {
        'ultrawarm': False, 'natural': True, 'piglin_safe': False, 'respawn_anchor_works': False,
        'bed_works': True, 'has_raids': False, 'has_skylight': True, 'has_ceiling': False,
        'coordinate_scale': 1.0, 'ambient_light': 0.0, 'logical_height': args.height,
        'effects': 'minecraft:overworld', 'infiniburn': '#minecraft:infiniburn_overworld',
        'min_y': args.min_y, 'height': args.height,
        'monster_spawn_light_level': {'type': 'minecraft:uniform', 'min_inclusive': 0, 'max_inclusive': 7},
        'monster_spawn_block_light_limit': 0,
    }
    if not settings.get('daylightCycle', False):
        dim_type['fixed_time'] = int(settings.get('time', 6000)) % 24000
    with open(os.path.join(type_dir, map_id + '.json'), 'w', encoding='utf-8') as f:
        json.dump(dim_type, f, indent=2)
    dim = {'type': 'wathe:' + map_id,
           'generator': {'type': 'minecraft:flat', 'settings': {
               'features': False, 'lakes': False, 'biome': args.biome,
               'layers': [{'block': 'minecraft:air', 'height': 1}]}}}
    with open(os.path.join(dim_dir, map_id + '.json'), 'w', encoding='utf-8') as f:
        json.dump(dim, f, indent=2)
    zpath = os.path.join(out, 'wathe_map_%s.zip' % map_id)
    with zipfile.ZipFile(zpath, 'w', zipfile.ZIP_DEFLATED) as z:
        for base, _, files in os.walk(root):
            for name in files:
                full = os.path.join(base, name)
                z.write(full, os.path.relpath(full, root).replace(os.sep, '/'))


def write_map_json(out, map_id, man, settings, args):
    ox, oy, oz = args.origin
    vote = man.get('vote', {})
    max_players = int(vote.get('maxCount', 100)) if int(vote.get('maxCount', 100)) > 0 else 100
    rooms = []
    positions = man.get('roomPositions', {})
    per_room = max(1, math.ceil(max_players / max(1, len(positions))))
    for key in sorted(positions, key=lambda k: int(k) if k.isdigit() else k):
        p = positions[key]
        rooms.append({'name': '房间 %s' % key, 'max_players': per_room,
                      'spawn_points': [{'x': ox + p['x'], 'y': oy + p['y'], 'z': oz + p['z'],
                                        'yaw': 0.0, 'pitch': 0.0}]})
    enh = {'rooms': rooms,
           'jump': {'allowed': bool(settings.get('canJump', True))}}
    if settings.get('fogEnabled'):
        end = float(settings.get('fogEnd', 96.0))
        enh['fog'] = {'start': round(end / 3, 1), 'end_moving': end, 'end_stationary': end}
    gravity = float(settings.get('gravityModifier', 0.0) or 0.0)
    if gravity:
        enh['gravity'] = {'gravity_multiplier': gravity}
    entry = {
        'dimension': 'wathe:' + map_id,
        'display_name': vote.get('displayName') or map_id,
        'description': vote.get('description', ''),
        'min_players': max(0, int(vote.get('minCount', 0))),
        'max_players': max_players,
        'enhancements': enh,
    }
    path = os.path.join(out, 'stage2', 'data', 'wathe', 'maps')
    os.makedirs(path)
    with open(os.path.join(path, map_id + '.json'), 'w', encoding='utf-8') as f:
        json.dump(entry, f, ensure_ascii=False, indent=2)


def _v(*xs):
    # Vec3 arguments centre whole x/z numbers, so always write one decimal. Vec3 参数会把整数居中，故总写小数。
    return ' '.join('%.1f' % x for x in xs)


def write_commands(out, map_id, man, args, lobby, sx, sy, sz):
    ox, oy, oz = args.origin
    pre = 'execute in wathe:%s run wathe:mapVariables set ' % map_id
    sp = man.get('spectatorSpawnPos') or {'x': sx / 2, 'y': sy, 'z': sz / 2, 'yaw': 0, 'pitch': 60}
    play = man.get('playArea') or {'minX': 0, 'minY': 0, 'minZ': 0, 'maxX': sx - 1, 'maxY': sy - 1, 'maxZ': sz - 1}
    lines = [
        pre + 'spawnPosition %s 180.0 0.0' % _v(*lobby['spawn']),
        pre + 'readyArea %s %s' % (_v(*lobby['ready_min']), _v(*lobby['ready_max'])),
        pre + 'spectatorSpawnPosition %s %.1f %.1f' % (_v(ox + sp['x'], oy + sp['y'], oz + sp['z']),
                                                    sp.get('yaw', 0.0), sp.get('pitch', 0.0)),
        pre + 'playArea %s %s' % (_v(ox + play['minX'], oy + play['minY'], oz + play['minZ']),
                                  _v(ox + play['maxX'] + 1, oy + play['maxY'] + 1, oz + play['maxZ'] + 1)),
        pre + 'resetTemplateArea %s %s' % (_v(ox + TEMPLATE_SHIFT, oy, oz),
                                           _v(ox + TEMPLATE_SHIFT + sx - 1, oy + sy - 1, oz + sz - 1)),
        pre + 'resetPasteOffset %d 0 0' % -TEMPLATE_SHIFT,
        pre + 'playAreaOffset 0 0 0',
        pre + 'gameModeAndMapEffect wathe:murder wathe:generic',
    ]
    with open(os.path.join(out, 'commands.txt'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines) + '\n')
    return lines


def write_report(out, map_id, pkg, report, counts, be_kept, be_dropped, items_dropped, gravity_support,
                 regions, commands, settings, man, args):
    total = sum(counts.values())
    lines = ['# %s — converted from %s' % (map_id, os.path.basename(args.input)), '',
             '- Source: `%s`, %s×%s×%s, %d non-air blocks, palette %d, SHA-256 %s…' % (
                 man.get('id'), *pkg.size, total, len(pkg.palette), pkg.sha256[:16]),
             '- Vote: %s — %s' % (man.get('vote', {}).get('displayName'), man.get('vote', {}).get('description')),
             '- Play area at %s; template at x + %d; regions: %s' % (
                 tuple(args.origin), TEMPLATE_SHIFT, ', '.join(os.path.basename(r) for r in regions)),
             '- Floating gravity blocks given a barrier underneath: %d' % gravity_support, '',
             '## Substituted blocks', '', '| SRE block | becomes | count | note |', '|---|---|---|---|']
    for (name, tname, note), c in sorted(report['substituted'].items(), key=lambda kv: -kv[1]):
        if c:
            lines.append('| `%s` | `%s` | %d | %s |' % (name, tname, c, note))
    renamed = [(k, c) for k, c in report['renamed'].items() if c]
    lines += ['', '## Renamed to Wathe (same block): %d kinds, %d blocks' % (len(renamed), sum(c for _, c in renamed)),
              '', ', '.join('`%s`' % k[0].split(':', 1)[1] for k, _ in sorted(renamed, key=lambda kv: -kv[1]))]
    for (name, what, _), c in report['fake_blocks'].items():
        lines += ['', '- `%s` × %d placed as the %s' % (name, c, what)]
    lines += ['', '## Unmapped (became air)', '']
    unmapped = [(n, c) for n, c in report['unmapped'].items() if c]
    lines += ['- `%s` × %d' % kv for kv in sorted(unmapped, key=lambda kv: -kv[1])] or ['- none']
    lines += ['', '## Block entities', '', '- kept: ' + ', '.join('%s × %d' % kv for kv in be_kept.most_common()),
              '- dropped: ' + (', '.join('%s × %d' % kv for kv in be_dropped.most_common()) or 'none'),
              '- items removed from containers: ' + (
                  ', '.join('%s × %d' % kv for kv in items_dropped.most_common()) or 'none'), '',
              '## Not carried over (no Wathe equivalent)', '']
    lost = []
    for key in ('meetingEnabled', 'bodyMeetingEnabled', 'bellMeetingEnabled', 'minigameQuestEnabled',
                'halloweenEventEnabled', 'planeCrashEventEnabled', 'sandEnabled', 'snowEnabled'):
        if settings.get(key):
            lost.append(key)
    if settings.get('customMapFeatures'):
        lost.append('customMapFeatures %s' % settings['customMapFeatures'])
    if settings.get('mapStatusBar') not in (None, '', 'NONE'):
        lost.append('mapStatusBar %s' % settings['mapStatusBar'])
    if settings.get('sceneInsideSound') or settings.get('sceneOutsideSound'):
        lost.append('ambience %s / %s' % (settings.get('sceneInsideSound'), settings.get('sceneOutsideSound')))
    lost.append('%d task points, %d reset points, minigames %s' % (
        len(man.get('taskPoints', [])), len(man.get('resetPoints', [])), man.get('availableMinigameIds')))
    lost.append('entities (item frames, armor stands, displays): an .sremap stores none')
    lines += ['- ' + x for x in lost]
    lines += ['', '## Map variables (commands.txt)', '', '```'] + commands + ['```', '']
    with open(os.path.join(out, 'report.md'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(lines))


def main():
    p = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    p.add_argument('input', help='.sremap file')
    p.add_argument('--id', help='Wathe map / dimension id (default: the package id without "areas_")')
    p.add_argument('--out', required=True, help='output folder')
    p.add_argument('--origin', type=int, nargs=3, default=(0, 0, 0), metavar=('X', 'Y', 'Z'),
                   help='world position of the play area corner (default 0 0 0)')
    p.add_argument('--min-y', type=int, default=0)
    p.add_argument('--height', type=int, default=256)
    p.add_argument('--biome', default='minecraft:plains')
    p.add_argument('--lobby-size', type=int, nargs=3, default=(31, 17, 5), metavar=('W', 'D', 'H'))
    p.add_argument('--lobby-gap', type=int, default=8, help='blocks between play area and lobby')
    p.add_argument('--lobby-floor', type=int, default=None,
                   help='lobby floor height above the origin (default: ground height at the map edge)')
    p.add_argument('--blocks', default=os.path.join(HERE, 'block-map.tsv'))
    p.add_argument('--block-entities', default=os.path.join(HERE, 'block-entity-map.tsv'))
    p.add_argument('--no-gravity-support', action='store_true')
    p.add_argument('--keep-books', action='store_true',
                   help='keep player-written books (removed by default: unreviewed text from another server)')
    jars = sorted(glob.glob(os.path.join(HERE, '..', '..', 'libs', 'wathe-*.jar')))
    p.add_argument('--wathe-jar', default=jars[-1] if jars else None, required=not jars,
                   help='Wathe jar whose blocks TMM blocks are renamed to (default: libs/wathe-*.jar)')
    convert(p.parse_args())


if __name__ == '__main__':
    main()
