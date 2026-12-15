# sremap → Wathe map converter

Turns a StarRailExpress `.sremap` map package into a Wathe map for our server: a dimension datapack, region files and
the map-variable commands. Plain Python 3, no dependencies. The `.sremap` reader is our own implementation of the
format (SRE itself is GPL-3.0; no SRE code is copied).

把 StarRailExpress 的 `.sremap` 地图包转换为本服 Wathe 地图（维度数据包、区域文件、地图变量命令）。

```powershell
python tools/sremap/sremap2wathe.py C:\path\areas_shamo.sremap --out C:\path\out
```

Useful options: `--id` (default: the package id without `areas_`), `--lobby-floor Y` (lobby floor height relative to
the origin; default: ground height at the play area's far z edge), `--keep-books` (player-written books are removed by
default because their text is unreviewed content from another server), `--wathe-jar` (default `libs/wathe-*.jar`,
used to check which `trainmurdermystery:` blocks Wathe still has).

## Output (`<out>/<id>/`)
- `wathe_map_<id>.zip` / `datapack/`: `dimension` + `dimension_type` (void generator, fixed time when the source map
  had its daylight cycle off).
- `dimensions/wathe/<id>/region/`: the play area at the origin, its reset template at x + 1024, and a barrier-walled
  lobby past the play area's far z edge with a glass wall facing the map.
- `stage2/data/wathe/maps/<id>.json`: the vote entry (rooms and spawn points, fog, jump, gravity).
- `commands.txt`: `wathe:mapVariables` lines (spawn, ready area, spectator spawn, play area, reset template / offset,
  game mode).
- `report.md`: every block substitution with counts, dropped block entities and items, and what does not carry over.

## Installing (two stages, as for every Wathe map)
1. Stop the server. Put `wathe_map_<id>.zip` in `world/datapacks/` and copy `dimensions/wathe/<id>` into
   `world/dimensions/wathe/`. Start the server.
2. Run every line of `commands.txt` (console or RCON).
3. Only now add `stage2/data/wathe/maps/<id>.json` to a datapack and `/reload`. A map in the vote list before its
   variables are set sends players to an unconfigured dimension.

## Mapping tables
- `block-map.tsv`: `source_id  target_id  property_rule  note`. The rule is `keep`, `drop`, or a comma list of
  `old>new` renames and `name=value` constants. Blocks not in the table: `minecraft:*` pass through,
  `trainmurdermystery:x` becomes `wathe:x` when Wathe has it, anything else becomes air and is listed in the report.
- `block-entity-map.tsv`: `source_id  target_id`, or `drop`.

## What is lost
SRE meetings, thirst, traps, lasers, the big map, ambience, task points and minigames have no Wathe counterpart.
A `.sremap` stores no entities (item frames, armor stands, displays). SRE lights become vanilla look-alikes, so they
stay lit in a Wathe blackout. Items from mods we do not run are removed from containers.
