# tools/unify — the unification scripts / 统一化脚本

Three passes are scripted here: the stage-1 package move (`move_packages.py`, first part of this file), the stage-2a
namespace rename (`rename_namespace.py`, second part) and the stage-3 class and mixin member rename
(`rename_classes.py`, "One vocabulary" in the third part); two smaller stage-3 scripts follow them (`move_mixins.py`,
"No twins"; `rename_identifiers.py`, "One name"). Statements of the first part describe the tree as stage 1 left
it: "no id or namespace changed" was true until stage 2a.
这里有三次脚本化改造：第一阶段的包搬迁（`move_packages.py`，本文件第一部分）、第二阶段 a 的命名空间改名
（`rename_namespace.py`，第二部分）以及第三阶段的类与 mixin 成员改名（`rename_classes.py`，第三部分的“统一词汇”）；其后还有两个较小的
第三阶段脚本（`move_mixins.py`，“没有双胞胎”；`rename_identifiers.py`，“统一名字”）。前半部分描述的是第一阶段结束时的代码树：“id 与命名空间没有变化”在第二阶段 a 之前成立。

# Stage 1 — the package move / 第一阶段：包搬迁

Stage 1 of the "one real mod" restructure: every Java class left the five legacy module packages
(`dev.caecorthus.sparkdlc.{factionapi,strength,traits,witch,assist}`) for a layout organised by function, and the
nine mixin configs became two. It is a pure move: no class was renamed or merged, and no registry id, packet id,
lang key, asset or data namespace, config file name or command name changed.

“真正融合成一个 mod”重构的第一阶段：所有 Java 类离开五个旧模块包，搬到按功能组织的布局；九个 mixin 配置合并为两个。
这是纯搬迁：没有类被重命名或合并，注册 id、数据包 id、语言键、资源与数据命名空间、配置文件名和命令名都没有变化。

## Files / 文件

| File | Content |
| --- | --- |
| `move_packages.py` | the script / 脚本 |
| `package-map.tsv` | the map: old package prefix (+ class-name regex) -> new package prefix / 包映射 |
| `file-moves.tsv` | generated manifest: old path, new path, old and new class name, source root, phase / 生成的清单 |
| `src/test/.unify-file-moves.tsv` | the same for the local-only tests (not in this repository) / 本地测试的清单（不在本仓库） |
| `applied-phases.txt` | the phases that were applied (`src/test/.unify-applied-phases.txt` for the tests) / 已执行的阶段 |

Base commit of the move: `0f7f6db71` (main repository), `0b83061` (local tests).
搬迁的基准提交：主仓库 `0f7f6db71`，本地测试 `0b83061`。

## Running it / 运行

```bash
python3 tools/unify/move_packages.py plan                   # manifest + checks, changes nothing else
python3 tools/unify/move_packages.py apply --phase code     # non-mixin classes, fabric.mod.json entrypoints
python3 tools/unify/move_packages.py apply --phase mixins   # mixin classes, the two merged configs
python3 tools/unify/move_packages.py apply --phase tooling  # gradle/verify, build.gradle, tools, config, docs
python3 tools/unify/move_packages.py apply --phase tests    # local-only src/test (JUnit, Strength Java and Python)
```

Each phase is deterministic and idempotent, and an applied phase is recorded and skipped on the next run
(`--force` overrides). The record matters after the move: `file-moves.tsv` is now the only place that says which
legacy module a file came from. It is history, read by the scripts of this directory only: no verify task and no test
takes its subject from it any more (see "Verify without former modules" below), because it is a snapshot and a file
added after the move is in no legacy module. Its LEGACY module and package names are deliberate and must not be
rewritten again. Files are moved with a plain rename (git records it as a rename
because only `package`, `import` and fully-qualified names change), so `git log --follow` keeps working.
`plan` fails on a class-name collision, on a mixin outside the two merged config packages (or an ordinary class
inside one), on a client class outside `client.*`, and when a legacy client mixin plugin names a mixin that its
former config did not list.

每个阶段都是确定且幂等的；已执行的阶段会被记录，再次运行时跳过（`--force` 可强制执行）。搬迁之后这份记录很重要：
`file-moves.tsv` 是唯一还记录“文件来自哪个旧模块”的地方。它是历史记录，只供本目录的脚本读取：任何校验任务与测试都不再从中
取得检查对象（见下文“校验不再按旧模块划分”），因为它只是一份快照，搬迁之后新增的文件不属于任何旧模块。其中的旧模块名、
旧包名是有意保留的，不能再次改写。
文件用普通重命名移动（只改 `package`、`import` 和全限定名，git 会识别为重命名），
`git log --follow` 仍然可用。出现类名冲突、mixin 落在两个合并配置包之外（或普通类落在其中）、客户端类落在 `client.*`
之外，或旧客户端 mixin 插件点名了不属于其原配置的 mixin 时，`plan` 会失败。

## The map / 映射

`package-map.tsv` started as the survey's `3-package-map.tsv` (548 rules). The longest `old_prefix` wins; a rule
with a `class_filter` applies to that exact package only and beats the plain rule of the same package. A test in a
package that the map splits follows the production classes it uses without an import.

`package-map.tsv` 以调研得到的 `3-package-map.tsv`（548 条规则）为起点。最长的 `old_prefix` 优先；带 `class_filter`
的规则只作用于该包本身，并优先于同包的普通规则。测试所在的包被拆分时，测试跟随它不经 import 直接使用的生产类。

### Corrections to the survey map / 对调研映射的修正

1. **Team Jiahao is its own role category** (owner decision). `corruptcop`, `insider`, `sphinxhao` and `sniper`
   land in `role.jiahao.<role>` instead of `role.neutral.<role>`, and so do their mirrors under `client.role`,
   `mixin.role` and `client.mixin.role` (11 rules changed, 3 rules added for `witch.roles.neutral.{insider,
   sphinxhao,sniper}`). The map has no class-name rule for these roles, and nothing else about them changes: the
   faction id is still `sparkwitch:jiahao`.
   **嘉豪阵营是独立的职业类别**（所有者决定）。`corruptcop`、`insider`、`sphinxhao`、`sniper` 落在 `role.jiahao.<职业>`
   而不是 `role.neutral.<职业>`，`client.role`、`mixin.role`、`client.mixin.role` 下的镜像包同样处理（修改 11 条规则，
   为 `witch.roles.neutral.{insider,sphinxhao,sniper}` 新增 3 条）。映射里没有针对这些职业的类名规则，其余一切不变：
   阵营 id 仍是 `sparkwitch:jiahao`。
2. **Three test-only packages got rules**: `witch.client.wraith` -> `client.role.special.wraith`, `witch.lang` ->
   `lang`, `witch.testsupport` -> `testsupport` (the survey map only covered production packages).
   **三个只有测试的包补了规则**（调研映射只覆盖生产代码的包）。
3. The columns `order`, `files` and `collisions` were dropped; the script computes them.
   去掉了 `order`、`files`、`collisions` 三列，由脚本计算。

No rule had to change for package-private access, and no visibility was widened.
没有规则因包私有访问而调整，也没有放宽任何可见性。

## What the script rewrites / 脚本改写的内容

- `package` lines; `import` lines and every other fully-qualified name in code, comments, Javadoc and strings, in
  dotted form, slashed form (`dev/caecorthus/sparkdlc/...`, with or without `src/<set>/java/`, `.java`, `.class`,
  `$Inner`) and regex-escaped form.
- Imports that a split package makes necessary: a class that shared a package with another one and no longer
  does gets an `import` for it.
- `fabric.mod.json` (entrypoints, the mixin config list), the two merged mixin configs (lists concatenated in the
  former `fabric.mod.json` order; the common config is listed first), text resources that name a class.
- Old directories: a directory maps to the common ancestor of everything that was below it (a module root maps to
  the source-set package root), so a root constant plus relative pieces keeps resolving.
- Module-relative pieces in strings, comments and backticked doc text: `roles/civilian/bear/X.java`,
  `mixin/seeker/`, `compat/SparkTraitsSeekerBridge`, `bear.RicochetKillPlayerMixin`, `"X.java"` next to a
  directory constant, `.resolve("seeker")` below a root the same file names. A piece is rewritten only when it
  matches exactly one production file or directory (after narrowing by the modules and source sets the file
  names); ambiguous pieces are left alone and logged.
- A `package` line inside a stub source kept in a test string follows the class the stub declares.
- Config-relative mixin names: dotted entries, entries that carry JSON quotes (`\"FooMixin\"`), package-prefix
  literals (`"bear."`), and in `gradle/verify/*.gradle` every whole-literal mixin name. The nine config file names.

## What it cannot rewrite / 脚本无法改写的内容

These stay as they were and fail loudly in the tests that use them / 这些保持原样，使用它们的测试会明确失败：

- names built at run time (`MAIN + "mixin/" + name + ".java"`, `"dev/.../mixin/" + name + ".class"`);
- a bare `"FooMixin"` that one test uses both as a config entry and as a file name;
- order, adjacency and "tail of the list" assertions on a merged mixin list;
- scans of a former module root (the scan now covers the whole tree) and rules about boundaries between the
  former modules: their intent has to be restated for the new layout or retired.

It leaves alone on purpose: `tools/fusion/**` (documents the legacy history rewrite), `AGENTS.md` (the project's
instruction file, edited by its owner), `docs/local/**`, lines that name a path at an old commit (`git show`),
legacy namespaces and ids everywhere.
有意不动的内容：`tools/fusion/**`（记录旧历史的改写方式）、`AGENTS.md`（项目指令文件，由所有者修改）、`docs/local/**`、
引用旧提交路径的行（`git show`），以及所有旧命名空间和 id。

# Stage 2a — one namespace `sparkdlc` / 第二阶段 a：统一命名空间 `sparkdlc`

Owner decision (2026-11-19): everything players, packs and saves can see moves to the namespace `sparkdlc`. The five
legacy namespaces (`sparkfactionapi`, `sparkstrength`, `sparktraits`, `sparkwitch`, `sparkassist`) stop being
namespaces; old names keep working only through an explicit compatibility layer, which is stage 2b and is NOT part
of this stage. This stage adds no alias and no fallback for an old name.

所有者决定（2026-11-19）：玩家、资源包和存档能看到的一切都迁到命名空间 `sparkdlc`。五个旧命名空间不再是命名空间；旧名字只
通过显式的兼容层继续有效，那是第二阶段 b 的工作，不属于本阶段。本阶段不为任何旧名字添加别名或回退。

## Files / 文件

| File | Content |
| --- | --- |
| `rename_namespace.py` | the script / 脚本 |
| `namespace-overrides.tsv` | hand-written: exceptions to "same path under `sparkdlc`" (collisions, kept legacy ids, dropped lang keys) / 手写：“同路径”规则的例外 |
| `namespace-keep.tsv` | hand-written: files and lines that keep a legacy name on purpose / 手写：有意保留旧名字的文件和行 |
| `id-inventory.tsv` | input: every id of the mod with its kind, taken before the rename / 输入：改名前的全部 id 及其种类 |
| `legacy-ids.tsv` | generated: kind, old id, new id, note; the table stage 2b works from / 生成：种类、旧 id、新 id、备注，供第二阶段 b 使用 |
| `resource-moves.tsv` | generated: old path, new path of every moved or merged resource file / 生成：每个被移动或合并的资源文件的新旧路径 |
| `applied-phases.txt` | also records the applied phases of this script (`ns-main`, `ns-tooling`; `ns-tests` in `src/test/.unify-applied-phases.txt`) / 同时记录本脚本已执行的阶段 |

Base commit of the rename: `2b06cf0fe` (main repository), `a11e627` (local tests).
改名的基准提交：主仓库 `2b06cf0fe`，本地测试 `a11e627`。

## Running it / 运行

```bash
python3 tools/unify/rename_namespace.py plan                  # checks + legacy-ids.tsv, changes nothing else
python3 tools/unify/rename_namespace.py apply --phase main     # resources, production and gametest sources
python3 tools/unify/rename_namespace.py apply --phase tooling  # gradle/verify, config, tools/payload_policy.py, docs
python3 tools/unify/rename_namespace.py apply --phase tests    # local-only src/test (JUnit, Strength Java and Python)
python3 tools/payload_policy.py generate --repo .              # after the tooling phase (one class since stage 3)
```

A phase is deterministic, and an applied phase is recorded and skipped on the next run (`--force` overrides; on a
renamed tree a second run finds nothing to rewrite). `--report FILE` lists every token the phase left alone, with
its context. `plan` and every `apply` rewrite `legacy-ids.tsv` from `id-inventory.tsv` and the override table, and
fail when two ids of one kind would become the same new id without a "merged" note.
每个阶段都是确定的；已执行的阶段会被记录并在下次运行时跳过（`--force` 可强制；在已改名的代码树上再次运行不会再改写任何内容）。
`--report FILE` 列出该阶段未改写的每个记号及其上下文。`plan` 与每次 `apply` 都会根据 `id-inventory.tsv` 和例外表重新生成
`legacy-ids.tsv`；同一种类的两个 id 会变成同一个新 id 且没有 “merged” 备注时失败。

## The rule / 规则

**Same path under `sparkdlc`**, for every kind of name. The script does not replace the bare word: it looks at each
occurrence of a namespace word and decides by its form.
**同路径改到 `sparkdlc` 下**，适用于所有种类的名字。脚本不是替换裸词，而是逐个查看命名空间词的出现位置，按其形式判断。

| Form | Example | Result |
| --- | --- | --- |
| id | `"sparkwitch:prophet"`, `sparkwitch:forceAbility` (command) | `sparkdlc:prophet`, `sparkdlc:forceAbility` |
| two-argument id | `Identifier.of("sparkwitch", "prophet")` | `Identifier.of("sparkdlc", "prophet")` |
| helper | `SparkWitch.id("prophet")` | unchanged: the five `MOD_ID` constants are bare literals and become `"sparkdlc"` |
| bare literal | `"sparkwitch"` (namespace argument, logger name, guidebook source, required mod of a Ponder demo) | `"sparkdlc"`; `List.of("sparkdlc", "sparkdlc")` is reduced to one entry |
| key segment | `hud.sparkwitch.x`, `replay.sparkfactionapi.role_changed.cause.sparkwitch.x` | every segment replaced |
| key or file starting with the namespace | `sparkassist.ponder.x`, `sparkwitch.command.setmana`, `sparkassist.json` | `sparkdlc.…` |
| prefixed string id | `sparkstrength_m67`, the bare prefix `"sparkwitch_"` | `sparkdlc_m67`, `"sparkdlc_"` |
| path segment | `assets/sparkwitch/…`, `guidebook_plates/sparktraits/…`, `"sparkwitch/civ_tray_cabin"` | `sparkdlc` |
| config file name | `sparkwitch-client.json` | `sparkdlc-client.json` |

Left alone / 不改写:

| Form | Example | Why |
| --- | --- | --- |
| mixin member prefix | `sparkwitch$tick` | Java member name; a later stage renames them (14 names would clash) / Java 成员名，留给后续阶段 |
| Java code outside strings and comments | `sparkwitch("tarot_reader")` | identifiers are not ids / 标识符不是 id |
| package or class path | `dev.caecorthus.sparkwitch.x`, `annina.sparkstrength`, `…/mixin/compat/sparkstrength/X.class` | pre-fusion and legacy packages are history / 融合前与旧包是历史 |
| legacy mixin config name | `sparkassist.mixins.json` | the nine names are checked as "gone" / 用于检查九个旧配置已不存在 |
| package fragment, system property | `sparktraits.impl`, `-Dsparkassist.decorDebug`, `sparktraits.debugCautiousSound` | not ids; developer switches keep their names / 不是 id；开发开关保留原名 |
| CamelCase data key | `sparktraitsConscienceGas` | private NBT field name; renamed by hand on 2026-11-20 ("One name", saved-data names) / 私有 NBT 字段名；2026-11-20 手工改名 |
| prose | "the sparkwitch module", `` `sparkwitch` `` in backticks | a sentence about a legacy mod stays readable / 关于旧模组的句子保持可读 |

Resources: `assets/<ns>/**` and `data/<ns>/**` move to `sparkdlc` in the same source set (`git mv`); the namespace
folders inside the guidebook and Ponder trees (`guidebook_plates/<ns>/`, `guidebook/*/<ns>/`, `ponder/<ns>/`) and
the post shader programs `assets/minecraft/shaders/program/<ns>_*` follow. The six lang files per locale become
`src/main/resources/assets/sparkdlc/lang/{en_us,zh_cn}.json` (the assist file leaves the client source set: one jar
path may not exist in both), entries grouped by former file in the order sparkdlc, factionapi, strength, traits,
witch, assist; the three `sounds.json` become `assets/sparkdlc/sounds.json`. The merge is done on the text, so
values keep their escapes. `plan` fails when two files would land on one path.
资源：`assets/<ns>/**` 与 `data/<ns>/**` 在原源码集内移到 `sparkdlc`（`git mv`）；指南与 Ponder 目录内按命名空间分的文件夹以及
`assets/minecraft/shaders/program/<ns>_*` 后处理着色器随之改名。每种语言的六个语言文件合并为
`src/main/resources/assets/sparkdlc/lang/{en_us,zh_cn}.json`（assist 的语言文件离开客户端源码集：同一个 jar 路径不能同时存在于
两个源码集），条目按原文件分组，顺序为 sparkdlc、factionapi、strength、traits、witch、assist；三个 `sounds.json` 合并为
`assets/sparkdlc/sounds.json`。合并在文本层面进行，值的转义保持不变。两个文件会落到同一路径时 `plan` 失败。

## Exceptions / 例外

Collisions (`namespace-overrides.tsv`) / 冲突：

| Old | New | Why |
| --- | --- | --- |
| item groups `sparkstrength:items`, `sparkwitch:items` | one tab `sparkdlc:items`, title `itemGroup.sparkdlc.items` = "SparkDLC" | merged by hand before the rename (`SparkDlcItemGroups`): SparkStrength's entries, then SparkWitch's / 改名前手工合并 |
| payloads `sparktraits:server_confirm`, `sparkwitch:server_confirm` | one `sparkdlc:server_confirm` | one handshake since stage 3 ("one wire"); `sparkdlc:trait_server_confirm` and `sparkdlc:witch_server_confirm` in between / 第三阶段起只有一个握手 |
| login channels `*:version_check` | one `sparkdlc:version_check` | one handshake since stage 3; `sparkdlc:faction_version_check`, `trait_version_check`, `witch_version_check` in between; the old channels are retired, nothing listens on them / 旧频道已退役，不再监听 |
| component keys `sparktraits:world`, `sparkwitch:world` | `sparkdlc:trait_world`, `sparkdlc:witch_world` | two component classes / 两个组件类 |
| `key.sparkwitch.secondary_skill` | `key.sparkdlc.role_skill_2` | `key.sparkstrength.secondary_skill` takes `key.sparkdlc.secondary_skill`; texts unchanged / 文本不变 |
| `guidebook.sparkassist.source_name.{sparkwitch,sparktraits,sparkassist}` | one `guidebook.sparkdlc.source_name.sparkdlc` | the assist text ("Spark DLC") stays / 保留 assist 的文本 |
| `modmenu.*Translation.sparkwitch` | dropped | the `sparkdlc` pair exists / 已有 `sparkdlc` 的一对 |
| `gui.{sparktraits,sparkwitch}.inventory.more` | one key | same text / 文本相同 |

Legacy names kept on purpose / 有意保留的旧名字：

- `fabric.mod.json` `provides` and `SparkDlcModule`: the five legacy mod ids. `isModLoaded("sparkwitch")` still
  answers; the event volume rows of the settings screen (`EventVolumeRows`) keep them as the mod a row belongs to.
  They are not shown: a row that resolves to the SparkDLC container has no "From ..." line (stage 3, "one name").
  `provides` 与 `SparkDlcModule`：五个旧 mod id；设置界面的事件音量行继续用它们记录该行所属的模组，但不再显示：
  解析到 SparkDLC 容器的行没有「来自……」一行（第三阶段“一个名字”）。
- The legacy filters that predate the rename: `RetiredTraitIds`, `RoundRules.LEGACY_WRAITH`. The former
  `WraithLegacyRoleIds` and `LegacyWraithPlayerComponent` / `LegacyWraithRoundComponent` (the migration of the
  Wraith data saved under `sparktraits:`) were folded into the stage-2b saved-data migration
  (`legacy.LegacySavedData`): they are now the `legacy_role_alias` and `component_fallback` rows of
  `legacy-ids.tsv`. 改名之前就有的旧数据过滤；原先的冤魂旧数据迁移已并入第二阶段 b 的存档迁移，成为对照表中的
  `legacy_role_alias` 与 `component_fallback` 行。
- Private data field names (`private_data_name` rows of `legacy-ids.tsv`): NBT and item custom-data keys, a command
  tag, two scoreboard team names. Renaming one needed its own migration; they were renamed on 2026-11-20 with one
  (stage 3, "One name", saved-data names). 私有数据字段名；需要单独的迁移，已于 2026-11-20 连同迁移一起改名。
- The three misspelt command aliases of SparkStrength (`sparkstength:voteTime`, `sparkStrength:detectiveCaseLimit`,
  `sparkStrength:tabletChatInterval`). SparkStrength 的三个拼写别名命令。
- `tools/fusion/**`, `package-map.tsv`, `file-moves.tsv`, `move_packages.py`, `docs/*/DOWNSTREAM_MIGRATION_NOTES.md`,
  `docs/factionapi/SPARK_MOD_FEATURES.md`, `AGENTS.md`: history, or edited by the owner. 历史文档，或由所有者修改。
- In `gradle/verify/*.gradle` and `tools/payload_policy.py` a quoted bare legacy id is a `provides` check or a module
  label, not a namespace, and stays. The `owner` column of `config/payload-policy/actions.tsv` keeps the legacy
  module id as the label of the registering module; payload ids are `sparkdlc:<path>` and the table is re-sorted.
  校验脚本与数据包策略工具里带引号的旧 id 是 `provides` 检查或模块标签，不是命名空间，保持不变。

Rules that exist only for the local tests (`namespace-keep.tsv`, rows `src/test/*`) / 仅用于本地测试的规则：

- the tests of the existing legacy migrations and of the `provides` list keep their legacy literals;
  已有迁移与 `provides` 列表的测试保留旧字面量；
- a negative assertion about the bare name of a legacy module (`assertFalse(source.contains("sparkstrength"))`,
  `assertNotIn("sparkwitch", ...)`, a `forbidden` / `gone` / `foreign` token list) keeps that name: rewritten, it
  would forbid the mod's own namespace. Such an assertion is weaker than before by nature, because an id can no
  longer contain the word; `--report` lists them (28 lines in 26 test files at the time of the rename).
  针对旧模块裸名的否定断言保留该名字：改写后它会禁止本模组自己的命名空间。这类断言天然比以前弱，因为 id 里不会再出现这个词；
  `--report` 会列出它们（改名时为 26 个测试文件中的 28 行）。
- `path` rows of `namespace-overrides.tsv` name a file that changed its source set (the assist lang file).
  `namespace-overrides.tsv` 的 `path` 行用于改变了源码集的文件（assist 的语言文件）。

A test that told things apart by namespace (`id.startsWith("sparkwitch:")`, "the SparkStrength lang file") cannot be
rewritten by a rule: such tests were restated by hand to select the same set, using `legacy-ids.tsv`,
`resource-moves.tsv` or the `owner` column of `config/payload-policy/actions.tsv`.
按命名空间区分事物的测试（`id.startsWith("sparkwitch:")`、“SparkStrength 的语言文件”）无法用规则改写：这些测试已手工改为借助
`legacy-ids.tsv`、`resource-moves.tsv` 或 `config/payload-policy/actions.tsv` 的 `owner` 列选出同一集合。

## What the script cannot decide / 脚本无法判断的内容

Done by hand, in separate commits / 手工完成，单独提交：

- code that told modules apart by namespace: the creative tab loops, the `"sparktraits:"` shop-entry prefix
  (`TraitShopEntries`), the legacy tables above; 依赖命名空间区分模块的代码；
- `tools/payload_policy.py` (owner semantics) and the three generated policy classes (regenerated, never rewritten);
- a bare literal whose meaning is "the mod id as other mods know it" (the list in `namespace-keep.tsv`);
- tests that assert a legacy id on purpose, or whose intent was a boundary between the former namespaces.

## legacy-ids.tsv

One row per id that existed before the rename: `kind`, `old_id`, `new_id`, `note`. The registry kinds are named after
the vanilla registry (`item`, `block`, `entity_type`, `sound_event`, `data_component_type`, `particle_type`,
`mob_effect`, `armor_material`, `creative_mode_tab`), tags are `tag/<registry>`. Other kinds: `payload_c2s`,
`payload_s2c`, `login_channel`, `component`, `role`, `faction`, `trait`, `skill`, `secondary_ability`,
`death_reason`, the replay kinds, `command`, `command_alias`, `command_path`, `permission`, `shop_entry`, `key_binding`,
`key_category`, `settings_key`, `settings_store`, `file` (config and data files the mod writes), `file_fold` (a
file whose keys are folded into another one, see "One name" below), `system_property` (`-D` developer switches),
`mod_metadata_key`, `attribute_modifier`, `event_phase`, `action_id`, `role_change_cause`, `reload_listener`,
`identifier` (other id constants), `lang_key` (only the keys that do not follow the plain rule), `command_alias` (the
three misspelt roots of the role-kit commands, aliases of their current root since stage 3), `private_data_name`
(NBT keys, item custom-data keys, a record field, an entity tag and scoreboard teams; renamed on 2026-11-20, see
"One name"), and the rows whose name did NOT change: `retired_trait`. `legacy_role_alias` rows are the six older
`sparktraits:<role>` ids of the Wraith family with the role's new id, and `component_fallback` rows are the two older
`sparktraits:` keys of the Wraith components: both are a SECOND old name of something that also has a `role` /
`component` row, and are read only after that row (`legacy.LegacySavedData`). Asset paths and the 4,100 lang keys that
only change their namespace segment are not listed; `resource-moves.tsv` lists the files.

The registry, tag, payload, component, role, faction, trait, skill, replay-formatter and command rows come from a
dump of a running headless server taken before the rename; the same dump taken after the rename equals the old one
mapped through this table (16,229 rows, no difference).

Since then the table is kept by hand: an id the fused mod renames after publishing it gets a row from its old
`sparkdlc:` name, and the rows that led to it point at the new name. The first is the AXMC, `sparkdlc:usec_rifle` →
`sparkdlc:axmc` (owner 2026-12-04; `sparkwitch:usec_rifle` now leads to `sparkdlc:axmc` too).

Commands are the second case (2026-12-09). The canonical spelling of a command is now a subcommand of the one
`/sparkdlc` root, so the `new_id` of a `command` / `command_alias` row is the command's path with a space
(`sparkdlc setMana`), and the 30 colon roots the fused mod published in 2.0.1 (`sparkdlc:setMana`, ...) got a
`command` row of their own beside the 28 roots of the five former mods and the three misspelt ones. Every row is a
root literal `legacy.LegacyCommandAliases` adds as the same command (shared nodes, no redirect) and
`client.legacy.LegacyCommandSuggestions` hides from Tab completion; a subcommand added after 2.0.1 (`slimeMap`,
`map`, `replay`) never had a colon root and has no row. Wathe's own `wathe:<name>` roots are not rows either: Wathe
registers them, `command.WatheCommandTree` adds `/wathe <name>` as the same command, and the client hides the colon
spelling the same way. `id-inventory.tsv` is the dump taken at the rename and keeps the names of that day.

A `command_path` row (2026-12-13) is a subcommand that moved inside the tree: `old_id` and `new_id` are both paths
with spaces. The first row is `sparkdlc teamFight attackers` → `sparkdlc demolition attackers`, moved when the
demolition mode got its own command (only builds of the team fight branch, 2026-12-06 to 2026-12-13, had the old
path); the four `sparkdlc rainVillage spawnPoint <surface|underworld> <operators|souls>` →
`sparkdlc rainVillage spawnPoint <operators|souls>` (2026-12-15) followed, whose old parent is gone and is put back as
a word that holds only its aliases and is hidden as well. `legacy.LegacyCommandAliases` adds the last literal of the
old path under the old parent as the same command
(shared nodes, no redirect; usable only by a source that may use the current path), before the old roots, so the
old path also works through the old root of its parent (`sparkdlc:teamFight attackers`);
`client.legacy.LegacyCommandSuggestions` hides that literal among the children of the old parent and nowhere else.
An old root stays a `command` row; a `command_path` row always has a parent path.

A trait retired after the fusion is the third case (Minimalism, owner 2026-12-16): its `trait` row goes, so nothing
rewrites the old id into a current one, and both of its names (`sparktraits:minimalism`, `sparkdlc:minimalism`) become
`retired_trait` rows and literals of `RetiredTraitIds`, which drops them wherever a saved trait list is read.

改名前存在的每个 id 一行：`kind`、`old_id`、`new_id`、`note`。注册表种类以原版注册表命名，标签为 `tag/<注册表>`。名字没有变化的行
（`retired_trait`）也在表中；`private_data_name` 是私有数据名（NBT 键、物品自定义数据键、记录字段、实体标签与计分板队伍，
2026-11-20 改名，见“统一名字”）；`command_alias` 是职业套件命令的三个拼写别名（自第三阶段起为当前根节点的别名），
`file_fold` 是键被并入另一个文件的文件，`system_property` 是 `-D` 开发开关。`legacy_role_alias` 与 `component_fallback` 行是同一职业、
同一组件更早的第二个旧名字（冤魂系的 `sparktraits:` id 与组件键），读取时排在对应的 `role` / `component` 行之后。资源路径和仅替换命名空间段的约 4100 个语言键
不逐条列出；文件见 `resource-moves.tsv`。命令是此后手工维护的第二种情况（2026-12-09）：命令的规范写法改为唯一 `/sparkdlc` 根节点的
子命令，因此 `command` / `command_alias` 行的 `new_id` 是带空格的命令路径（`sparkdlc setMana`），融合后的模组在 2.0.1 发布的 30 个
冒号根节点（`sparkdlc:setMana` 等）也各有一行 `command`，与五个旧模组的 28 个根节点和三个拼写别名并列；每一行都是
`legacy.LegacyCommandAliases` 作为同一条命令添加（共用节点，不是 redirect）、并由 `client.legacy.LegacyCommandSuggestions` 从 Tab 补全中
隐藏的根字面量。2.0.1 之后新增的子命令（`slimeMap`、`map`、`replay`）从未有过冒号根节点，没有对应的行；Wathe 自己的 `wathe:<name>`
根节点也不在表中：它们由 Wathe 注册，`command.WatheCommandTree` 把 `/wathe <name>` 添加为同一条命令，客户端以同样方式隐藏冒号写法。
`command_path` 行（2026-12-13）是在命令树里换了位置的子命令：`old_id` 与 `new_id` 都是带空格的路径。第一行是
`sparkdlc teamFight attackers` → `sparkdlc demolition attackers`，在爆破模式有了自己的命令时移动（旧路径只在团队战分支
2026-12-06 至 2026-12-13 的构建中出现过）；之后是四行 `sparkdlc rainVillage spawnPoint <surface|underworld> <operators|souls>` →
`sparkdlc rainVillage spawnPoint <operators|souls>`（2026-12-15），它们的旧父节点已不存在，会作为只装着别名的词放回去，并同样被隐藏。
`legacy.LegacyCommandAliases` 把旧路径的最后一个字面量作为同一条命令挂在旧的父节点下
（共用节点，不是 redirect；只有能使用当前路径的命令源才能使用），并且先于旧根节点添加，因此旧路径经由其父节点的旧根节点
（`sparkdlc:teamFight attackers`）同样可用；`client.legacy.LegacyCommandSuggestions` 只在旧父节点的子节点补全中隐藏该字面量。
旧根节点仍属于 `command` 行；`command_path` 行一定带有父路径。注册表、标签、数据包、组件、职业、阵营、天赋、技能、回放格式化器和命令的行来自改名前
无界面服务器的运行时导出；改名后的同一导出与经本表映射的旧导出完全一致（16,229 行，无差异）。

此后对照表由手工维护：融合后的模组改名一个已发布的 id 时，为其旧的 `sparkdlc:` 名称加一行，原先指向它的行改指新名称。
第一例是 AXMC：`sparkdlc:usec_rifle` → `sparkdlc:axmc`（所有者 2026-12-04；`sparkwitch:usec_rifle` 也改为指向 `sparkdlc:axmc`）。
第三种情况是融合之后退役的词条（极简主义，所有者 2026-12-16）：删去它的 `trait` 行，旧 id 不再被改写成当前 id；它的两个名字
（`sparktraits:minimalism`、`sparkdlc:minimalism`）都成为 `retired_trait` 行，并写入 `RetiredTraitIds`，读取任何已保存的词条列表时都会被丢弃。

# Stage 3: one mod inside / 第三阶段：内部也是一个模组

## One entry / 单一入口

The five initializers, four Cardinal Components entrypoints, three voice chat plugins and three client mixin plugins
became one class each: `SparkDLC`, `client.SparkDLCClient`, `SparkDlcComponents`, `voice.SparkDlcVoiceChatPlugin`,
`client.SparkDlcClientMixinPlugin`. Nothing was reordered: the bodies of the former classes are the named steps of
the new ones, in the sequence the fused entrypoints used to call them.

- **Proof of order.** `./gradlew runGameTest -PstartupOrderDump=<dir>` (and `runClientAudit` with the same property)
  writes `startup-order-<side>.txt`: the mod's entries of every vanilla registry in raw-id order, the handlers of
  every Fabric event that has one of ours in dispatch order (other mods' handlers included, each named by its host
  class), the component factories in registration order, the payload ids and global receivers, and on a client the
  modded key bindings (gametest class `StartupOrderDump`, reflection only, so the same file runs on any revision).
  A dump run switches off Fabric Loader's development-only mod shuffle, which otherwise moves other mods' listeners
  around ours from run to run. For this change the server dump before and after differs only in the host class of
  the three listeners the common initializer registers itself (`SparkWitch` became `SparkDLC`).
- **`file-moves.tsv` keeps the rows of the classes that were merged away** (it is the record of which former module
  a file came from). A consumer takes only the rows whose file still exists. The merged classes belong to no former
  module and are not listed, which is one reason the per-module rules that were built on the manifest were later
  restated over the current layout or retired ("Verify without former modules" below).
- **Transitional holders.** `SparkFactionApiMod`, `SparkStrength`, `SparkTraits`, `SparkWitch`, `SparkAssist` keep
  `MOD_ID`, `LOGGER` and `id(...)`, and `client.SparkAssistClient`, `client.SparkTraitsClient`,
  `client.SparkWitchClient` forward `configManager()`, `runSessionCleanup(...)` / `shouldRunSessionCleanup(...)` and
  `abilityKeyText()` to `SparkDLCClient`, for the roughly one thousand call sites that still name them. A scripted
  pass points those at `SparkDLC` / `SparkDLCClient` and deletes the holders (done: "One vocabulary" below).

五个初始化器、四个 Cardinal Components 入口、三个语音插件和三个客户端 mixin 插件各自合并为一个类：`SparkDLC`、
`client.SparkDLCClient`、`SparkDlcComponents`、`voice.SparkDlcVoiceChatPlugin`、`client.SparkDlcClientMixinPlugin`。
没有调整任何顺序：原有各类的方法体成为新类中具名的步骤，顺序与融合入口原先调用它们的顺序一致。

- **顺序的证明。**`./gradlew runGameTest -PstartupOrderDump=<目录>`（`runClientAudit` 同样支持该属性）会写出
  `startup-order-<side>.txt`：每个原版注册表中本模组条目的 raw id 顺序、每个含有本模组处理器的 Fabric 事件的处理器分发顺序
  （包含其他模组的处理器，以所在类命名）、组件工厂的注册顺序、数据包 id 与全局接收器，以及客户端上的模组按键绑定
  （gametest 类 `StartupOrderDump`，只用反射，因此同一个文件可在任意版本上运行）。导出时会关闭 Fabric Loader 仅在开发环境启用的
  模组顺序打乱，否则其他模组的监听器每次运行都会出现在我们监听器的不同位置。本次改动前后的服务端导出只有一处差异：
  通用初始化器自己注册的三个监听器所在的类（`SparkWitch` 变为 `SparkDLC`）。
- **`file-moves.tsv` 保留被合并掉的类所在的行**（它记录的是文件来自哪个旧模块）。使用方只取文件仍然存在的行。合并后的类不属于任何旧模块，也不在清单中，
  这也是建立在清单之上的按模块规则后来按当前布局重新表述或退役的原因之一（见下文“校验不再按旧模块划分”）。
- **过渡期的持有类。**`SparkFactionApiMod`、`SparkStrength`、`SparkTraits`、`SparkWitch`、`SparkAssist` 保留 `MOD_ID`、
  `LOGGER` 与 `id(...)`；`client.SparkAssistClient`、`client.SparkTraitsClient`、`client.SparkWitchClient` 把
  `configManager()`、`runSessionCleanup(...)` / `shouldRunSessionCleanup(...)` 与 `abilityKeyText()` 转发给
  `SparkDLCClient`，供仍然引用它们的约一千处调用使用。之后的脚本化改名会把这些调用点指向 `SparkDLC` / `SparkDLCClient`
  并删除这些持有类（已完成，见下文“统一词汇”）。

## One wire / 一条线

The mod spoke to its own client as three mods: three version handshakes, three generated payload-policy classes,
three packet hubs. Each is one now.

- **Handshake.** `net.version.SparkDlcVersionHandshake` asks one login query (`sparkdlc:version_check`) and sends one
  play confirmation (`SparkDlcServerConfirmS2CPacket`, `sparkdlc:server_confirm`); `SparkDlcVersionCheck` is the
  decision as pure logic with the one pair of kick messages, which name SparkDLC; `SparkDlcServerConnection` is the one
  "the server runs SparkDLC and is confirmed" flag; `client.net.version.SparkDlcClientVersionHandshake` answers. The
  three old login channels and the two old confirmation payloads are retired, nothing listens on them (notes of the
  `login_channel` and `server_confirm` rows of `legacy-ids.tsv`, set in `id-inventory.tsv` and
  `namespace-overrides.tsv`). The flag keeps the lifecycle of the former SparkTraits flag, the stricter one: a JOIN
  keeps only a confirmation that this connection's own login earned, so after a proxy backend switch the readers of the
  former SparkWitch flag are unconfirmed until the new backend's confirmation arrives (that flag used to survive every
  JOIN). The confirmation is sent from a player-join listener and stands where the first of the two former ones stood:
  after the join listeners of the role kits, before those of the traits and the mod's own roles
  (`SparkDlcVersionHandshake.registerServer()` in `SparkDLC#onInitialize`). Game test `SparkDlcHandshakeGameTest` logs
  three scripted clients in over a loopback socket: same version, other version, no answer.
- **Payload policy.** One generated class, `net.policy.GeneratedPayloadPolicy`, with every emitted profile.
  `tools/payload_policy.py` has no per-module target (`generate --repo .`, `check --repo .`) and no longer reads
  `file-moves.tsv`. In `config/payload-policy/actions.tsv` the `owner` column is the registering mod again and equals
  the namespace of the id (`sparkdlc`, `wathe`, `noellesroles`); what the former labels `sparkstrength` / `sparkwitch`
  still carried for a rule is the new `group` column: `role_kit` (kits of the Wathe and NoellesRoles roles, sabotage,
  tablet, killer team economy) or `own_role`. `check` also fails on a `sparkdlc` row that no source registers. The
  `tools/payload_policy.py` row of `namespace-keep.tsv` no longer matches anything.
- **Packets.** `net.SparkDlcPackets.register()` is the one call for payload types and server receivers, a list of
  features by role category. A feature with several payloads has a registrar in its own package (`*Packets`,
  `*Networking`; fourteen were split out of the former hubs), a feature with one or two is registered in the hub under
  its name. Payload types and global receivers are kept per payload id, so nothing in the hub depends on order; what
  does is an event listener, and the hub registers none: the services that register listeners together with their
  payloads (`CrossSwordStabService`, the Savior's three services, `HunterShotgunAimClaims`) are called from
  `registerOwnRoleGameplay`, in the place and order they had inside the former hub. On the client the fifteen
  receivers that the start-up wrote out itself are `client.net.SparkDlcClientPackets.register()`; client feature
  modules keep their own receivers.
- **Proof.** The server start-up dump before and after differs only in what the handshake merge changes on purpose:
  one `QueryStart` listener instead of three, one join listener of `SparkDlcVersionHandshake` in the place of the
  one of `SparkTraitsPackets` and none in the place of the one of `SparkWitchPackets`, and `sparkdlc:server_confirm`
  instead of the two old payload ids. The packet hub merge changes nothing in the dump. The 12 profile sets of the
  one policy class equal the sets of the three classes that carried them (109 payload ids x 12 profiles).

本模组原先以三个模组的身份与自己的客户端通信：三个版本握手、三个生成的数据包策略类、三个数据包注册中心。现在各只有一个。

- **握手。**`net.version.SparkDlcVersionHandshake` 只提出一个登录查询（`sparkdlc:version_check`），只发送一个 play 确认
  （`SparkDlcServerConfirmS2CPacket`，`sparkdlc:server_confirm`）；`SparkDlcVersionCheck` 以纯逻辑给出判定及唯一一对踢出提示
  （提示中的名字是 SparkDLC）；`SparkDlcServerConnection` 是唯一的“服务端运行 SparkDLC 且已确认”标记；
  `client.net.version.SparkDlcClientVersionHandshake` 负责应答。三个旧登录频道与两个旧确认数据包已退役，不再有任何监听
  （见 `legacy-ids.tsv` 中 `login_channel` 与 `server_confirm` 行的备注，在 `id-inventory.tsv` 与 `namespace-overrides.tsv` 中设置）。
  该标记沿用原 SparkTraits 标记的生命周期（两者中更严格的一个）：JOIN 只保留由本连接自己的登录取得的确认，因此代理切换后端之后，
  原 SparkWitch 标记的读取方在新后端的确认到达之前处于未确认状态（该标记原先会保留到每次 JOIN 之后）。确认由玩家加入监听器发送，
  位置与原先两个确认中的第一个相同：晚于职业套件的加入监听器，早于词条与本模组自有职业的加入监听器
  （`SparkDLC#onInitialize` 中的 `SparkDlcVersionHandshake.registerServer()`）。game test `SparkDlcHandshakeGameTest` 通过回环 socket
  让三个脚本客户端登录：版本相同、版本不同、不应答。
- **数据包策略。**只有一个生成类 `net.policy.GeneratedPayloadPolicy`，包含全部生成的配置。`tools/payload_policy.py` 不再有按模块的
  目标（`generate --repo .`、`check --repo .`），也不再读取 `file-moves.tsv`。`config/payload-policy/actions.tsv` 的 `owner` 列重新表示
  注册数据包的模组，并与 id 的命名空间相同（`sparkdlc`、`wathe`、`noellesroles`）；旧标签 `sparkstrength` / `sparkwitch` 仍为某条规则
  携带的信息成为新的 `group` 列：`role_kit`（Wathe 与 NoellesRoles 职业的套件、破坏、平板电脑、杀手团队经济）或 `own_role`。
  `check` 还会在某个 `sparkdlc` 行没有任何源码注册时失败。`namespace-keep.tsv` 中 `tools/payload_policy.py` 那一行已不再匹配任何内容。
- **数据包。**`net.SparkDlcPackets.register()` 是注册数据包类型与服务端接收器的唯一调用，按职业类别列出各功能。数据包较多的功能在
  自己的包里有注册类（`*Packets`、`*Networking`；其中十四个从原注册中心拆出），只有一两个数据包的功能在注册中心内按功能名注册。
  数据包类型与全局接收器按数据包 id 保存，因此注册中心内没有任何内容依赖顺序；依赖顺序的是事件监听器，而注册中心不注册监听器：
  连同数据包一起注册监听器的服务（`CrossSwordStabService`、救世主的三个服务、`HunterShotgunAimClaims`）由 `registerOwnRoleGameplay`
  调用，位置与顺序同它们在原注册中心内时一致。客户端方面，启动流程原先自己写出的十五个接收器现在是
  `client.net.SparkDlcClientPackets.register()`；各客户端功能模块仍保留自己的接收器。
- **证明。**改动前后的服务端启动导出只有握手合并有意造成的差异：`QueryStart` 监听器由三个变为一个；`SparkDlcVersionHandshake` 的
  一个加入监听器取代了 `SparkTraitsPackets` 的那个，`SparkWitchPackets` 的那个不再存在；两个旧数据包 id 变为
  `sparkdlc:server_confirm`。数据包注册中心的合并在导出中没有任何变化。合并后的策略类的 12 个配置集合与原先三个类中的对应集合
  完全相同（109 个数据包 id × 12 个配置）。

## One vocabulary / 统一词汇 (`rename_classes.py`)

The third scripted pass. After the move and the namespace rename the code still named the five former mods in three
places: 153 class names (`SparkWitchItems`, `SparkStrengthEvents`, `SparkTraitsReplayEvents`, ...), 1744 mixin member
names with a former prefix (`sparkwitch$`, `sparkstrength$`, `sparktraits$`, `sparkfactionapi$`, `sparkassist$`) and
the registries of the root package, which were split by former mod. This pass renames the classes, gives every mixin
member the prefix `sparkdlc$`, merges the registries into one class per kind and deletes the transitional holder
classes of the "one entry" slice (130 classes renamed, 15 registry classes merged into 6, 8 holders deleted). No id,
key, packet, saved-data name, lang key or asset changes; the registration
order does not change either (see "Proof of order" below).

第三次脚本化改造。包搬迁与命名空间改名之后，代码中仍有三处以五个旧模组命名：153 个类名、1744 个带旧前缀的 mixin 成员名，
以及根包中按旧模组拆分的注册类。其中 130 个类改名，15 个注册类合并为 6 个，8 个持有类被删除。本次改造为这些类改名，把所有 mixin 成员的前缀统一为 `sparkdlc$`，把注册类合并为每种一个，
并删除“单一入口”阶段留下的过渡持有类。id、键、数据包、存档数据名、语言键与资源均不变，注册顺序也不变（见下文“顺序的证明”）。

### Files / 文件

| File | Content |
| --- | --- |
| `rename_classes.py` | the script / 脚本 |
| `class-renames.tsv` | hand-written: old class, new class, kind, section title (merges), reason / 手写：旧类、新类、种类、部分标题、理由 |
| `class-keeps.tsv` | hand-written: classes that match a former-mod name pattern and keep their name, with the reason / 手写：有意保留名字的类及理由 |
| `member-renames.tsv` | hand-written: members of the merged classes that are renamed, dropped or moved / 手写：合并类中被改名、去掉或搬走的成员 |
| `mixin-member-renames.tsv` | hand-written: the mixin members that would clash under one prefix, with their new names / 手写：统一前缀后会冲突的 mixin 成员及其新名字 |
| `source-edits.tsv` | hand-written: one-line edits made before the rename (two start-up calls that the merged data component registry makes redundant) / 手写：改名前的单行修改 |
| `merged/<Class>.header.txt` | hand-written class comment of a merged class / 合并类的类注释 |
| `merged/SparkDlcDataComponents.java`, `merged/sources.tsv` | the one merged class written by hand, and the hashes of the classes it was made from / 唯一手写的合并类及其来源类的哈希 |
| `applied-phases.txt` | also records `names-main`, `names-tooling` (`names-tests` in `src/test/.unify-applied-phases.txt`) / 同时记录本脚本已执行的阶段 |

Base commit of the rename: `e2ba3ce16` (main repository).
改名的基准提交：主仓库 `e2ba3ce16`。

### Running it / 运行

```bash
python3 tools/unify/rename_classes.py plan                   # checks, changes nothing
python3 tools/unify/rename_classes.py apply --phase main     # production and gametest sources, mixin configs, fabric.mod.json
python3 tools/unify/rename_classes.py apply --phase tooling  # gradle/verify, tools/payload_policy.py, config, docs, file-moves.tsv
python3 tools/unify/rename_classes.py apply --phase tests    # local-only src/test (JUnit, Strength Java and Python)
python3 tools/unify/rename_classes.py translate OLD.txt --out NEW.txt   # a text of before, in the names of after
```

Every phase is deterministic; an applied phase is recorded and skipped on the next run (`--force` runs it again, and
on a renamed tree finds nothing to rewrite). `--report FILE` lists what a phase left alone on purpose. The script is
written to be run again on a tree that has changed since the tables were written:

- a row whose class no longer exists is skipped with a note (`skipped ... the class no longer exists`); a merge whose
  parts are partly gone merges the rest;
- `plan` (and every `apply`, which runs the same checks first) **fails** on
  - a class whose name matches a former-mod pattern (`Spark(Witch|Strength|Traits|Faction|Assist)` anywhere, a
    leading `Witch`, `Witches`, `Strength`, `Traits` or `Assist`, or one of those words before `Bridge` / `Compat`)
    and that has neither a row in `class-renames.tsv` nor a keep row: `unlisted class named after a former mod: <name>`;
  - two classes that would have one name in one package, a new name that a local test class already has, and one old
    simple name that belongs to several classes with different new names;
  - a file that would import two classes with one simple name;
  - two parts of a merged class that declare one member name (`member collision in <class>`), and a holder class
    with a member its absorbing class lacks;
  - a changed source of the hand-merged class (`changed since the class was merged by hand`, with the new hash);
  - **a mixin member collision**: two member names that are different today and would become one name
    (`mixin member collision on the same target: sparkdlc$x would be declared 2 times`, followed by the mixins that
    declare them and their targets). The answer is a row in `mixin-member-renames.tsv` with an explicit new name.

每个阶段都是确定的；已执行的阶段会被记录并在下次运行时跳过（`--force` 可强制再次执行，在已改名的代码树上不会再改写任何内容）。
`--report FILE` 列出该阶段有意未改写的内容。脚本可以在表格写成之后发生了变化的代码树上重新运行：类已不存在的行会被跳过并给出
说明；部分来源已不存在的合并会合并其余部分。出现以下情况时 `plan`（以及先执行同样检查的每次 `apply`）会**失败**：名字符合旧模组模式
而两张表中都没有的类；同一个包内的重名、与本地测试类重名、同一个旧简单名对应多个新名字；同一文件会导入两个同名类；合并类的两个部分
声明了同名成员、或持有类的成员在吸收它的类中不存在；手写合并类的来源发生了变化；**mixin 成员冲突**（今天不同的两个成员名会变成
同一个名字），解决办法是在 `mixin-member-renames.tsv` 中加一行并给出明确的新名字。

### What it rewrites / 改写的内容

- **Class names** (`kind` = `rename`). The file is renamed in place (a plain rename, through `git mv` for a tracked
  file, so the history follows; the package never changes, moving is `move_packages.py`'s job) and every whole-word
  occurrence of the old simple name becomes the new one: declarations, imports, fully-qualified names, comments and
  Javadoc, strings (the source-text tests), the two mixin configs, `fabric.mod.json`, access wideners, verify
  scripts, `tools/payload_policy.py`, docs. A name behind a package or directory path that is not the class's own
  package is left alone when it names a file or a whole name of the past
  (`dev/caecorthus/sparkdlc/factionapi/util/SparkFactionPermissions.class` in a "stale class must not be in the jar"
  check). `file-moves.tsv` keeps saying where a file came from: its `new_path` / `new_fqcn` columns follow a plain
  rename.
- **Merged registries** (`kind` = `merge`). The class bodies are concatenated in row order, one titled section per
  former class; the former class comment becomes the comment of its section; the imports are united; members named
  in `member-renames.tsv` are renamed (also where the part uses them without a qualifier), dropped or moved. Every
  part keeps its own registration method and `SparkDLC` calls it where it called the old class, so nothing registers
  earlier or later than before. `SparkDlcDataComponents` is `kind` = `stored`: two of its three parts registered in
  their static initialiser and one in `register()`, which a concatenation cannot keep in order, so the class was
  written by hand (everything in the static initialiser, in the raw-id order of before; `TIMEKEEPER_WATCH_MODE`
  moved in from the item registry, where its place in that order depended on class loading).
- **Holder classes** (`kind` = `absorb`). `SparkFactionApiMod`, `SparkStrength`, `SparkTraits`, `SparkWitch`,
  `SparkAssist` are deleted and their uses become `SparkDLC`; `client.SparkAssistClient`, `client.SparkTraitsClient`,
  `client.SparkWitchClient` become `client.SparkDLCClient`. These names are also words of prose ("SparkWitch adds two
  beds"), so they are rewritten only where they are code: in Java code, in front of a member of the absorbing class
  (`SparkWitch.id(` in a comment or a test string), in a fully-qualified name, an import or a `{@link}`.
- **Mixin member prefixes.** `sparkwitch$x`, `sparkstrength$x`, `sparktraits$x`, `sparkfactionapi$x`, `sparkassist$x`
  become `sparkdlc$x` everywhere (also in strings such as `@Group(name = ...)` and in regex-escaped form). The 30
  names of `mixin-member-renames.tsv` get an explicit new name instead: without it, 14 names would be declared two
  to four times on one target class (three duplicated cooldown accessors, the duplicated ray-shape and corpse
  equipment handlers, two stun guards).
- **Sub-logger names.** `"SparkAssist/Config"`, `"SparkWitch/MiniWitherSkin"`, `"SparkFactionAPI/ForcedCooldowns"`
  and the like become `"SparkDLC/<Name>"` (the string-literal form only). The main logger was `sparkdlc` already.

类名（`rename`）：文件原地改名（普通重命名，已跟踪文件走 `git mv`；包不变），旧简单名的每个整词出现都改为新名字，包括声明、import、
全限定名、注释、字符串、两个 mixin 配置、`fabric.mod.json`、access widener、校验脚本、`tools/payload_policy.py` 与文档；带有并非
该类所在包的路径、且指向文件或过去的全名时保持不变。`file-moves.tsv` 的 `new_path` / `new_fqcn` 两列随改名更新。合并的注册类
（`merge`）：类体按行序拼接，每个旧类一个带标题的部分，旧的类注释成为该部分的注释，import 合并，`member-renames.tsv` 中的成员被改名、
去掉或搬走；每个部分保留自己的注册方法，`SparkDLC` 在原来调用旧类的位置调用它，因此注册时机不变。`SparkDlcDataComponents` 是手写的
（`stored`）：三个部分中有两个在静态初始化器中注册、一个在 `register()` 中注册，拼接无法保持顺序，因此全部改为在静态初始化器中按原有
raw id 顺序注册，`TIMEKEEPER_WATCH_MODE` 也从物品注册类搬入。持有类（`absorb`）：删除并把使用处改为 `SparkDLC` /
`SparkDLCClient`；这些名字同时是普通词语，因此只在确实是代码的位置改写。mixin 成员前缀统一为 `sparkdlc$`，
`mixin-member-renames.tsv` 中的 30 个名字改为明确的新名字。子日志器名字 `"SparkAssist/…"`、`"SparkWitch/…"`、
`"SparkFactionAPI/…"` 改为 `"SparkDLC/…"`，主日志器本来就是 `sparkdlc`。

### Naming decisions / 命名决定

The words of the former mods are replaced by what the thing is in one mod / 旧模组的名字换成它在一个模组里的含义：

| Former mod word | Now | Why |
| --- | --- | --- |
| `SparkStrength…` | `RoleKit…` | the kits (items, entities, rules) of the Wathe and NoellesRoles roles, as `SparkDLC#registerRoleKitContent` names them / Wathe 与 NoellesRoles 职业的套件 |
| `SparkWitch…`, and `Witch…` where it meant the mod | `Role…`, or `Spark…` next to a `Noelles…` / `Wathe…` sibling, or no prefix | the mod's own roles; `Witch` stays where it is the Witch faction, a witch skill, mana, the witch factor, the Witch Maiden or the Witches' Sabbath / 本模组自有职业；`Witch` 指魔女阵营、魔女技能等游戏概念时保留 |
| `SparkTraits…` | `Trait…` | the trait mechanic / 词条机制 |
| `SparkFaction…`, `SparkFactionApi…` | `Faction…`, or what the class holds | the faction concept; `SparkFactionApi` itself stays / 阵营概念；`SparkFactionApi` 本身保留 |
| `SparkAssist…` | `SparkDlc…` (config and settings of the whole mod) | they are the client config of the mod / 它们就是本模组的客户端配置 |
| root registries | `SparkDlcItems`, `SparkDlcBlocks`, `SparkDlcEntities`, `SparkDlcSounds`, `SparkDlcDataComponents`, `SparkDlcItemGroups`, `SparkDlcParticles`, `SparkDlcRoles`, `SparkDlcFactions`, `SparkDlcDeathReasons` | one class per kind / 每种一个类 |

- **The registries stay in the root package.** After the merge the root package is the two entry classes'
  neighbours and nothing else: `SparkDLC`, `SparkDlcComponents`, `SparkDlcModule` and one registry per kind, the
  index of what the mod adds (Wathe keeps its own in `index`). The kind packages are no better home: `item`, `block`,
  `entity` and `sound` hold the role kits' implementation classes only, while the own roles' items and entities live
  in their role packages, and `component` is the Cardinal Components package, where a data component registry would
  be misread. Staying also keeps this pass a pure rename (no import changes), which the two parallel slices merge
  with more easily. 注册类留在根包：合并后根包只剩入口类及每种一个的注册类，相当于本模组新增内容的索引；`item`、`block`、
  `entity`、`sound` 等包只放职业套件的实现类，自有职业的物品与实体在各自的职业包中，而 `component` 是 Cardinal Components 的包。
- **Kept on purpose** (`class-keeps.tsv`): `faction.api.SparkFactionApi` and `trait.api.SparkTraitsApi` (public
  facades whose names read "Spark faction API" and "Spark traits API"; with `SparkReplayApi` and the renamed
  `SparkRoleApi` they are the family of public APIs), and every `Witch…` class that is about the Witch faction or
  the witch skill system. 有意保留：两个公开门面，以及所有确实与魔女阵营或魔女技能系统相关的 `Witch…` 类。
- **Local tests.** `apply --phase tests` rewrites the names inside the local tests. Tests that pinned a shape this
  pass changed (a merged registry, a deleted holder, a list sorted by file name) were restated by hand; the edits are
  kept next to the tests as `src/test/.unify-names-hand-edits.py` (local-only, like the tests), to be run once after
  the tests phase. 本地测试：`apply --phase tests` 改写本地测试中的名字；固定了本次改造所改变的形状的测试经手工重述，
  这些修改以 `src/test/.unify-names-hand-edits.py` 的形式与测试放在一起（同样只在本地），在 tests 阶段之后运行一次。
- **Test classes keep their names** (42 local test classes are still called `SparkWitch…Test` and the like): they
  are local-only, several pairs would collide after a merge, and their subject is rewritten inside them.
  测试类保留原名：它们只在本地存在，合并后会有成对重名，其内部引用的被测类已随之改写。
- **Prose is not rewritten.** Comments, exception messages and log messages that say "SparkWitch" or "SparkStrength"
  as the name of a former mod stay (`--report` lists them); so do the legacy mod ids, `SparkDlcModule` and everything
  in the `legacy` packages. 普通文字不改写：把旧模组名当作名字来叙述的注释、异常信息与日志信息保持不变。

### Proof of order / 顺序的证明

`runGameTest -PstartupOrderDump=<dir>` before and after: the registry part of the dump (the mod's entries of every
vanilla registry in raw-id order, 295 lines) is byte-identical, and the whole dump of before, run through
`rename_classes.py translate`, equals the dump of after (2056 lines: listener order of every event, component
factories, payload ids and receivers). 改名前后各导出一次：注册表部分（各原版注册表中本模组条目的 raw id 顺序，295 行）逐字节相同；
改名前的完整导出经 `translate` 转换后与改名后的导出完全一致（2056 行）。

## One of each / 每样只留一个

Not scripted: the helpers that each former mod brought as its own copy were merged by hand, one group at a time.
The local tests `mixin.OneAccessorPerTargetTest` and the game test `SparkDlcSharedHelpersGameTest` keep the result.
没有脚本：每个旧 mod 各带一份的辅助类是逐组手工合并的。本地测试 `mixin.OneAccessorPerTargetTest` 与游戏测试
`SparkDlcSharedHelpersGameTest` 守住合并结果。

| Was / 原先 | Is / 现在 |
| --- | --- |
| accessor on `ItemCooldownManager` x4, on its `Entry` x4, on `ServerItemCooldownManager` x2 | `mixin.cooldown.ItemCooldownManagerAccessor`, `ItemCooldownEntryAccessor`, `ServerItemCooldownManagerAccessor` |
| accessor on Wathe `GameWorldComponent` x4, `PlayerMoodComponent` x2 | `mixin.wathe.GameWorldComponentAccessor`, `PlayerMoodComponentAccessor` |
| accessor on NoellesRoles `TaotiePlayerComponent` x3 | `mixin.compat.noellesroles.TaotiePlayerComponentAccessor` |
| accessor on `PlayerManager` x2, `MinecraftClient` x2, sound `Source` x2 | `mixin.minecraft.PlayerManagerAccessor`, `client.mixin.minecraft.MinecraftClientAccessor`, `SoundSourceAccessor` |
| `RaycastShapeScope` x3 and `RaycastShapeScopeMixin` x3 | `util.RaycastShapeScope`, `mixin.minecraft.RaycastShapeScopeMixin` |
| `PlayerBodyEntityEquipmentMixin` x2 | `mixin.wathe.PlayerBodyEntityEquipmentMixin` |
| three `@WrapOperation` mixins on the Vulture's body lookup | `mixin.role.neutral.vulture.NoellesVultureMealBodiesMixin` (rules applied in the order the wrappers nested) |
| the listeners of `ControlExpertStunGuards`, `EngineerStunGuards`, `TaotieHeadDazeGuards` | `event.InteractionLockGuards` (phase, predicate, bare-hand block use are parameters) |
| bound, splitter and codec of `TimedBombMarkersPayload` and `BluePoisonMarkersPayload` | `net.MarkerPositionUpdates` (two payload types and ids stay; same bytes) |
| `BlindShaderPackCheck` and the inline Iris checks | `client.compat.iris.IrisShaderPacks` |
| `AdminToolPermissions`, `RoleCommandPermissions` | `command.SparkDlcPermissions` |

Rules that came out of it / 由此形成的规则:
- **One accessor interface per target class**, with the union of the members; members are named for what they read,
  never for a former mod (the `ForRoles` / `ForTraits` / `ForKits` suffixes of `mixin-member-renames.tsv` are gone).
  每个目标类只有一个访问器接口，成员取并集；成员按读取的内容命名，绝不按旧 mod 命名。
- **A merged helper belongs to no former module.** `file-moves.tsv` is not given a row for it (the rows of the copies
  it replaced stay as history and point at files that no longer exist); a plain rename still updates `new_path` and
  `new_fqcn` of its row. (A merged class that kept the path of one copy, `mixin.cooldown.ItemCooldown*Accessor`, used
  to need a `SHARED_HELPERS` exemption in the local boundary tests; those tests were retired with the former-module
  boundaries, see "Verify without former modules" below.)
  合并后的辅助类不属于任何旧模块：`file-moves.tsv` 不为它新增行（被它取代的副本的行作为历史保留，指向已不存在的文件）；单纯的
  改名仍更新对应行的 `new_path` 与 `new_fqcn`。（沿用了某一份副本路径的合并类 `mixin.cooldown.ItemCooldown*Accessor`
  曾需要在本地边界测试中列入 `SHARED_HELPERS` 豁免；这些测试已随旧模块边界一并退役，见下文“校验不再按旧模块划分”。）
- **Merging mixins keeps their order.** Several wrappers on one call become one handler that applies the same steps in
  the order the wrappers nested (first applied = innermost, see `.git/unify-notes/stage1/RULE.md`); injectors that
  differ in `require` or in what they decide stay separate.
  合并 mixin 时保持顺序：同一调用上的多个包装合并为一个处理器，按原先包装的嵌套顺序执行相同的步骤（先应用的在最内层）；
  `require` 不同或裁决内容不同的注入保持分开。
- **Proof.** The start-up dump (`runGameTest -PstartupOrderDump=<dir>`) before and after differs in 15 lines only: the
  five interaction events each list three listeners as `event.InteractionLockGuards (lambda)` where they listed
  `ControlExpertStunGuards`, `EngineerStunGuards` and `TaotieHeadDazeGuards`, at the same positions.
  证明：前后两次启动导出只有 15 行不同：五个交互事件各有三个监听器由原先的三个守卫类改列为
  `event.InteractionLockGuards (lambda)`，位置不变。

## Verify without former modules / 校验不再按旧模块划分

Not scripted. The production code was one mod, but everything that checked it was still five: one verify script per
former mod, tasks named `verify<Module>…`, boundary rules whose subject was "the files `file-moves.tsv` lists under
module X", a test harness and docs directories named after former mods. All of it is organised by what is checked now.
没有脚本。生产代码已是一个模组，但检查它的一切仍是五份：每个旧 mod 一份校验脚本、名为 `verify<Module>…` 的任务、以
“`file-moves.tsv` 归在模块 X 下的文件”为对象的边界规则，以及按旧 mod 命名的测试工具目录与文档目录。现在全部按“检查什么”组织。

| Script (`gradle/verify/`) | Tasks | Was / 原先 |
| --- | --- | --- |
| `support.gradle` | (shared closures, `verifySupport`) | `readClassNode`, `annotationValue`, `sha256`, … copied into four or five scripts; `legacy-modules.gradle` |
| `jar.gradle` | `verifyModMetadata`, `verifyJarContents`, `verifyMixinConfigs`, `verifyNotices` | `verifyFactionApiModJar`, `verifyTraitsModJar`, `verifyWitchModJar`, `verifyAssistModJar`, `verifyStrengthCompatibilityArtifact`, `verifyAssistDistributionMetadata`, the metadata halves of `verify{Strength,Traits,Assist}Architecture` |
| `upstream.gradle` | `verifyUpstreamJars` | `verifyWitchCompatibilityBaselines`, `verifyAssistWatheDependency`, the jar halves of `verify{Strength,Traits}Architecture` |
| `upstream-selectors.gradle` | `verifyUpstreamMixinSelectors`, `verifyNoellesRolesLambdaSelectors` | `verifyWitchClientMixinSelectors`, `verifyTraitsAssassinScreenSelector`, `verifyTraitsInventoryScreenSelector`, the selector half of `verifyStrengthCompatibilityArtifact` |
| `layering.gradle` | `verifyLayering`, `verifyNoLookupByName` | `verifyStrengthSiblingSeams`, the "no SparkTraits internals" scans of `verify{Strength,Witch}Architecture`, the client-only rules of `verifyAssist{ModJar,Architecture}` |
| `contracts.gradle` | `verifyContractFiles`, `verifySourceContracts` | the file lists of the five `verify<Module>Architecture` tasks, the text pins of `verifyStrengthArchitecture` |
| `payload-policy.gradle` | `verifyPayloadPolicy` | `verifyFactionApiPayloadPolicy` |
| `black-raven.gradle` | `verifyBlackRavenSeams` | `verifyWitchBlackRavenActingRoleSeams` |
| `entity-render.gradle` | `verifyEntityRenderProtocol` | the protocol scan of `verifyWitchArchitecture` |
| `assets.gradle` | `verifySoundAssets` | `verifyWitchSoundAssets` |

Rules that came out of it / 由此形成的规则:
- **A check takes its subject from the current layout** (packages, the two source sets, the two mixin configs, the one
  jar), never from the move manifest, so a file added tomorrow is covered. Every scan fails loudly on an empty subject
  set, and every exception list fails on an entry nobody uses any more.
  检查对象取自当前布局（包、两个源码集、两份 mixin 配置、唯一的 jar），绝不取自搬迁清单，因此以后新增的文件也在范围内。
  每个扫描在对象集合为空时明确失败，每个例外列表在出现无人使用的条目时失败。
- **`./gradlew verifyAll` is the entry point.** `build.gradle` lists every script and task; a guard fails the build when a
  `verify*` task exists that `verifyAll` does not reach. There are no aliases for the old task names.
  `./gradlew verifyAll` 是唯一入口。`build.gradle` 列出每个脚本与任务；存在 `verifyAll` 到达不了的 `verify*` 任务时守卫会让构建
  失败。旧任务名没有别名。
- **One home per layering rule: `gradle/verify/layering.gradle`**, on the classes of the jar. `core-closed` (the shared
  core names only itself and listed support, no role feature), `core-contract` (a role feature reaches the core through
  `faction.api`, `cooldown.api`, `SettlementExclusions`), `trait-api` (traits are reached through `trait.api`),
  `client-helpers` (the helpers' common-side logic is named by client code only). Rules whose only content was "former
  module X may name only these types of former module Y" are retired (`src/test/RETIRED-legacy-boundaries.md`, local).
  每条分层规则只有一个归属：`gradle/verify/layering.gradle`，针对 jar 中的类。`core-closed`（共享核心只引用自身与列出的支撑类，
  不引用任何职业功能）、`core-contract`（职业功能经 `faction.api`、`cooldown.api`、`SettlementExclusions` 访问核心）、
  `trait-api`（词条经 `trait.api` 访问）、`client-helpers`（辅助功能位于公共端的逻辑只被客户端代码引用）。内容仅为
  “旧模块 X 只能引用旧模块 Y 的这些类型”的规则已退役（本地文件 `src/test/RETIRED-legacy-boundaries.md`）。
- **Scripts that name ASM types repeat one buildscript block** and call `verifySupport.requireSharedAsm`: Gradle shares
  a class loader only between scripts with the same buildscript classpath.
  点名 ASM 类型的脚本都重复同一段 buildscript 并调用 `verifySupport.requireSharedAsm`：只有 buildscript 类路径相同的脚本，
  Gradle 才会让它们共用类加载器。
- **Docs and the local harness are named for what they hold**: `docs/core`, `docs/roles`, `docs/client-helpers`
  (were `docs/factionapi`, `docs/witch`, `docs/assist`); `src/test/harness/{python,java}` (was `src/test/strength`), the
  plain-Java fixture harness driven by Python, outside the Gradle test source set. The path constants in the three
  scripts of this directory (`TOOLING_TREES`, `TEST_ROOTS`, …) still name the trees as they were when each phase was
  applied; the phases are applied and are not run again.
  文档与本地测试工具按内容命名：`docs/core`、`docs/roles`、`docs/client-helpers`（原 `docs/factionapi`、`docs/witch`、
  `docs/assist`）；`src/test/harness/{python,java}`（原 `src/test/strength`）是由 Python 驱动的纯 Java 夹具工具，不属于
  Gradle 测试源码集。本目录三个脚本中的路径常量（`TOOLING_TREES`、`TEST_ROOTS` 等）仍是各阶段执行时的目录名；这些阶段
  已经执行，不会再运行。

## No twins / 没有双胞胎

Partly scripted. What existed twice because two former mods each had one was merged by hand, one group at a time,
with the order proof in each commit; mixins that only shared a simple name, or that sat in a former mod's bucket,
were renamed or moved by `move_mixins.py` from `mixin-moves.tsv`.
部分脚本化。因两个旧 mod 各有一份而存在两份的东西逐组手工合并，每个提交附有顺序证明；只是简单名相同、或放在旧 mod
目录里的 mixin 由 `move_mixins.py` 按 `mixin-moves.tsv` 改名或搬迁。

| Was / 原先 | Is / 现在 |
| --- | --- |
| `record.AchievementRecords`, `record.witch.AchievementRecords` | `record.AchievementRecords` (event types and keys byte-identical; the two guards keep their log lines: `safely`, `safelyUntyped`) |
| `role.civilian.perfumer.PerfumerShopService`, `…perfumer.kit.PerfumerShopService`, the `kit` package | one `role.civilian.perfumer` package (both component ids stay) |
| `JesterMomentClientHooks` x2 | `JesterMomentGrayscaleLifecycle`, `JesterMomentInventoryLock` (two jobs) |
| reflective `TrainVoicePlugin.resetPlayer` x2 | `voice.WatheVoiceGroups` |
| reflective `EMFAnimationApi` x2 | `client.render.entity.EmfVanillaModel` |
| reflection on `HiddenBodiesWorldComponent`, on Wathe `deadPlayers` | `NoellesHiddenBodiesBridge`, `GameWorldComponentAccessor` |
| identical parts of five landing checks; the Raven's copy of the Rift exit check | `util.LandingSpotChecks`; `RiftExitSafety.isSafe` |
| `SparkDlcServerConnection.reset()` registered twice per connection edge | once per edge |
| `ForceRoleCommandMixin` x2, `findForceableRole` x2, `forcedRoleFor` x2 | `mixin.trait.ForceRoleCommandLockConflictMixin`, `command.WatheForcedRoles` |
| two round-end row loops | `round.end.RoundEndRows` (the two win writers stay two mixins: the core may not name traits) |
| two `applyLetterLore` TAIL editors | `mixin.wathe.LetterLoreTextMixin` |
| `HiddenEquipmentHelperMixin` + `NoellesHiddenEquipmentHelperMixin` + `NoellesHiddenEquipment` | `HiddenEquipmentHelperMixin` (HEAD and RETURN) + `NoellesHiddenEquipmentRegistry` |
| `util.ItemCooldownSync`, `cooldown.ExactItemCooldownWriter`, `trait…ExactItemCooldowns`, ~20 private `remainingTicks` | `util.ExactItemCooldowns` (modes `raiseInPlace`, `overwriteInPlace`, `setPastModifiers`), `util.ExactItemCooldownRules` |
| two wrappers of Wathe's instinct lightmap gate | `client.mixin.wathe.InstinctLightGateMixin` |
| four `renderMainHud` TAIL hooks (role kits, Depression, Preparefull, role panels) | `client.mixin.hud.MainHudDispatchMixin` |

Left separate, and why / 有意保持分开的：the collision mixins (`@WrapMethod` at priority 1100 outside Wathe's wall vs
`@Inject` inside it; renamed `Exemption…` / `LastStand…`), the three body restores (different effects and order), the
Fisher / Sabbath / Rift-exit / Swapper landing checks (different boxes, bounds and fluid rules),
`trait.replay.TraitAchievementRecords` (other guard and log line), the `UsecCooldowns.write` copies (they held the
vanilla fallbacks of the other slice), the muzzle-map clean-ups (dimension change vs disconnect).
碰撞 mixin、三种尸体复原、四种落点检查、词条成就记录、`UsecCooldowns.write` 的副本与枪口粒子表的两次清理保持分开（原因见上）。

Rules / 规则:
- **A mixin is named for its job and filed under its feature**, whatever its target; `mixin.wathe` and
  `mixin.compat.noellesroles` keep accessors and plumbing of no single feature. `move_mixins.py` keeps the position of
  every entry in its config (only the name changes), so the application order is the same.
  mixin 按其作用命名、放在其功能的包下；`mixin.wathe` 与 `mixin.compat.noellesroles` 只保留访问器与不属于单一功能的接入代码。
  脚本保持每个条目在配置中的位置，应用顺序不变。
- **Merged mixins sit in the slot of the first of the merged entries**, after a check that no other entry of that
  config hooks the same point in between (entries of one config are contiguous in Mixin's order at equal priority).
  合并后的 mixin 占用被合并条目中第一个的位置，前提是该配置中两者之间没有其他条目挂同一个点。
- **Proof.** The start-up dump (`runGameTest -PstartupOrderDump=<dir>`) of `70808d300` and of the slice, before and
  after merging the "nothing inside is optional" slice, is byte-identical (2051 lines: no registry entry, listener,
  component factory or payload moved; the merged Perfumer shop listener kept its class name). Mixin order is proved
  per merge in the commit messages and pinned by the local order tests (`ForceRoleCommandLockConflictMixinTest`,
  `GameRoundEndWinWritersOrderTest`, `LetterLoreTextMixinOrderTest`, `InstinctLightGateMixinSourceTest`,
  `MainHudDispatchTest`).
  证明：`70808d300` 与本节完成后（合并另一节前后）的启动导出逐字节相同（2051 行）；mixin 顺序在各提交说明中逐一证明，并由本地顺序测试固定。

## One name / 统一名字

Partly scripted. What a player, an admin or a reader still saw of five mods. The identifier renames are scripted
(`rename_identifiers.py` from `identifier-renames.tsv`); texts, the commands and the config file were changed by hand.
部分脚本化。玩家、管理员或读者仍能看到的“五个模组”的痕迹。标识符改名由脚本完成（`rename_identifiers.py` 按
`identifier-renames.tsv`）；文字、命令与配置文件为手工修改。

| Was / 原先 | Is / 现在 |
| --- | --- |
| Mod description and `modmenu.*` keys listing "the faction API, role buffs, traits, witch-faction roles and client assist tools in one mod" (特质) | one description of what the mod adds (词条) |
| `sparkstength:voteTime`, `sparkStrength:detectiveCaseLimit`, `sparkStrength:tabletChatInterval` registered as roots of their own by `RoleKitCommands` (shown in Tab completion) | `command_alias` rows (old literal, current command) that `legacy.LegacyCommandAliases` adds after the `command` rows (the 28 renamed roots, and since 2026-12-09 the 30 colon roots of 2.0.1): the same node, hidden by `LegacyCommandSuggestions` |
| two client config files: `config/sparkdlc.json` (`SparkDlcConfigManager`) and `config/sparkdlc-client.json` (`ScopeSettingsStore`, `MiniWitherSkinSettings`, each with its own read-merge-write) | one file `config/sparkdlc.json`: `SparkDlcConfigManager` keeps the keys `SparkDlcClientConfig` does not own (`otherKeys`) and writes them all on every save; the old file is folded in by `client.legacy.LegacyClientSettingsFold` |
| `-Dsparktraits.debugCautiousSound`, `-Dsparkassist.decorDebug` | `-Dsparkdlc.debugCautiousSound`, `-Dsparkdlc.decorDebug` (old names read by `legacy.LegacySystemProperties`, `system_property` rows) |
| log lines "SparkWitch BEAR smoke ...", "the SparkFactionAPI match record", "SparkAssist guide decoration"; `toString` "SparkStrengthRoleSkillCooldownStore[...]", "SparkStrength deny ...", "SparkWitchEmmaGunListener" | the same lines without the former mod; `FunctionRoleSkillCooldownStore[...]`, `DenyActionPolicy[...]`, `EmmaGunListener` |
| 18 item model `credit` strings and two shader headers naming a former mod as the current owner | the provenance in the past tense ("first made for SparkWitch"); licence lines unchanged |
| 75 identifiers (`isSparkWitchRole`, `onSparkWitch*`, `SPARKWITCH_*_ID`, `SPARKWITCH$*`, `SPARKTRAITS_*`, `SparkWitchManaCompatibility`, ...) | what they mean (`isSkillRole`, `onRay`, `FIEND_ID`, `sparkdlc$PISTOL_RANGE`, `WitchMana`, ...): see the table |
| 22 saved-data names carrying a former mod (`sparkwitch:stored_coins`, `SparkStrengthCapsule`, `sparktraitsConscienceGas`, `SparkWitchTrapPlacer`, `sparkwitch_duel_knight`, `sparkwitch_fisher_pufferfish`, ...) | `sparkdlc:…`, `SparkDlc…`, `sparkdlc…`, `sparkdlc_…` like their neighbours; the old names are the `private_data_name` rows, read through `legacy.LegacyDataNames` (2026-11-20, see "Saved-data names") |

### The settings fold / 设置并入

`file_fold` rows (old file, target), tried in table order: `config/sparkdlc-client.json` (SparkDLC before stage 3),
then `config/sparkwitch-client.json` (SparkWitch; read only when the former does not exist, as the `file` copy row it
replaces did). It runs in `LegacyClientNames.carryOverFiles`, after `LegacyFiles.carryOverAll` (which may create
`sparkdlc.json` from `sparkassist.json`) and before `SparkDlcConfigManager.load`.
- Lossless: every key of the old file is copied (the three scope keys, `miniWitherSkin`, any unknown key); every key
  of `sparkdlc.json` stays. The two stores never wrote the same key, so a key in both means a hand edit or a key of a
  newer version: **`sparkdlc.json` wins per key**, like every other carry-over (the file the running build writes is
  never older than one that only older builds wrote).
- Once: the target gets `"carriedOverFrom": "<old path>"`; a target that has it is never folded into again, so a
  setting changed or removed later stays as it is. An earlier build started in between rewrites `sparkdlc.json`
  without that key and without the scope keys and saves its own file; the next start folds that newer state in.
- Backup: the old file is never changed or deleted.
- Failures: an old file that is not a JSON object (broken, blank) carries nothing, is named in the log and marks the
  fold done (the old readers also treated it as the defaults); an old file or target that cannot be read, or a broken
  target, is left alone and tried again on the next start (the manager quarantines a broken target first).
- Unit tests `client.legacy.LegacyClientSettingsFoldTest`, `client.config.SparkDlcConfigManagerTest` (local); the
  client audit plants the five-mod upgrade in its real config folder and five more paths under
  `build/run/clientAudit/legacy-fold-cases/` (`LegacyClientNamesFixture`, `LegacyClientNamesCheck`).

`file_fold` 行（旧文件、目标），按表内顺序尝试：先 `config/sparkdlc-client.json`（第三阶段之前的 SparkDLC），再
`config/sparkwitch-client.json`（SparkWitch；仅在前者不存在时读取，与它取代的 `file` 复制行相同）。在
`LegacyClientNames.carryOverFiles` 中、`LegacyFiles.carryOverAll` 之后、`SparkDlcConfigManager.load` 之前执行。不丢失：旧文件的每个
键都被复制，`sparkdlc.json` 的每个键都保留；两者都有的键以 `sparkdlc.json` 为准（与其他迁移相同）。只执行一次：目标获得
`"carriedOverFrom"` 标记，带标记的目标不再被并入。旧文件绝不修改或删除。不是 JSON 对象的旧文件不带任何内容、记入日志并视为已并入；
无法读取的旧文件或目标、损坏的目标保持不动，下次启动再试。

### Saved-data names / 存档数据名

Owner decision 2026-11-20: "就数据可以改" (the saved-data names may change). Every name the mod stores inside a world,
a player, a stack, a block entity, an entity, a scoreboard or a match record that still carried a former mod's name
is now a `sparkdlc` name; the 22 `private_data_name` rows of `legacy-ids.tsv` hold old name, new name and where it
lives. Feature code names only the new name; the old one is reached only through `legacy.LegacyDataNames`, which
reads the rows backwards. Read both (the new name first, then the old), write only the new.
所有者决定（2026-11-20）：“就数据可以改”。本模组存放在世界、玩家、物品堆、方块实体、实体、计分板或对局记录里、仍带旧模组名的
每个名字都改为 `sparkdlc` 名字；`legacy-ids.tsv` 的 22 行 `private_data_name` 记录旧名字、新名字和存放位置。功能代码只写新名字；
旧名字只能经由反向读取这些行的 `legacy.LegacyDataNames` 访问。两个都读（先新后旧），只写新的。

| Where / 位置 | Names (old → new) | How old data is still read, and cleaned up / 旧数据如何读取与清理 |
| --- | --- | --- |
| item `minecraft:custom_data` (top-level key) | `sparkwitch:stored_coins`, `sparkwitch:ragpicker_loot`, `sparkwitch:fiend_moment_crowbar`, `sparkwitch:poison_apple_drink` → `sparkdlc:…`; `sparkstrength_undercover_outfit` → `sparkdlc_undercover_outfit`; `SparkStrength{Capsule,EngineerCaptureReport,MorphReagent,CoronerTemporaryGrant}` → `SparkDlc…` | `mixin.legacy.NbtComponentLegacyDataNamesMixin`: every `NbtComponent` (save and network codecs, `of`, `apply`) renames old top-level keys on a copy (`LegacyDataNames.withCurrentKeys`; the new key wins), so the readers stay as they were and the stack carries the new name from its first load |
| block entity NBT (Wathe platter, tray, bed) | `sparktraitsConscience{Poisoner,Scorpion,ScorpionPoisoner}` → `sparkdlcConscience…`; `sparkwitch:poison_apple`, `sparkwitch:poison_apple_armed` → `sparkdlc:…`; `SparkStrengthTimedBombOwner` → `SparkDlcTimedBombOwner` | the reader takes `LegacyDataNames.keyIn` (new key, else old key); `writeNbt` builds a fresh compound, so the next save has only the new key |
| entity NBT | `SparkWitchDeathRole` → `SparkDlcDeathRole` (Wathe body), `sparktraitsConscienceGas` → `sparkdlcConscienceGas` (NoellesRoles gas cloud) | the same |
| NBT inside the NoellesRoles voodoo component | `sparkwitch:judge_voodoo_actor` → `sparkdlc:judge_voodoo_actor` | the same; the sync packet still strips it |
| poison extra NBT and `player_poisoned` record (one round, in memory) | `SparkWitchTrapPlacer` → `SparkDlcTrapPlacer` | the Hunter mixin and the achievement rule (`SparkKillerRules.trapPlacer`) read the new field, else the old |
| scoreboard team (saved in `scoreboard.dat`) | `sparkwitch_duel_knight`, `sparkwitch_duel_target` → `sparkdlc_duel_…` | the duel team reset (server start, round start) also removes both old teams with their members (`LegacyDataNames.removeOldTeams`) |
| entity command tag | `sparkwitch_fisher_pufferfish` → `sparkdlc_fisher_pufferfish` | `LegacyDataNames.containsEither`: a fish with either tag is discarded when it loads untracked and by the round and shutdown sweeps, as before |

Client and server are always the same build (the handshake enforces it), so the two synced names (the platter's
armed bit, the voodoo component) need no old name on the wire; the client reads them through the same readers.
Proof: `legacy.LegacyDataNamesTest` (local: the rows, the read order, the copy, no old literal outside `legacy`) and
the game test `LegacyDataNamesGameTest` (every row through the save codec, the packet codec and `NbtComponent.of`;
the item readers on old stacks; a platter and a bed, a body, a gas cloud and the voodoo component read from old NBT
and saved again; the real duel team reset and the real Fisher sweep on leftovers of an older world).
The `KEEP` rows of these names in `namespace-overrides.tsv` and `namespace-keep.tsv` are inputs of the applied stage-2a
phase and stay as its record.
客户端与服务端总是同一版本（握手保证），因此两个同步的名字（餐盘的已布置标记、巫毒组件）在线上不需要旧名字。证明：本地单元测试
`legacy.LegacyDataNamesTest` 与游戏测试 `LegacyDataNamesGameTest`。

### Rules / 规则

- **An identifier is named for what it means**, never for the former mod that declared it; a mixin's static field
  takes the member prefix `sparkdlc$` like its other members.
  标识符按含义命名，绝不按声明它的旧模组命名；mixin 的静态字段与其他成员一样使用 `sparkdlc$` 前缀。
- **A misspelt or old command name is an alias of the legacy layer**, never a root registered by a feature. A
  feature registers one spelling: a subcommand of `/sparkdlc`.
  拼错的或旧的命令名都是兼容层的别名，绝不是功能代码注册的根节点。功能代码只注册一种写法：`/sparkdlc` 的子命令。
- **One client settings file.** A client feature that needs to persist a value keeps it in `config/sparkdlc.json`
  through `SparkDlcConfigManager.editOtherKeys` (or a model key), not in a file of its own.
  只有一个客户端设置文件：需要持久化的客户端功能通过 `SparkDlcConfigManager.editOtherKeys`（或模型键）存入 `config/sparkdlc.json`。

### Left on purpose / 有意保留

- the public facades `faction.api.SparkFactionApi` and `trait.api.SparkTraitsApi`; `SparkDlcModule` (the `provides`
  catalogue) and everything in the `legacy` packages;
- the HTTP `User-Agent` `SparkFactionAPI/<version>` of `team.CaecorthusTeamSync` (external service, owner decision);
- issue and PR references ("SparkWitch #195", "SparkStrength #135"), the licence notices and model provenance;
- local test class names that name a former mod (only callers were renamed).
- 公共门面 `SparkFactionApi` 与 `SparkTraitsApi`、`SparkDlcModule` 与 `legacy` 包中的一切；`CaecorthusTeamSync` 的 HTTP
  `User-Agent`（外部服务，由所有者决定）；（带旧名字的存档数据名已于 2026-11-20 改名，见上文“存档数据名”）；issue 与 PR 引用、许可声明与模型来源；
  以旧模组命名的本地测试类名（只改了调用方）。

`rename_identifiers.py plan` checks the table against the tree before `apply`; after the apply it reports every row
as already done (old name missing, new name present). The phase is applied and is not run again.
`rename_identifiers.py plan` 在 `apply` 之前对照源码树检查该表；应用之后它会把每一行报告为已完成。该阶段已经执行，不会再运行。
