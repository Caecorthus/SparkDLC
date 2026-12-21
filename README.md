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

- 公共大厅使用主世界 `world`。投票与倒计时留在大厅，全黑后传入独立比赛副本，结算后回大厅。同一房间只运行一场对局；开局时未进入准备区的玩家和局中加入者会前往当前地图的旁观出生点，编辑会话保持独立。
- 大厅的「身份与词条」设置全局默认值，和准备区、出生点、朝向一起保存在 `<world>/sparkdlc/lobby.nbt`。逐图设置可选继承、启用或禁用，明确选择优先于大厅，发布后随 `.sparkmap` 迁移。旧地图的禁用清单会转为逐图禁用项。只更新模板时保留目标服的大厅文件。
- 给建筑组授予 `sparkdlc.command.map.edit` 即可编辑、保存和发布各张地图，无需 OP。未设置时沿用 `sparkdlc.command.admin`（默认 2 级 OP）；明确拒绝编辑权限时，管理员也不能进入编辑器。共享大厅设置、投票开关、导入、修复与原图维护仍需管理员权限。
- 执行 `/sparkdlc map edit` 切换编辑工具；`/sparkdlc map edit on` 明确开启，`off` 完整关闭面板、取点与预览。有编辑会话时先保存草稿并等待退出确认，保存失败保留编辑现场。新服先在大厅页设置公共准备区与独立的大厅出生点；出生点可站定采用或输入 XYZ/yaw/pitch，与准备区一同保存到 `lobby.nbt`，用于进服和回大厅。区域用两角选取，完成取点默认按 **Enter**（按键可在控制设置里改）。
- 同一地图的编辑者共享工作副本与自动持久化草稿；手工发布后新对局使用新版本，进行中的对局继续使用原版本。
- Windows 和 Linux 使用同一个 SparkDLC JAR 和同一份世界存档；`<world>` 是 `server.properties` 中 `level-name` 指定的存档目录。迁移时保留目录结构，确保 `level.dat` 与 `sparkdlc/` 位于同一层。
- 模板位于 `<world>/sparkdlc/map-templates/<map>.sparkmap`（文件名省略命名空间，文件名相撞时加稳定短后缀；包内地图 ID 原样保留），统一使用 SparkMap v2。新 `.sparkmap` 直接放入 `<world>/sparkdlc/map-imports/` 根目录，程序等待复制稳定并校验完整性后，按包内 ID 自动选择命名空间和文件名；源件保留，无需手动分目录或创建标记。同 ID 同内容跳过，不同内容显示冲突，可明确输入新 ID 导入独立副本。既有 `sparkdlc/slime-templates` 嵌套模板继续读取且不被改写。启动时为已配置的旧 Anvil 地图生成缺失的模板，原图保留。比赛使用绝对游玩区与落点。
- 现代工作台采用轻浮层结构与石墨配色：左侧对象树、中间世界、右侧属性；房间落点集中显示并原位展开，XYZ 同行。操作以文字与图标呈现，仅发布动作突出；数值无文字阴影。**F7** 展开/收起，点位预览独立开关。
- 默认 **Enter** 完成取点、**Esc** 取消；**Ctrl+S** 保存草稿，**Enter** 应用数值。“回大厅”等待草稿落盘后结束会话并传送，保存失败保留副本供重试。
- 编辑模式保持门、容器和计划刻正常运行，暂停自然刷怪、随机刻、昼夜天气和生物 AI；“地图 → 高级设置 → 环境运行”临时恢复地图原规则，自然变化计入共享草稿，编辑期规则覆盖不会写入发布模板。最后成员离开后的空闲副本默认保留 30 秒，最多缓存 1 份。
- 公共准备区在独立大厅入口管理。查看工具和环境运行位于地图菜单；GUI 3 采用与背包指南相同的逆画布缩放，保持 GUI 2 的实际像素密度。
- “循环外景”按当前地图中的素材片段编排：添加片段并命名 → 两角框选源地形（Enter 完成）→ 设置显示中心与水平朝向 → 调整片段顺序、格/秒速度、前后偏移、片段间距和正反方向 → 开启循环及环境预览。周期长度由片段自动计算；素材原地保留，播放只移动呈现。片段页可传送到素材旁查看、重新框选并返回原观察位置；原素材方块修改后点“刷新素材”。源区域按预算分批加载，超过预算会给出具体原因。
- “天气与氛围”可编辑昼夜可视距离、雾、镜头晃动、内外环境音效、静态/行进、雪景、风向和密度；Wathe 固定外景范围保留在高级折叠项。未设置的字段继承原主题；环境与循环片段随草稿保存和发布，已有对局继续使用原发布版本。输入框统一使用 6px 内边距，文字、光标及点击定位对齐。
- “环境预览”使用本地独立时钟，可播放/暂停并调整预览速度，保持对局未开始和真实列车速度原样；F7 收起时继续预览，退出预览、换图或关闭编辑工具时清理。“环境运行”仍负责恢复世界自然模拟。客户端原有雪粒子模式/数量设置控制性能预算。
- 地图投票启停在编辑器的“地图 → 投票地图设置”和地图属性里；控制台、RCON 和命令方块用 `/sparkdlc mapControl [<地图> on|off]`，走同一条服务端路径，被拒绝时逐条给出原因。启用前校验已发布模板、游玩区和出生点；配置待补地图可在编辑器补齐，内容不兼容地图先查看导入诊断并复检。问题行显示具体对象、当前值和修复方法，可点击定位；房间容量可经确认按各自落点数补齐，已有正容量保留。
- 普通 Anvil 地图文件夹直接放到 `<world>/sparkdlc/map-imports/<namespace>/<map>/`，包含 `region/`，可带 `entities/`、`poi/`、`data/` 与同版 `level.dat`。复制稳定、扇区完整且源存档已关闭后自动发现；也可从“地图 → 导入地图 → 扫描导入目录”检查。原目录保持原样，旧 `<map>.importing/` 加同级 `.ready` 的显式流程继续可用。
- “导入地图”固定分为“添加地图 / 导入记录”，点击记录进入单图详情；文件导入、旧目录导入、内容兼容、配置与修复分卡显示，路径布局和技术说明默认折叠。“上次目录扫描”单独显示非空统计，单图进度归对应记录；存储维护继续使用独立入口。旧地形目录输入精确地图 ID 确认后只读生成独立模板，保留原件并默认关闭投票。加载中的源世界须先卸载；公共大厅和模组内部模拟维度保持保护。
- “任务与互动”按地图保存运输、祷告和小游戏开关、三种小游戏及刷新/冷却/代币奖励数值，随草稿与发布版本保存，原地图的关闭设置保持关闭。运输需先分配任务、起点取货并手持包裹到终点交付；祷告需在六格内连续注视雕像 100 tick，移开视线即归零。math、color_sort、cooking 通过真实界面游玩，由服务端裁决；比赛成功默认奖励 2 枚小游戏代币，可用于售货机的 minigame_token 商品，满背包时钱货保持原样。对局外试玩及管理员配置不发比赛奖励；水泵只在成功出水时累计长期取水次数。任务与代币显示在现有任务 HUD，地图详情逐项标注玩法支持与保留数据。
- 地图合集 `.zip` 也放入统一收件箱根目录，扫描后自动导入没有冲突的地图。同 ID 的地图可指定新 ID 导入独立副本。当前支持 `world2-sparkdlc` 的 Anvil/CCA、维度数据包、stage2 配置和共享地图画/家具资产布局，原包只读保留。Anvil 子目录名使用小写字母、数字、下划线、点或短横线。失败原因在面板逐文件显示，原输入与既有 `.failed` 说明保留；同名图保持原样。首次导入默认关闭投票，配置、发布并通过开启校验后再参与比赛。
- SparkMap 内容兼容预检在后台完成，地图库对待修地图显示完整缺失 ID、数量、示例坐标和修复路线，可复制诊断并逐图重新检查。扫描新文件与兼容复查分开，未变失败输入保留原原因；检查报告按包内容、规则和可证明的运行环境复用，显式复查重新执行。缺失方块、方块实体、实体、群系或属性不兼容时，保留原包，修复并复检后再进入编辑；补配置与内容兼容分开显示。
- 旧 TMM 地图可在导入诊断页选择“生成旧 TMM → Wathe 适配副本”：确认后生成独立 `<原地图>_wathe`，原地图、草稿与在用版本保持原样，已有同名副本拒绝覆盖。适配使用当前注册表已确认的别名，迁移方块／方块实体与原生嵌套物品 ID，移除旧门默认 `powered=false`，记录餐盘朝向差异；`powered=true` 和联动独有未知内容原样保留并继续列出问题。头颅含水与炼药锅沸腾等扩展属性按目标服实际模组校验。报告区分调色板／NBT迁移记录与实际问题方块数量，可复制并查看适配副本的剩余问题。
- 剩余缺失方块可在诊断页确认“创建占位修复副本”，生成独立 `<原地图>_repair`；原包保留，受影响区块的原始字节、方块实体与物品 NBT 同时备份在归档内 `repair/originals/`。进入副本后，在“修复缺失内容”中按 ID 分组查看数量和位置，定位到碰撞安全的附近飞行位置，并显示 30 秒高亮；可单处或同 ID 批量替换为指定方块的默认状态。忽略需另行确认，目标转为空气、对应失效方块实体移除，依赖它的门／任务／传送器等会失去功能；修改时已被人工更改的占位会跳过。现场替换后先保存再刷新检查；残留占位阻止发布和启用投票，全部处理后还需通过其余兼容与配置校验。旧模组物品、私有组件和玩法仍按目标依赖逐项核对，原始数据可从保留原包恢复。
- 已转换地图按模板 ID 与元数据创建比赛/编辑副本，旧原图维度退出常驻加载；普通 Anvil 文件夹和旧目录显式导入直接读取保存的地形与地图坐标组件，生成模板后按 ID 登记。既有已配置旧图的首次迁移仍使用原转换流程。比赛与编辑使用独立的按需运行世界，主世界大厅保留。
- 原图回收使用“地图 → 原图存储维护”：目录扫描覆盖注册表和磁盘实际来源，分别展示待清理、已清理与未归属旧目录及总占用。勾选待清理项（每批最多 64 张）并确认，模板副本继续独立运行；清理结束退出选择且不重建空源世界，重复请求显示本次 0 回收。模板、地图配置与未知文件保留；未归属目录仅列出，不按目录数量自动补模板或删除。失败项可重试，已清空目录一并移除。
- 每次拍摄模板会记下原图当时的文件清单。清理前会对照：原图未变时输入地图 ID 即可；拍摄后被改过或无法核对（旧模板、直接导入的模板）时不能批量清理，需逐张输入面板给出的确认短语 `<地图> changed=<N>` 或 `<地图> unverified=<N>`。清理后 `.sparkmap` 是该地图唯一的副本，请纳入服务器备份。
- 可调的 JVM 参数：`-Dsparkdlc.slimeImportMaxBytes`（导入模板的未压缩大小上限，默认 4 GiB）、`-Dsparkdlc.slimeSnapshotWaitMillis`（拍摄期间原图磁盘写入最多等待的毫秒数，默认 20000）。Zstd 原生库解压到 `java.io.tmpdir`；该目录不可执行时用 `-DZstdTempFolder=<目录>` 指到别处。
- 旧写法 `/sparkdlc:<命令>`、`/wathe:<命令>` 和五个前身模组的命令名继续可用（不出现在 Tab 补全里），命令方块与数据包函数无需修改。

Grant `sparkdlc.command.map.edit` to edit, save and publish maps without OP. An unset node inherits
`sparkdlc.command.admin` (OP level 2 by default); an explicit denial overrides that default. Shared lobby settings,
voting switches, imports, repairs and source maintenance still require administrator access.

The overworld is the shared lobby; voting and countdown stay there, then an opaque transition enters an isolated
match copy. `/sparkdlc map edit` toggles the collaborative editing tools; `on` and `off` explicitly enable or
close them. Full shutdown waits for durable draft storage and exit acknowledgement, retaining the session on failure. Drafts persist automatically and publishing is
explicit; a running match keeps its pinned snapshot. Templates use only `.sparkmap` v2, stored flat at `<world>/sparkdlc/map-templates/<map>.sparkmap` (no namespace prefix; a stable short suffix separates filename collisions while the embedded map ID stays intact). Drop a normal `.sparkmap` into `<world>/sparkdlc/map-imports/`; after a stable, complete copy, its embedded ID determines the managed namespace and filename. Source bytes are retained; identical packages are skipped, while conflicting content requires an explicit new ID for an independent copy. Existing nested `sparkdlc/slime-templates` trees keep loading and are never rewritten. A `world2-sparkdlc`-shaped bundle ZIP uses the same inbox. Maps with unused IDs import automatically with their terrain, configuration, dimension definitions and supported shared assets. Choose a new ID for a separate copy of a conflicting map. Voting stays disabled for new inbox imports until an administrator enables it. Scanning new inputs is separate from per-map compatibility rechecks, with per-file failures visible in the panel. Configured legacy Anvil maps automatically receive missing templates on startup, retaining source terrain. Map geometry and oriented spawn points use absolute coordinates. The workbench separates maps, rooms and
room spawn points in a stable object-tree / world / property workbench, using floating graphite panels and
shadow-free numeric fields.
F7 folds the workbench while point preview remains independent; Enter finishes a pick (rebindable), Esc cancels, Ctrl+S saves and
Enter applies inputs. Map voting switches live in the editor; `/sparkdlc mapControl [<map> on|off]` does the same
from the console, RCON or a command block, through the same server path, and prints why a map cannot be turned on.
Drop ordinary Anvil folders into `<world>/sparkdlc/map-imports/<namespace>/<map>/`; the scanner waits for stable files,
complete sectors and a closed source save, then captures the saved terrain without changing the folder. The explicit
`.importing` plus `.ready` workflow remains available. Import Maps holds progress, compatibility and repair, with technical
references folded by default. Fixed Add Maps / Import Records tabs open per-map details, with separate cards for content, configuration, repair and gameplay support; Source Storage Maintenance holds disk usage and cleanup. Import an existing server-known
source by confirming its exact map ID: the source remains unchanged and voting stays disabled until explicitly enabled
after configuration and compatibility acceptance. The shared lobby and internal simulation worlds stay protected.
Lobby return waits for durable draft storage.
Edit mode keeps doors and scheduled ticks active while holding natural simulation; Advanced settings → World ticking restores
the authored rules temporarily, and natural changes enter the shared draft. Idle editing copies expire after 30 seconds, with at most one idle copy retained.
The public ready area and oriented lobby spawn have their own lobby entries; capture the current pose or edit XYZ/yaw/pitch, then save both atomically to `lobby.nbt`. Viewing tools live in the map menu; GUI scale 3 uses the inventory reader's inverse canvas convention to keep GUI scale 2 pixel density.
Lobby role and trait defaults live in the same `<world>/sparkdlc/lobby.nbt` file. Explicit per-map choices override them and travel with the published `.sparkmap`; replacing only templates preserves the destination lobby. Players outside the ready area and late arrivals spectate the single running match.
Looping scenery composes selected terrain clips from the current map: add/name clips, select two source corners,
set a display center and horizontal heading, arrange the order, then choose speed (blocks/second), forward offset,
gap and direction. Loop length is derived from the clip bounds. Visit original terrain and return to the previous
observation point; refresh source terrain after editing its blocks. Source loading is bounded and reports budget failures.
Weather & ambience edits per-map visibility, fog, camera shake, audio, motion, snow, wind and density; old fixed
Wathe scenery parameters remain in an advanced fold. All editor inputs use a consistent 6px text/caret inset.
Unset fields inherit the existing theme; environment travels with drafts and published versions. Environment preview has
its own local clock, playback and speed without starting a round or changing actual train speed. F7 preserves preview;
leaving the map or closing the tools clears it. World ticking remains the independent natural-simulation control,
and the client's snow settings remain its particle budget.

## 联动地图转换 / Partner map conversion

使用 Python 3.14 标准库即可离线运行独立工具；Windows 可把 `.sremap` 文件或文件夹拖到 `tools/sremap_convert/sremap2sparkmap.bat`。命令行用 `python tools/sremap_convert/sremap2sparkmap.py probe <输入>` 检查，或 `convert <输入> -o <输出目录>` 转换。工具校验源容器与压缩流，保留源文件，已有输出拒绝覆盖，生成 `.sparkmap` 及逐项转换报告。

源格式缺少的房间容量保留为待配置，导入后先在地图编辑器检查再启用投票。源地图的模组方块 ID 原样保留；报告列出命名空间和缺失内容，目标服需匹配对应方块/资源。转换文件可通过真实 SparkMap reader 与原生世界读取，具体玩法、光照与模组依赖仍按报告逐项核对。

## 任务指引 / Task navigation

对局中按 **B** 开关任务指引：顶部指南条同时显示未完成的睡觉、进食和饮用任务，任务点按实际模型描边，金色粒子轨迹会切换到明显更近的可达任务。携带食物或饮品时，对应任务的指引仍保留；重算和跳跃期间标记持续显示。指南条整体放大，标记拥挤时仍保持水平单排。停电期间指引暂时隐藏，结束后按开关状态恢复。暂时停用室外呼吸任务的导航，原生呼吸任务照常完成。每局默认关闭，按键可在控制设置中重绑。

Press **B** during a round to toggle task navigation. The enlarged compass and model outlines show unfinished sleep,
food and drink targets together, while one terrain-aware golden trail switches to a meaningfully nearer reachable task.
Carried supplies keep their unfinished task guidance; markers stay visible through route rebuilds and jumps, and crowded
icons share one horizontal row. Guidance hides during a blackout and returns afterwards if it was on. Outside breathing
navigation is temporarily paused; the breathing task still works normally.
Navigation starts disabled each round; rebind the key in Controls.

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
