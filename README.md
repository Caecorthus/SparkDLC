# SparkDLC

Spark Wathe 的 DLC：为 Wathe 加入新的职业与阵营、职业改动、词条、物品与破坏玩法，并附带游戏内指南、成就与设置。它是一个
Fabric mod（Minecraft 1.21.1，需要 Spark 版 Wathe 与 NoellesRoles），由原来的 SparkFactionAPI、SparkStrength、
SparkTraits、SparkWitch、SparkAssist 五个附属融合而成。

Spark Wathe DLC: new roles and factions, reworked roles, traits, items and sabotage for Wathe, with an in-game
guidebook, achievements and settings. One Fabric mod for Minecraft 1.21.1 (needs Spark-era Wathe and NoellesRoles),
made from the five former add-ons SparkFactionAPI, SparkStrength, SparkTraits, SparkWitch and SparkAssist.

## 安装 / Install

- 把 `sparkdlc-<版本>.jar` 放进 `mods`，并**移除**原来的五个 jar（`sparkfactionapi`、`sparkstrength`、`sparktraits`、
  `sparkwitch`、`sparkassist`）。SparkDLC 已经包含它们，不能同时安装。服务端和客户端都要装同一个版本。
- 所有内容都在唯一的命名空间 `sparkdlc` 下（例如 `sparkdlc:m67`、`config/sparkdlc.json`）；命令集中在 `/sparkdlc` 与
  `/wathe` 两个根下（例如 `/sparkdlc forceAbility`、`/wathe gameSettings`）。
- 旧名字继续可用：用五个旧 mod 或更早的 SparkDLC 保存的存档、物品、职业与词条数据、成就统计、按键绑定和设置会自动读取。
  命令的规范写法是空格子命令（`/sparkdlc setMana`、`/wathe start`）；旧写法（`/sparkdlc:setMana`、`/wathe:start`、
  `/sparkwitch:setMana` 等）在聊天栏、命令方块和数据包函数里仍然执行同一条命令，只是不再出现在 Tab 补全里。
  客户端设置集中在 `config/sparkdlc.json`，旧设置在首次启动时并入，原文件保留作备份。
- 针对旧命名空间（`sparkwitch:…`、`sparkstrength:…` 等）制作的资源包和数据包不会被转换，需要改成 `sparkdlc:`。

Put `sparkdlc-<version>.jar` into `mods` on both sides and remove the five legacy jars; SparkDLC contains them and
cannot be installed next to them. Content uses the single namespace `sparkdlc` (`sparkdlc:m67`,
`config/sparkdlc.json`), and commands use `/sparkdlc` and `/wathe` subcommands, such as `/sparkdlc forceAbility`.
Worlds, items, role and trait data, achievement statistics, key bindings and settings saved under earlier names are
still read. The older command spellings (`/sparkdlc:setMana`, `/wathe:start`, `/sparkwitch:setMana`, ...) still run
the same commands in chat, command blocks and data-pack functions; they are only hidden from Tab completion. Client settings now live in one file,
`config/sparkdlc.json`; older settings files are folded into it on first start and kept as backups. Resource packs
and data packs written for the old namespaces are not translated and have to use `sparkdlc:`.

## 地图工作流 / Map workflow

- 公共大厅使用主世界 `world`。投票与倒计时留在大厅，全黑后传入独立比赛副本，结算后回大厅；局中加入按旁观处理。
- 管理员执行 `/sparkdlc map edit` 打开地图面板；新服先在大厅页设置公共准备区。区域用两角选取，出生点和房间落点可站定拾取位置及朝向，完成取点默认按 **Enter**（按键可在控制设置里改）。
- 同一地图的编辑者共享工作副本与自动持久化草稿；手工发布后新对局使用新版本，进行中的对局继续使用原版本。
- 模板位于 `<world>/sparkdlc/slime-templates/<namespace>/<map>.sparkmap`，统一使用 SparkMap v2。启动时为已配置的旧 Anvil 地图自动生成缺失的模板；已有模板直接复用，原图保留。地图文件导入使用 `.importing.sparkmap`；比赛使用绝对游玩区与落点。
- 现代工作台采用轻浮层结构与石墨配色：左侧对象树、中间世界、右侧属性；房间落点集中显示并原位展开，XYZ 同行。操作以文字与图标呈现，仅发布动作突出；数值无文字阴影。**F7** 展开/收起，点位预览独立开关。
- 默认 **Enter** 完成取点、**Esc** 取消；**Ctrl+S** 保存草稿，**Enter** 应用数值。“回大厅”等待草稿落盘后结束会话并传送，保存失败保留副本供重试。
- 编辑模式保持门、容器和计划刻正常运行，暂停自然刷怪、随机刻、昼夜天气和生物 AI；“地图 → 高级设置 → 环境运行”临时恢复地图原规则，自然变化计入共享草稿，编辑期规则覆盖不会写入发布模板。最后成员离开后的空闲副本默认保留 30 秒，最多缓存 1 份。
- 公共准备区在独立大厅入口管理。查看工具和环境运行位于地图菜单；GUI 3 采用与背包指南相同的逆画布缩放，保持 GUI 2 的实际像素密度。
- 地图投票启停在编辑器的“地图 → 投票地图设置”和地图属性里；控制台、RCON 和命令方块用 `/sparkdlc mapControl [<地图> on|off]`，走同一条服务端路径，被拒绝时逐条给出原因。启用前校验已发布模板、游玩区和出生点；待修地图仍可在编辑器补齐配置。
- 无配置原版地图放到 `<world>/sparkdlc/map-imports/<namespace>/<map>.importing/`，其中包含 `region/`，可带 `entities/`、`poi/`、`data/` 与同版 `level.dat`。复制全部完成后，在目录同级创建 `<map>.importing.ready`，再从“地图 → 导入与原图文件 → 立即扫描”导入。
- 导入目录名使用小写字母、数字、下划线、点或短横线；同名地图安全拒绝，失败保留原输入并写同级 `.failed` 原因。没有地图配置或 `level.dat` 的输入仍可进入地图库编辑，默认停用投票；配置、发布并通过开启校验后再参与比赛。
- 已转换地图按模板 ID 与元数据创建比赛/编辑副本，旧原图维度退出常驻加载；首次 Anvil 导入只在转换期间使用源世界。模板导入直接注册档案，保留独立的按需运行世界与主世界大厅。
- 原图回收使用“地图 → 导入与原图文件”：目录扫描覆盖注册表和磁盘实际来源，分别展示待清理、已清理与未归属旧目录及总占用。勾选待清理项（每批最多 64 张）并确认，模板副本继续独立运行；清理结束退出选择且不重建空源世界，重复请求显示本次 0 回收。模板、地图配置与未知文件保留；未归属目录仅列出，不按目录数量自动补模板或删除。失败项可重试，已清空目录一并移除。
- 每次拍摄模板会记下原图当时的文件清单。清理前会对照：原图未变时输入地图 ID 即可；拍摄后被改过或无法核对（旧模板、直接导入的模板）时不能批量清理，需逐张输入面板给出的确认短语 `<地图> changed=<N>` 或 `<地图> unverified=<N>`。清理后 `.sparkmap` 是该地图唯一的副本，请纳入服务器备份。
- 可调的 JVM 参数：`-Dsparkdlc.slimeImportMaxBytes`（导入模板的未压缩大小上限，默认 4 GiB）、`-Dsparkdlc.slimeSnapshotWaitMillis`（拍摄期间原图磁盘写入最多等待的毫秒数，默认 20000）。Zstd 原生库解压到 `java.io.tmpdir`；该目录不可执行时用 `-DZstdTempFolder=<目录>` 指到别处。
- 旧写法 `/sparkdlc:<命令>`、`/wathe:<命令>` 和五个前身模组的命令名继续可用（不出现在 Tab 补全里），命令方块与数据包函数无需修改。

The overworld is the shared lobby; voting and countdown stay there, then an opaque transition enters an isolated
match copy. `/sparkdlc map edit` opens the collaborative editor. Drafts persist automatically and publishing is
explicit; a running match keeps its pinned snapshot. Templates use only `.sparkmap` v2, with `.importing.sparkmap`
inputs. Configured legacy Anvil maps automatically receive a template on startup when none exists; existing templates are reused and source terrain is retained. Map geometry and oriented spawn points use absolute coordinates. The workbench separates maps, rooms and
room spawn points in a stable object-tree / world / property workbench, using floating graphite panels and
shadow-free numeric fields.
F7 folds the workbench while point preview remains independent; Enter finishes a pick (rebindable), Esc cancels, Ctrl+S saves and
Enter applies inputs. Map voting switches live in the editor; `/sparkdlc mapControl [<map> on|off]` does the same
from the console, RCON or a command block, through the same server path, and prints why a map cannot be turned on.
Drop unconfigured Anvil dimensions into `<world>/sparkdlc/map-imports/<namespace>/<map>.importing/`, create its
sibling `<map>.importing.ready` after copying, then scan in the editor. Imported maps remain disabled until their
published configuration passes validation. Lobby return waits for durable draft storage.
Edit mode keeps doors and scheduled ticks active while holding natural simulation; Advanced settings → World ticking restores
the authored rules temporarily, and natural changes enter the shared draft. Idle editing copies expire after 30 seconds, with at most one idle copy retained.
The public ready area has its own lobby entry. Viewing tools live in the map menu; GUI scale 3 uses the inventory reader's inverse canvas convention to keep GUI scale 2 pixel density.

## 任务指引 / Task navigation

对局中按 **B** 开关任务指引：顶部指南条同时显示未完成的睡觉、进食和饮用任务，任务点按实际模型描边，金色粒子轨迹会切换到明显更近的可达任务。携带食物或饮品时，对应任务的指引仍保留；重算和跳跃期间标记持续显示。指南条整体放大，标记拥挤时仍保持水平单排。停电期间指引暂时隐藏，结束后按开关状态恢复。暂时停用室外呼吸任务的导航，原生呼吸任务照常完成。每局默认关闭，按键可在控制设置中重绑。在控制设置里改键时会弹出一个小窗口，它也接受带 Ctrl / Alt / Shift 的组合键（例如 Alt + V）。

Press **B** during a round to toggle task navigation. The enlarged compass and model outlines show unfinished sleep,
food and drink targets together, while one terrain-aware golden trail switches to a meaningfully nearer reachable task.
Carried supplies keep their unfinished task guidance; markers stay visible through route rebuilds and jumps, and crowded
icons share one horizontal row. Guidance hides during a blackout and returns afterwards if it was on. Outside breathing
navigation is temporarily paused; the breathing task still works normally.
Navigation starts disabled each round; rebind the key in Controls.
In Controls, a key is changed in a small window that also accepts combinations with Ctrl / Alt / Shift (e.g. Alt + V).

## 代码结构 / Code layout

代码按功能组织，而不是按原来的五个 mod：职业在 `role.<类别>.<职业>`（类别为 civilian、killer、neutral、jiahao、witch、
special），词条在 `trait`，阵营、回合结算与冷却等共享核心在 `faction`、`round`、`cooldown`，指南、成就、设置与 Ponder 在
`guidebook`、`achievement`、`client.settings`、`ponder`，客户端代码在 `client.*`，全部 mixin 在 `mixin.*` 与
`client.mixin.*`（两个 mixin 配置）。旧名字只在兼容层 `legacy` 包里出现。各部分的说明见 [`CONTEXT.md`](CONTEXT.md)
以及 `docs/core`、`docs/roles`、`docs/client-helpers`；统一化的全过程与脚本见 [`tools/unify/README.md`](tools/unify/README.md)。

Code is organised by function, not by the five former mods: roles in `role.<category>.<role>`, traits in `trait`,
the shared core (factions, round end, cooldowns) in `faction`, `round`, `cooldown`, the guidebook, achievements,
settings and Ponder in `guidebook`, `achievement`, `client.settings`, `ponder`, client code in `client.*`, every
mixin in `mixin.*` / `client.mixin.*` (two mixin configs). Old names appear only in the compatibility layer, the
`legacy` packages. [`CONTEXT.md`](CONTEXT.md) is the map, with notes in `docs/core`, `docs/roles` and
`docs/client-helpers`; [`tools/unify/README.md`](tools/unify/README.md) records how the five mods became one.

启动只有一个入口：通用端 `SparkDLC`、客户端 `client.SparkDLCClient`，各自的入口方法就是按顺序排列的启动步骤清单。步骤顺序
属于行为（同一事件的监听器按注册顺序执行），不要随意调整；`./gradlew runGameTest -PstartupOrderDump=<目录>` 会按顺序写出
启动时注册的内容，便于比较两个构建。

The mod starts through one entry, `SparkDLC` and `client.SparkDLCClient`, whose entry methods are the ordered list
of start-up steps. The order is behaviour (listeners on one event run in registration order), so do not reorder it
casually; `./gradlew runGameTest -PstartupOrderDump=<dir>` writes what the start-up registered, in order, so that
two builds can be compared.

## 构建与验证 / Build and verify

需要 Java 21。Requires Java 21.

```bash
./gradlew build            # 编译并打包，产物在 build/libs/（不运行测试和校验）
./gradlew verifyAll        # 全部校验任务（gradle/verify/*.gradle，按校验内容分组）
./gradlew runGameTest      # 无界面启动真实服务器，审计所有通用端 mixin 并运行兼容性测试
./gradlew runClientAudit   # 启动真实客户端约半分钟，审计所有客户端 mixin 与旧设置迁移后自动退出
./gradlew test             # 单元/契约测试（src/test 仅本地保存，不进 git）
```

地图工作流的 GameTest 使用独立运行目录，避免共享大厅、投票和地图缓存互相干扰。按套件分别运行：

```bash
./gradlew runGameTest -PmapWorkflowSuite=native
# Other suites: saveddata, imports, editor, reset, editorvote, retirement, commands, control, service
```

Published suites create their own small fixtures. The editor suite keeps shared-draft publication, restart recovery and statistics failure/retry regressions; large-map memory profiling and extended lifecycle stress audits remain local development tools.

## 历史 / History

五个旧仓库的完整提交历史都合并在本仓库中（包名与路径已改写），`git log --follow` 和 `git blame` 可以一直追溯到
旧仓库的每一次提交；提交信息里的 `#123` 已改写成 `Caecorthus/<旧仓库>#123`。之后旧仓库若还有新提交，可按
[`tools/fusion/README.md`](tools/fusion/README.md) 的步骤合并进来。

The full histories of the five legacy repositories are merged in (with packages and paths rewritten), so
`git log --follow` and `git blame` reach every legacy commit; `#123` in their messages became
`Caecorthus/<legacy repo>#123`. [`tools/fusion/README.md`](tools/fusion/README.md) explains how to bring in later
legacy commits.

## 许可 / License

代码为 AGPL-3.0-only，材质见 [`LICENSE-TEXTURES.md`](LICENSE-TEXTURES.md)，第三方声明见
[`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。
