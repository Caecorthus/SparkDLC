package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.civilian.bear.BearItems;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.factor.WitchFactorService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.PlayerMoodComponent.Task;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.Nullable;

/**
 * One picture of {@code ./gradlew runHudSnapshot}: the state the local player is put into before the screenshot.
 * {@link #ALL} is the whole list; add a line there to get another picture. {@code -PhudSnapshotCases=a,b} picks a
 * subset by {@link #name}.
 * {@code ./gradlew runHudSnapshot} 的一张图片：截图前本地玩家被置入的状态。{@link #ALL} 是完整列表；在那里加一行即可多出一张图片。
 * {@code -PhudSnapshotCases=a,b} 按 {@link #name} 选取其中一部分。
 *
 * @param name       file name of the picture, without extension / 图片文件名（不含扩展名）
 * @param role       the Wathe role of the player; its mood type decides civilian (REAL) or killer (FAKE) drawing /
 *                   玩家的 Wathe 身份；其心情类型决定按平民（REAL）还是杀手（FAKE）绘制
 * @param mood       mood value, {@code -1..1}; only a REAL role has one (Wathe reports 1 for the others) /
 *                   心情值，{@code -1..1}；只有 REAL 身份才有（其余身份 Wathe 一律报告 1）
 * @param tasks      the active mood tasks, at most one per kind, in the order of their rows from top to bottom /
 *                   进行中的心情任务，每种至多一个，按其行自上而下的顺序
 * @param healthMode the server-wide body-health switch / 全服部位血量开关
 * @param health     health per {@link BodyPart}, in declaration order / 各 {@link BodyPart} 的血量，按声明顺序
 * @param psycho     whether Wathe's psycho mode is active on the player / 玩家是否处于 Wathe 的狂暴模式
 * @param inventory  null for a HUD case; otherwise the inventory staged before Wathe's in-round inventory screen is
 *                   opened and shot (an {@code inv_} case) / HUD 用例为 null；否则为打开并拍摄 Wathe 局内背包界面之前布置的
 *                   背包内容（{@code inv_} 用例）
 * @param guiScale   the GUI scale of the picture; the window stays 1280x720 / 图片的 GUI 缩放；窗口保持 1280x720
 * @param conditions the body conditions staged on top of the health ({@link HudSnapshotConditions#NONE} for most
 *                   cases) / 在血量之上布置的伤病状态（大多数用例为 {@link HudSnapshotConditions#NONE}）
 * @param spectators null, or the scene of a spectator case ({@code spec_}): the player is killed into a spectator
 *                   who watches stand-in passengers ({@link HudSnapshotSpectators}); the picture is the HUD's, like a
 *                   HUD case, at the inventory cases' scaled sizes / 为 null，或旁观者用例（{@code spec_}）的场景：玩家被杀死
 *                   成为旁观者，观看替身乘客（{@link HudSnapshotSpectators}）；图片与 HUD 用例一样拍 HUD，缩放后尺寸与背包用例相同
 * @param language   the client language of the picture ({@link HudSnapshotRunDirectory#LANGUAGE} unless a case asks for
 *                   another) / 图片的客户端语言（除非用例另有要求，否则为 {@link HudSnapshotRunDirectory#LANGUAGE}）
 */
record HudSnapshotCase(String name, Role role, float mood, List<Task> tasks, boolean healthMode, int[] health,
        boolean psycho, @Nullable HudSnapshotInventory inventory, int guiScale, HudSnapshotConditions conditions,
        @Nullable HudSnapshotSpectators spectators, String language) {

    /** A HUD or inventory case, in the run's own language. / HUD 或背包用例，使用本次运行自身的语言。 */
    HudSnapshotCase(String name, Role role, float mood, List<Task> tasks, boolean healthMode, int[] health,
            boolean psycho, @Nullable HudSnapshotInventory inventory, int guiScale, HudSnapshotConditions conditions) {
        this(name, role, mood, tasks, healthMode, health, psycho, inventory, guiScale, conditions, null,
                HudSnapshotRunDirectory.LANGUAGE);
    }

    private static HudSnapshotConditions manyEffects() {
        return HudSnapshotConditions.heavyBleeding(BodyPart.CHEST, BodyPart.LEFT_ARM)
                .fractured(BodyPart.RIGHT_ARM)
                .with(HudSnapshotConditions.Effect.FEAR, HudSnapshotConditions.Effect.BLOODLUST,
                        HudSnapshotConditions.Effect.VIGOR, HudSnapshotConditions.Effect.SPEED_II,
                        HudSnapshotConditions.Effect.STRENGTH_IV,
                        HudSnapshotConditions.Effect.NIGHT_VISION, HudSnapshotConditions.Effect.SLOWNESS,
                        HudSnapshotConditions.Effect.WEAKNESS_III,
                        HudSnapshotConditions.Effect.MINING_FATIGUE_IV,
                        HudSnapshotConditions.Effect.BAD_OMEN_II);
    }

    /**
     * Every case, in the order they are shot. Health values are head, chest, abdomen, left arm, right arm, left leg,
     * right leg, left foot, right foot.
     * 全部用例，按拍摄顺序。血量依次为头、胸、腹、左臂、右臂、左腿、右腿、左脚、右脚。
     */
    static final List<HudSnapshotCase> HUD = List.of(
            civilian("civilian_mixed", 0.87f, Task.SLEEP, Task.EAT, Task.DRINK)
                    .withHealth(35, 85, 22, 0, 60, 65, 40, 0, 9),
            civilian("civilian_full", 1.0f, Task.EAT),
            civilian("civilian_low_mood", 0.15f, Task.OUTSIDE, Task.DRINK).withHealthPercent(100, 84, 68, 52, 36, 20, 5, 60, 15),
            // Below zero Wathe draws its breakdown warning; it kills only at -1. / 低于零时 Wathe 显示崩溃警告；到 -1 才致死。
            civilian("civilian_breakdown", -0.5f, Task.SLEEP, Task.EAT, Task.DRINK)
                    .withHealth(35, 85, 22, 0, 60, 65, 40, 0, 9),
            civilian("health_mode_off", 0.41f, Task.SLEEP, Task.DRINK).withHealthMode(false),
            // Noa, a REAL-mood civilian whose sanity value is never shown (owner 2026-11-04): her cyan flag with no
            // percentage beside it; compare civilian_mixed. 诺亚：理智类型为 REAL 的平民，其理智值从不显示（所有者
            // 2026-11-04）：青色旗帜，旁边没有百分比；对照 civilian_mixed。
            civilian("noa", 0.87f, Task.SLEEP, Task.EAT, Task.DRINK).withRole(SparkDlcRoles.noa())
                    .withHealth(35, 85, 22, 0, 60, 65, 40, 0, 9),
            killer("killer", Task.EAT, Task.OUTSIDE),
            killer("psycho").withPsycho(true),
            civilian("no_tasks", 0.7f));

    /**
     * The inventory cases at the default GUI scale. Each opens Wathe's {@code LimitedInventoryScreen} after its state
     * has reached the client. Rys-T durability is 70 and the Bodyguard vest's 110, so both are shown partly worn.
     * 默认 GUI 缩放下的背包用例。每个都在其状态到达客户端之后打开 Wathe 的 {@code LimitedInventoryScreen}。Rys-T 耐久为 70，
     * 保镖背心为 110，因此两者都显示为部分磨损。
     */
    static final List<HudSnapshotCase> INVENTORY = inventoryCases();

    /**
     * The spectator cases (spectator health HUD, health mode): the player eliminated, watching living stand-ins. The
     * dead player of {@code spec_card} is a killer, whose top-right money row a dead killer may still be shown; the
     * roster must stay below it.
     * 旁观者用例（旁观者血量 HUD，健康模式）：玩家已出局，观看存活的替身。{@code spec_card} 中的死者是杀手，死亡的杀手仍可能看到右上角的
     * 金钱行；名单必须保持在其下方。
     */
    static final List<HudSnapshotCase> SPECTATOR = List.of(
            // The focus card: the crosshair on a damaged, bleeding, fractured passenger 4 blocks ahead.
            // 焦点卡：准星对准前方 4 格处一名受伤、出血且骨折的乘客。
            spectator("spec_card", WatheRoles.KILLER, HudSnapshotSpectators.six(HudSnapshotSpectators.View.AIM)),
            // The same in English: other label widths in the card's grid. / 英文版同一场景：卡片网格中的标签宽度不同。
            spectator("spec_card_en", WatheRoles.KILLER, HudSnapshotSpectators.six(HudSnapshotSpectators.View.AIM))
                    .inLanguage("en_us"),
            // More living players than the roster holds; nobody in the crosshair, so no card.
            // 存活玩家多于名单容量；准星下无人，因此没有卡片。
            spectator("spec_roster_many", WatheRoles.CIVILIAN, HudSnapshotSpectators.crowd()),
            // Watching the damaged passenger through its eyes. / 以受伤乘客的视角观看。
            spectator("spec_first_person", WatheRoles.CIVILIAN,
                    HudSnapshotSpectators.six(HudSnapshotSpectators.View.EYES)));

    /**
     * The bottom-left status-effect row (owner 2026-12-04, 2026-12-07): fourteen badges of every colour family and
     * shape, from the body conditions (heavy bleeding on two parts, a broken arm with its pain and tremor, Fear,
     * Bloodlust, Vigor) and vanilla effects of several levels. The HUD row shows the first few and a "+N" circle (fewer
     * at GUI scale 3, 427 wide, than at 2); a button in the inventory opens all of them by category.
     * 左下角状态效果行（所有者 2026-12-04、2026-12-07）：十四个徽章，涵盖所有色系与形状，来自伤病状态（两个部位重度出血、手臂骨折
     * 及其疼痛与战栗、恐惧、嗜血、活力）与多种等级的原版效果。HUD 效果行显示前几个和一个“+N”圆圈（GUI 缩放 3、宽 427 时比缩放 2 更少）；背包中的按钮按分类打开全部效果。
     */
    static final List<HudSnapshotCase> EFFECTS = List.of(
            civilian("hud_effects", 0.87f, Task.SLEEP, Task.EAT)
                    .withHealth(35, 60, 70, 45, 50, 65, 65, 18, 15)
                    .withConditions(manyEffects()),
            // The same effects in the inventory, the cursor on the effects button beside the body-part figure (its
            // tooltip). / 背包中的同一批效果，光标停在身体部位示意图旁的效果按钮上（显示其提示框）。
            inventory("inv_effects", WatheRoles.CIVILIAN, HudSnapshotInventory.builder()
                    .slot(0, () -> WatheItems.KEY)
                    .build().withHover(HudSnapshotInventory.Hover.EFFECT))
                    .withHealth(35, 60, 70, 45, 50, 65, 65, 18, 15)
                    .withConditions(manyEffects()),
            // The button pressed: every effect by category on the effects screen. / 按下按钮：效果界面按分类列出全部效果。
            inventory("inv_effects_screen", WatheRoles.CIVILIAN, HudSnapshotInventory.builder()
                    .slot(0, () -> WatheItems.KEY)
                    .build().withHover(HudSnapshotInventory.Hover.EFFECT).withPress())
                    .withHealth(35, 60, 70, 45, 50, 65, 65, 18, 15)
                    .withConditions(manyEffects()));

    /**
     * Every case, in the order they are shot: the HUD cases, the inventory cases at GUI scale 3, then the same
     * inventory cases at GUI scale 2 ({@code <name>@2}, 640x360 scaled), then the spectator cases at the same two
     * scales, then the status-effect cases at the same two scales.
     * 全部用例，按拍摄顺序：HUD 用例、GUI 缩放 3 下的背包用例，然后是 GUI 缩放 2 下的同一批背包用例（{@code <名字>@2}，缩放后
     * 640x360），然后是两种缩放下的旁观者用例，最后是两种缩放下的状态效果用例。
     */
    static final List<HudSnapshotCase> ALL = Stream.of(HUD.stream(), INVENTORY.stream(),
            INVENTORY.stream().map(snapshotCase -> snapshotCase.atGuiScale(2)), SPECTATOR.stream(),
            SPECTATOR.stream().map(snapshotCase -> snapshotCase.atGuiScale(2)), EFFECTS.stream(),
            EFFECTS.stream().map(snapshotCase -> snapshotCase.atGuiScale(2))).flatMap(cases -> cases).toList();

    private static List<HudSnapshotCase> inventoryCases() {
        HudSnapshotCase bear = inventory("inv_bear", SparkDlcRoles.bear(), HudSnapshotInventory.builder()
                .slot(0, () -> BearItems.M32A1)
                .slot(1, () -> WatheItems.KEY)
                .slot(27, () -> BearItems.SMOKE_ROUND, 3, 0)
                .slot(38, SparkDlcItems::bodyguardVest, 1, 40)
                .slot(39, () -> BearItems.RYS_T, 1, 25)
                .headset(() -> BearItems.EARPLUGS)
                // Between the shop's prices (50, 75, 100): some affordable, some not. / 介于商店价格之间：有的买得起，有的买不起。
                .balance(60)
                .build()).withHealth(20, 50, 70, 60, 31, 65, 12, 20, 4);
        HudSnapshotCase civilian = inventory("inv_civilian", WatheRoles.CIVILIAN, HudSnapshotInventory.builder()
                .slot(0, () -> WatheItems.KEY)
                .slot(1, () -> WatheItems.LETTER)
                .slot(27, () -> WatheItems.MOJITO)
                .slot(28, () -> WatheItems.NOTE)
                .slot(29, () -> WatheItems.CHAMPAGNE)
                .build()).withHealth(35, 85, 22, 0, 60, 65, 40, 0, 9);
        HudSnapshotCase killer = inventory("inv_killer", WatheRoles.KILLER, HudSnapshotInventory.builder()
                .slot(0, () -> WatheItems.KNIFE)
                .slot(1, () -> WatheItems.LOCKPICK)
                .balance(250)
                .build());
        // Overflow: a killer shop with 30 stand-in entries more than its own, and a Magician with a 20-player roster, more
        // heads than one page under its four actions. (The cases that clicked a 2026-11-30 panel's ▶ arrow went with
        // that layout.) 溢出：杀手商店在自身商品之外再加 30 个替身商品；魔术师有 20 人名单，其四个动作之下的头像超过一页。（点击
        // 2026-11-30 面板 ▶ 箭头的用例随该布局一并移除。）
        HudSnapshotCase shopPaged = inventory("inv_shop_paged", WatheRoles.KILLER, HudSnapshotInventory.builder()
                .slot(0, () -> WatheItems.KNIFE)
                .balance(250)
                .extraShop(30)
                .build());
        HudSnapshotCase skillsPaged = inventory("inv_skills_paged", SparkDlcRoles.magician(),
                HudSnapshotInventory.builder()
                        .slot(0, () -> WatheItems.KNIFE)
                        .balance(100)
                        .roster(20)
                        .build());
        // Body conditions (shown in the HUD body figure's part tooltips): heavy bleeding on the chest, left arm and left leg,
        // fractures on the right arm and left leg, Fear and Bloodlust; pain (the fractures) and tremor (Fear) follow from the server tick, so
        // the head shows pain, tremor, fear and bloodlust. 伤病状态（显示在 HUD 身体示意图的部位提示框中）：胸部、左臂与左腿重度出血，右臂与左腿骨折，
        // 恐惧与嗜血；疼痛（骨折）与战栗（恐惧）由服务端 tick 跟进，因此头部显示疼痛、战栗、恐惧与嗜血。
        HudSnapshotCase conditions = inventory("inv_conditions", WatheRoles.CIVILIAN, civilian.inventory)
                .withHealth(30, 60, 70, 45, 50, 40, 65, 20, 20)
                .withConditions(HudSnapshotConditions.heavyBleeding(BodyPart.CHEST, BodyPart.LEFT_ARM, BodyPart.LEFT_LEG)
                        .fractured(BodyPart.RIGHT_ARM, BodyPart.LEFT_LEG)
                        .with(HudSnapshotConditions.Effect.FEAR, HudSnapshotConditions.Effect.BLOODLUST));
        // The feet on the HUD body figure: the left foot fractured, the right one bleeding heavily, both
        // damaged; the cursor on the fractured foot lists its statuses. (The destroyed foot is inv_civilian's left one.)
        // HUD 身体示意图上的双脚：左脚骨折、右脚重度出血，两只都受损；光标停在骨折的脚上，列出其状态。（损毁的脚见 inv_civilian 的左脚。）
        HudSnapshotCase feet = inventory("inv_feet", WatheRoles.CIVILIAN,
                civilian.inventory.withHover(HudSnapshotInventory.Hover.LEFT_FOOT))
                .withHealth(35, 85, 70, 60, 60, 65, 65, 12, 6)
                .withConditions(HudSnapshotConditions.heavyBleeding(BodyPart.RIGHT_FOOT).fractured(BodyPart.LEFT_FOOT));
        return List.of(
                civilian,
                killer,
                // The Bandit: his parts and rounds are the shop's second semantic page, so the 商店 header shows its
                // page arrows. 强盗：配件与子弹是商店的第二个语义页，因此“商店”标题栏显示翻页箭头。
                inventory("inv_bandit", Noellesroles.BANDIT, HudSnapshotInventory.builder()
                        .slot(0, () -> WatheItems.KNIFE)
                        .slot(1, () -> WatheItems.LOCKPICK)
                        .balance(250)
                        .build()),
                bear,
                // The Grand Witch: her Witch Factor passes the owner card's skill panel gate
                // (WitchSkillPresentationRules), so the card shows its "职业技能" section.
                // 大魔女：她的魔女因子通过信息卡的技能面板资格（WitchSkillPresentationRules），因此卡片显示“职业技能”分节。
                inventory("inv_witch", SparkDlcRoles.grandWitch(), HudSnapshotInventory.builder()
                        .slot(0, () -> WatheItems.KNIFE)
                        .slot(1, () -> WatheItems.KEY)
                        .witchSkill(WitchFactorService.SKILL_ID)
                        .build()),
                inventory("inv_magician", SparkDlcRoles.magician(), HudSnapshotInventory.builder()
                        .slot(0, () -> WatheItems.KNIFE)
                        .slot(1, () -> WatheItems.LOCKPICK)
                        .balance(100)
                        .build()),
                inventory("inv_medium", SparkDlcRoles.medium(), HudSnapshotInventory.builder()
                        .slot(0, () -> WatheItems.KEY)
                        .slot(1, () -> WatheItems.LETTER)
                        .build()),
                // A head row of the 技能 panel: the Reporter lists the online players and always itself, so the
                // one-player fake round shows one head and the prompt line.
                // “技能”面板的一行头像：记者列出在线玩家并总包含自己，单人伪造对局因此显示一个头像与提示行。
                inventory("inv_reporter", Noellesroles.REPORTER, HudSnapshotInventory.builder()
                        .slot(0, () -> WatheItems.KEY)
                        .build()),
                new HudSnapshotCase("inv_hover", bear.role, bear.mood, bear.tasks, bear.healthMode, bear.health,
                        bear.psycho, bear.inventory.withHover(HudSnapshotInventory.Hover.HELMET), bear.guiScale,
                        HudSnapshotConditions.NONE),
                // Wathe's own slot loop (backpack 27, holding a stack of 3): the hover is drawn over the item and count.
                // Wathe 自己的槽位循环（背包 27，3 个一叠）：悬停覆盖在物品与数量之上。
                new HudSnapshotCase("inv_hover_slot", bear.role, bear.mood, bear.tasks, bear.healthMode, bear.health,
                        bear.psycho, bear.inventory.withHover(HudSnapshotInventory.Hover.BACKPACK), bear.guiScale,
                        HudSnapshotConditions.NONE),
                // The body figure beside the equipment slots: a hovered part (the chest) gets its bright outline and HP
                // tooltip; with the health mode off there is no figure (inv_health_off). 装备槽位旁的身体示意图：悬停的部位
                // （胸部）显示高亮轮廓与 HP 提示框；健康模式关闭时没有示意图（inv_health_off）。
                new HudSnapshotCase("inv_hover_body", civilian.role, civilian.mood, civilian.tasks, civilian.healthMode,
                        civilian.health, civilian.psycho, civilian.inventory.withHover(HudSnapshotInventory.Hover.BODY),
                        civilian.guiScale, HudSnapshotConditions.NONE),
                conditions,
                // The same state with the cursor on the figure's left leg (bleeding and fractured): its tooltip lists
                // the part's statuses. 同一状态，光标停在示意图的左腿上（出血且骨折）：其提示框列出该部位的状态。
                inventory("inv_conditions_hover", conditions.role,
                        conditions.inventory.withHover(HudSnapshotInventory.Hover.LEFT_LEG))
                        .withHealth(conditions.health).withConditions(conditions.conditions),
                // Inventory medical use (the real medical items): a bandage on the cursor over the
                // bleeding left leg says what a click does; over the civilian's unbleeding chest it is refused, the
                // outline in the alert colour; a click with the concentrated sedative (4 s) shows its ring three
                // quarters full a settle time later; a click with the AFAK shows the medkit's pulse.
                // 背包医疗使用（真实的医疗物品）：光标上的绷带停在出血的左腿上时说明点击会做什么；停在平民
                // 未出血的胸部上时被拒绝，轮廓为警示色；用浓缩镇静药品（4 秒）点击后，一个稳定时间后其进度环约满四分之三；用
                // AFAK 点击后显示急救包的脉动。
                inventory("inv_medical_hover", conditions.role, conditions.inventory
                        .withHover(HudSnapshotInventory.Hover.LEFT_LEG)
                        .withCursor(SparkDlcItems::bandage))
                        .withHealth(conditions.health).withConditions(conditions.conditions),
                new HudSnapshotCase("inv_medical_refused", civilian.role, civilian.mood, civilian.tasks,
                        civilian.healthMode, civilian.health, civilian.psycho, civilian.inventory
                        .withHover(HudSnapshotInventory.Hover.BODY)
                        .withCursor(SparkDlcItems::bandage),
                        civilian.guiScale, HudSnapshotConditions.NONE),
                inventory("inv_medical_progress", conditions.role, conditions.inventory
                        .withHover(HudSnapshotInventory.Hover.LEFT_LEG)
                        .withCursor(SparkDlcItems::concentratedSedative)
                        .withPress())
                        .withHealth(conditions.health).withConditions(conditions.conditions),
                inventory("inv_medical_medkit", conditions.role, conditions.inventory
                        .withHover(HudSnapshotInventory.Hover.LEFT_LEG)
                        .withCursor(SparkDlcItems::afak)
                        .withPress())
                        .withHealth(conditions.health).withConditions(conditions.conditions),
                // Sedated (Sedation and Last Stand): no pain and no tremor in spite of the fracture and Fear, so the
                // head carries its own bleeding and four effects, five icons in all (the crowded layout).
                // 镇静（镇静与背水一战）：尽管有骨折与恐惧，也没有疼痛与战栗，因此头部带着自身的出血与四个效果，共五个图标（拥挤布局）。
                inventory("inv_conditions_sedated", WatheRoles.CIVILIAN, civilian.inventory)
                        .withHealth(30, 60, 70, 45, 50, 40, 65, 20, 20)
                        .withConditions(HudSnapshotConditions.heavyBleeding(BodyPart.HEAD, BodyPart.RIGHT_LEG)
                                .fractured(BodyPart.LEFT_ARM)
                                .with(HudSnapshotConditions.Effect.LAST_STAND, HudSnapshotConditions.Effect.SEDATION,
                                        HudSnapshotConditions.Effect.FEAR, HudSnapshotConditions.Effect.BLOODLUST)),
                // Vigor (the stimulant's effect) beside Sedation on the head, and a fracture on a leg: marks of the
                // medical items and of the conditions side by side. 头部的活力（耐力增强剂的效果）与镇静并排，腿上一处骨折：
                // 医疗物品与伤病状态的标记并列。
                inventory("inv_conditions_vigor", WatheRoles.CIVILIAN, civilian.inventory)
                        .withConditions(HudSnapshotConditions.heavyBleeding().fractured(BodyPart.LEFT_LEG)
                                .with(HudSnapshotConditions.Effect.SEDATION, HudSnapshotConditions.Effect.VIGOR)),
                feet,
                // A bandage on the cursor over the bleeding right foot: the click targets that foot.
                // 光标上的绷带停在出血的右脚上：点击的目标就是这只脚。
                inventory("inv_feet_medical", feet.role, feet.inventory
                        .withHover(HudSnapshotInventory.Hover.RIGHT_FOOT)
                        .withCursor(SparkDlcItems::bandage))
                        .withHealth(feet.health).withConditions(feet.conditions),
                new HudSnapshotCase("inv_health_off", killer.role, killer.mood, killer.tasks, false, civilian.health,
                        killer.psycho, killer.inventory, killer.guiScale, HudSnapshotConditions.NONE),
                shopPaged,
                skillsPaged);
    }

    private static HudSnapshotCase civilian(String name, float mood, Task... tasks) {
        return new HudSnapshotCase(name, WatheRoles.CIVILIAN, mood, List.of(tasks), true, fullHealth(), false, null,
                HudSnapshotRunDirectory.GUI_SCALE, HudSnapshotConditions.NONE);
    }

    /** A killer's tasks are the ones it may pretend to do. / 杀手的任务是它可以假装去做的任务。 */
    private static HudSnapshotCase killer(String name, Task... tasks) {
        return new HudSnapshotCase(name, WatheRoles.KILLER, 1.0f, List.of(tasks), true, fullHealth(), false, null,
                HudSnapshotRunDirectory.GUI_SCALE, HudSnapshotConditions.NONE);
    }

    /** No tasks, full mood, health mode on. / 无任务、满心情、开启部位血量。 */
    private static HudSnapshotCase inventory(String name, Role role, HudSnapshotInventory inventory) {
        return new HudSnapshotCase(name, role, 1.0f, List.of(), true, fullHealth(), false, inventory,
                HudSnapshotRunDirectory.GUI_SCALE, HudSnapshotConditions.NONE);
    }

    /** Dead killer or civilian, full mood and health, no tasks. / 死亡的杀手或平民，满心情与满血，无任务。 */
    private static HudSnapshotCase spectator(String name, Role role, HudSnapshotSpectators scene) {
        return new HudSnapshotCase(name, role, 1.0f, List.of(), true, fullHealth(), false, null,
                HudSnapshotRunDirectory.GUI_SCALE, HudSnapshotConditions.NONE, scene, HudSnapshotRunDirectory.LANGUAGE);
    }

    private HudSnapshotCase atGuiScale(int scale) {
        return new HudSnapshotCase(name + "@" + scale, role, mood, tasks, healthMode, health, psycho, inventory, scale,
                conditions, spectators, language);
    }

    private HudSnapshotCase inLanguage(String code) {
        return new HudSnapshotCase(name, role, mood, tasks, healthMode, health, psycho, inventory, guiScale,
                conditions, spectators, code);
    }

    boolean opensInventory() {
        return inventory != null;
    }

    /** A spectator case ({@code spec_}). / 旁观者用例（{@code spec_}）。 */
    boolean watchesAsSpectator() {
        return spectators != null;
    }

    /**
     * Whether the picture is meant at a scaled size of the 1280x720 window (427x240 at 3, 640x360 at 2) rather than at
     * a plain GUI scale: the inventory and spectator cases. / 图片是否按 1280x720 窗口的缩放后尺寸（3 时 427x240，2 时 640x360）
     * 而非普通 GUI 缩放来拍：背包用例与旁观者用例。
     */
    boolean scaledSize() {
        return opensInventory() || watchesAsSpectator();
    }

    /** The selection group: {@code hud}, {@code inv} or {@code spec}. / 选择分组：{@code hud}、{@code inv} 或 {@code spec}。 */
    String group() {
        return opensInventory() ? "inv" : watchesAsSpectator() ? "spec" : "hud";
    }

    /**
     * Not in {@link #ALL}: the local player of a noose scene ({@link NooseSnapshotScene}), a role, full health, no
     * tasks. / 不在 {@link #ALL} 中：套绳场景（{@link NooseSnapshotScene}）的本地玩家，只有身份，满血，没有任务。
     */
    static HudSnapshotCase plain(String name, Role role) {
        float mood = role.getMoodType() == Role.MoodType.REAL ? 0.8f : 1.0f;
        return new HudSnapshotCase(name, role, mood, List.of(), true, fullHealth(), false, null,
                HudSnapshotRunDirectory.GUI_SCALE, HudSnapshotConditions.NONE);
    }

    private HudSnapshotCase withHealth(int... values) {
        if (values.length != BodyPart.values().length) {
            throw new IllegalArgumentException(name + ": one health value per body part, got " + values.length);
        }
        return new HudSnapshotCase(name, role, mood, tasks, healthMode, values.clone(), psycho, inventory, guiScale,
                conditions, spectators, language);
    }

    /** Health as a percentage of each part's own maximum, at least 1. / 以各部位自身上限的百分比给出血量，至少为 1。 */
    private HudSnapshotCase withHealthPercent(int... percents) {
        BodyPart[] parts = BodyPart.values();
        int[] values = new int[percents.length];
        for (int i = 0; i < percents.length && i < parts.length; i++) {
            values[i] = Math.max(1, Math.round(parts[i].maxHealth() * percents[i] / 100.0f));
        }
        return withHealth(values);
    }

    private HudSnapshotCase withRole(Role other) {
        return new HudSnapshotCase(name, other, mood, tasks, healthMode, health, psycho, inventory, guiScale, conditions,
                spectators, language);
    }

    private HudSnapshotCase withHealthMode(boolean enabled) {
        return new HudSnapshotCase(name, role, mood, tasks, enabled, health, psycho, inventory, guiScale, conditions,
                spectators, language);
    }

    private HudSnapshotCase withPsycho(boolean active) {
        return new HudSnapshotCase(name, role, mood, tasks, healthMode, health, active, inventory, guiScale, conditions,
                spectators, language);
    }

    /**
     * The case with body conditions. Health mode must be on (the conditions read as nothing otherwise) and no part may
     * be at 0: a destroyed limb or stomach would bring pain of its own, which {@link HudSnapshotConditions#pain} does
     * not expect.
     * 带伤病状态的用例。血量模式必须开启（否则伤病一律读作没有），且不允许任何部位为 0：损毁的肢体或胃部会自行带来疼痛，而
     * {@link HudSnapshotConditions#pain} 并不预期这种疼痛。
     */
    private HudSnapshotCase withConditions(HudSnapshotConditions given) {
        if (!healthMode) {
            throw new IllegalArgumentException(name + ": body conditions need the health mode");
        }
        for (int value : health) {
            if (value <= 0) {
                throw new IllegalArgumentException(name + ": no part may be at 0 in a case with body conditions");
            }
        }
        return new HudSnapshotCase(name, role, mood, tasks, healthMode, health, psycho, inventory, guiScale, given,
                spectators, language);
    }

    private static int[] fullHealth() {
        BodyPart[] parts = BodyPart.values();
        int[] values = new int[parts.length];
        for (BodyPart part : parts) {
            values[part.ordinal()] = part.maxHealth();
        }
        return values;
    }

    int health(BodyPart part) {
        return health[part.ordinal()];
    }

    boolean realMood() {
        return role.getMoodType() == Role.MoodType.REAL;
    }

    /**
     * The cases named by a comma-separated list, in the list's order; blank selects every case, {@code hud} every HUD
     * case, {@code inv} every inventory case and {@code spec} every spectator case, and a name ending in {@code *} every
     * case whose name starts with the rest ({@code inv_conditions*}: the four condition cases at both GUI scales). An
     * unknown name, or a prefix that matches nothing, is an error that lists the known ones.
     * 逗号分隔列表所点名的用例，按列表顺序；留空则选择全部用例，{@code hud} 选择全部 HUD 用例，{@code inv} 选择全部背包用例，
     * {@code spec} 选择全部旁观者用例，
     * 以 {@code *} 结尾的名字选择名字以其余部分开头的全部用例（{@code inv_conditions*}：两种 GUI 缩放下的四个伤病用例）。未知的
     * 名字或没有匹配的前缀是错误，错误信息会列出已知的名字。
     */
    static List<HudSnapshotCase> select(String names) {
        if (names == null || names.isBlank()) {
            return ALL;
        }
        Map<String, HudSnapshotCase> byName = new LinkedHashMap<>();
        for (HudSnapshotCase snapshotCase : ALL) {
            byName.put(snapshotCase.name(), snapshotCase);
        }
        List<HudSnapshotCase> selected = new ArrayList<>();
        for (String name : names.split(",")) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            // Three group names: every HUD case, every inventory case, every spectator case (both GUI scales).
            // 三个分组名：全部 HUD 用例、全部背包用例、全部旁观者用例（两种 GUI 缩放）。
            if (trimmed.equals("hud") || trimmed.equals("inv") || trimmed.equals("spec")) {
                for (HudSnapshotCase member : ALL) {
                    if (member.group().equals(trimmed) && !selected.contains(member)) {
                        selected.add(member);
                    }
                }
                continue;
            }
            if (trimmed.endsWith("*")) {
                String prefix = trimmed.substring(0, trimmed.length() - 1);
                boolean any = false;
                for (HudSnapshotCase member : ALL) {
                    if (member.name().startsWith(prefix)) {
                        any = true;
                        if (!selected.contains(member)) {
                            selected.add(member);
                        }
                    }
                }
                if (!any) {
                    throw new IllegalArgumentException("no case starts with '" + prefix + "'; known cases: "
                            + byName.keySet());
                }
                continue;
            }
            HudSnapshotCase snapshotCase = byName.get(trimmed);
            if (snapshotCase == null) {
                throw new IllegalArgumentException("unknown case '" + trimmed + "'; known cases: " + byName.keySet());
            }
            if (!selected.contains(snapshotCase)) {
                selected.add(snapshotCase);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no case selected by '" + names + "'; known cases: " + byName.keySet());
        }
        return selected;
    }
}
