package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.health.BodyPart;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The scene of a spectator case ({@code spec_}) of {@code ./gradlew runHudSnapshot}: the local player is eliminated from
 * the fake round and watches, as a vanilla spectator, a few stand-in passengers who are playing and alive. Each
 * stand-in is a real player entity on the integrated server (a Fabric {@code FakePlayer} that never ticks, added to
 * the world but not to the player manager) with a tab-list entry, a Wathe role and its own body health and
 * conditions, so the client learns about it through the same packets as about a real passenger
 * ({@link HudSnapshotSpectatorRound} stages it).
 *
 * <p>When each stand-in's state is written decides which sync path of {@code health.BodyHealthSpectators} it reaches
 * the spectator by ({@link Arrival}); every scene uses all three, so a path that does not deliver keeps the case from
 * ever being ready.</p>
 *
 * {@code ./gradlew runHudSnapshot} 旁观者用例（{@code spec_}）的场景：本地玩家在伪造对局中已出局，以原版旁观者身份观看几名参与且存活的
 * 替身乘客。每名替身都是内置服务器上真正的玩家实体（从不 tick 的 Fabric {@code FakePlayer}，加入世界但不加入玩家管理器），带有
 * 玩家列表条目、Wathe 身份以及自己的部位血量与伤病状态，因此客户端经由与真实乘客相同的数据包得知它（由
 * {@link HudSnapshotSpectatorRound} 布置）。
 *
 * <p>每名替身的状态在何时写入，决定了它经由 {@code health.BodyHealthSpectators} 的哪条同步路径到达旁观者（{@link Arrival}）；
 * 每个场景三条路径都用到，因此任何一条路径没有送达，用例都永远不会就绪。</p>
 *
 * @param standIns the living stand-ins, in spawn order / 存活的替身，按生成顺序
 * @param target   index into {@code standIns} of the player the card is about, or -1 for none / 卡片所示玩家在
 *                 {@code standIns} 中的下标；没有则为 -1
 * @param view     how the spectator looks at the scene / 旁观者如何观看场景
 */
record HudSnapshotSpectators(List<StandIn> standIns, int target, View view) {
    /**
     * Where the spectator floats: 3 blocks south of the stage, so a player 4 blocks to the north still stands in
     * front of the backdrop wall (z -4). / 旁观者悬停处：台子以南 3 格，使北面 4 格处的玩家仍站在背景墙（z -4）之前。
     */
    static final Vec3d VIEWER = new Vec3d(0.5, HudSnapshotRound.STAGE.getY(), 3.5);
    /** North and level, at the wall, like the HUD cases. / 朝北平视、正对墙壁，与 HUD 用例相同。 */
    static final float VIEWER_YAW = 180.0f, VIEWER_PITCH = 0.0f;

    /** How the spectator looks at the scene. / 旁观者如何观看场景。 */
    enum View {
        /**
         * The crosshair on the target, which stands 4 blocks in front of the spectator's eyes, at the same height,
         * facing them. / 准星对准目标：目标站在旁观者眼前 4 格、同一高度，面朝旁观者。
         */
        AIM,
        /** Nobody in front of the spectator: the stand-ins all stand behind. / 旁观者前方没有人：替身都站在其身后。 */
        NONE,
        /**
         * Watching the target through its eyes (vanilla spectating: the server's {@code setCameraEntity}, which the
         * client follows); the target stands on the stage and looks at the wall.
         * 以目标的视角观看（原版旁观附身：服务端的 {@code setCameraEntity}，客户端随之切换）；目标站在台子上看着墙。
         */
        EYES
    }

    /**
     * When a stand-in's state is written, relative to the spectator's death, and so which path brings it to the
     * spectator's client. / 替身的状态相对于旁观者死亡的写入时机，因而决定由哪条路径送到旁观者的客户端。
     */
    enum Arrival {
        /**
         * Spawned, damaged and conditioned while the local player is still alive: every sync is refused then, so only
         * the end-of-tick catch-up of the tick after the death brings it.
         * 在本地玩家仍存活时生成、受伤并附上伤病：那时每次同步都被拒绝，因此只有死亡之后那一刻的刻末补发能送达。
         */
        BEFORE_DEATH,
        /**
         * Spawned while the local player is alive, at full health; damaged and conditioned a few ticks after the
         * death, once the catch-up is over: the component's own sync to a watching spectator brings it.
         * 在本地玩家存活时以满血生成；在死亡数刻之后（补发已经结束）才受伤并附上伤病：由组件自身对正在观看的旁观者的同步送达。
         */
        DAMAGED_AFTER_DEATH,
        /**
         * Damaged and conditioned first, then spawned a few ticks after the death: the components CCA sends to a
         * player who starts tracking the stand-in bring it.
         * 先受伤并附上伤病，在死亡数刻之后才生成：由玩家开始追踪该替身时 CCA 发送的组件送达。
         */
        AFTER_DEATH
    }

    /**
     * One living stand-in. Names are at most 16 characters, the protocol's limit for a profile name; the long ones are
     * wider than the roster's name column and get an ellipsis.
     * 一名存活的替身。名字至多 16 个字符（协议对档案名的上限）；较长的名字比名单的名字列宽，会被加上省略号。
     *
     * @param name       profile name / 档案名
     * @param health     health per {@link BodyPart}, in declaration order / 各 {@link BodyPart} 的血量，按声明顺序
     * @param conditions bleeding and fractures; input effects are not used here / 出血与骨折；这里不用输入效果
     * @param arrival    when its state is written / 其状态何时写入
     * @param ward       whole-player ward points / 整名玩家的灵障点数
     */
    record StandIn(String name, int[] health, HudSnapshotConditions conditions, Arrival arrival, int ward) {
        StandIn(String name, int[] health, HudSnapshotConditions conditions, Arrival arrival) {
            this(name, health, conditions, arrival, 0);
        }

        StandIn {
            if (name.length() > 16) {
                throw new IllegalArgumentException(name + ": a profile name has at most 16 characters");
            }
            if (health.length != BodyPart.values().length) {
                throw new IllegalArgumentException(name + ": one health value per body part, got " + health.length);
            }
            if (!conditions.effects().isEmpty()) {
                throw new IllegalArgumentException(name + ": a stand-in's status effects never reach a spectator");
            }
            for (BodyPart part : conditions.bleeding()) {
                // A part at 0 does not bleed: the wound roll skips it. / 0 血部位不出血：伤口掷骰会跳过它。
                if (health[part.ordinal()] <= 0) {
                    throw new IllegalArgumentException(name + ": " + part + " bleeds at 0 health");
                }
            }
            health = health.clone();
        }

        /** Stable per name, so a stand-in keeps its default skin from run to run. / 按名字固定，替身的默认皮肤每次运行都相同。 */
        UUID uuid() {
            return UUID.nameUUIDFromBytes(("sparkdlc-hud-snapshot:" + name).getBytes(StandardCharsets.UTF_8));
        }

        int health(BodyPart part) {
            return health[part.ordinal()];
        }
    }

    HudSnapshotSpectators {
        standIns = List.copyOf(standIns);
        if (view == View.NONE ? target != -1 : target < 0 || target >= standIns.size()) {
            throw new IllegalArgumentException("view " + view + " with target " + target);
        }
    }

    @Nullable StandIn targetStandIn() {
        return target < 0 ? null : standIns.get(target);
    }

    /**
     * Where stand-in {@code index} stands (feet): the target in front of the spectator ({@link View#AIM}) or on the
     * stage ({@link View#EYES}); everyone else in rows of six behind the spectator, out of the picture but well within
     * tracking range. / 第 {@code index} 名替身站立的位置（脚下）：目标位于旁观者前方（{@link View#AIM}）或台子上
     * （{@link View#EYES}）；其余所有人在旁观者身后每排六人，不在画面内，但完全处于追踪范围内。
     */
    Vec3d position(int index) {
        if (index == target) {
            return view == View.AIM ? VIEWER.add(0.0, 0.0, -4.0)
                    : new Vec3d(HudSnapshotRound.STAGE.getX() + 0.5, HudSnapshotRound.STAGE.getY(),
                            HudSnapshotRound.STAGE.getZ() + 0.5);
        }
        int slot = index < target || target < 0 ? index : index - 1;
        return VIEWER.add(-3.75 + (slot % 6) * 1.5, 0.0, 4.0 + (slot / 6) * 1.5);
    }

    /**
     * Facing of stand-in {@code index}: the target faces the spectator (AIM, yaw 0 is south) or the wall (EYES);
     * the others face north. / 第 {@code index} 名替身的朝向：目标面向旁观者（AIM，yaw 0 为南）或墙壁（EYES）；其余朝北。
     */
    float yaw(int index) {
        return index == target && view == View.AIM ? 0.0f : 180.0f;
    }

    // ---- the scenes / 场景 ----

    /** A seven-digit focus with a wound, alongside warded and unwarded roster rows. / 七位灵障且受伤的焦点玩家，与有、无灵障的名单行。 */
    static HudSnapshotSpectators ward() {
        return new HudSnapshotSpectators(List.of(
                new StandIn("ConductorMarlene", new int[] {28, 52, 41, 18, 47, 60, 22, 0, 14},
                        HudSnapshotConditions.heavyBleeding(BodyPart.CHEST), Arrival.DAMAGED_AFTER_DEATH, 1_234_567),
                new StandIn("Passenger01", full(), HudSnapshotConditions.NONE, Arrival.BEFORE_DEATH, 5_000),
                new StandIn("Passenger02", full(), HudSnapshotConditions.NONE, Arrival.AFTER_DEATH)), 0, View.AIM);
    }

    /**
     * Six living passengers, the target damaged in every way the card draws: mixed health, a destroyed left foot,
     * heavy bleeding on the chest and the left arm, a fractured right leg. The roster: one full, one bleeding, one
     * nearly dead, one with a fracture, one about half, and two names too long for the column.
     * 六名存活乘客，目标带有卡片所绘制的每一种伤情：血量参差、左脚损毁、胸部与左臂重度出血、右腿骨折。名单：一人满血、一人出血、
     * 一人濒死、一人骨折、一人约半血，另有两个名字超出名字列宽度。
     */
    static HudSnapshotSpectators six(View view) {
        List<StandIn> standIns = List.of(
                new StandIn("ConductorMarlene", new int[] {28, 52, 41, 18, 47, 60, 22, 0, 14},
                        HudSnapshotConditions.heavyBleeding(BodyPart.CHEST, BodyPart.LEFT_ARM)
                                .fractured(BodyPart.RIGHT_LEG), Arrival.DAMAGED_AFTER_DEATH),
                new StandIn("Passenger01", full(), HudSnapshotConditions.NONE, Arrival.BEFORE_DEATH),
                new StandIn("Passenger02", new int[] {30, 70, 55, 50, 60, 20, 58, 16, 20},
                        HudSnapshotConditions.heavyBleeding(BodyPart.LEFT_LEG), Arrival.BEFORE_DEATH),
                new StandIn("Passenger03", new int[] {9, 20, 15, 12, 6, 18, 10, 4, 3},
                        HudSnapshotConditions.NONE, Arrival.BEFORE_DEATH),
                new StandIn("BartenderWilhelm", new int[] {35, 80, 66, 60, 31, 65, 65, 20, 18},
                        HudSnapshotConditions.heavyBleeding().fractured(BodyPart.RIGHT_ARM), Arrival.AFTER_DEATH),
                new StandIn("Passenger04", new int[] {20, 45, 35, 30, 30, 40, 40, 10, 10},
                        HudSnapshotConditions.heavyBleeding(BodyPart.HEAD), Arrival.AFTER_DEATH));
        return new HudSnapshotSpectators(standIns, view == View.NONE ? -1 : 0, view);
    }

    /**
     * Twenty-four living passengers and nobody in front: more than the roster holds at 427x240 (11 rows) and at
     * 640x360 (22 rows), so both scales show the "+N more" row. Health falls off by a fixed pattern; every fifth one
     * bleeds; a few arrive after the death.
     * 二十四名存活乘客，前方无人：多于名单在 427x240（11 行）与 640x360（22 行）下能容纳的人数，因此两种缩放都显示“还有 N 人”一行。
     * 血量按固定规律递减；每五人中有一人出血；少数在死亡之后才到达。
     */
    static HudSnapshotSpectators crowd() {
        List<StandIn> standIns = new ArrayList<>();
        BodyPart[] parts = BodyPart.values();
        for (int i = 0; i < 24; i++) {
            String name = switch (i) {
                case 5 -> "ConductorMarlene";
                case 11 -> "BartenderWilhelm";
                default -> String.format("Passenger%02d", i + 1);
            };
            int percent = 100 - (i * 37) % 93;
            int[] health = new int[parts.length];
            for (BodyPart part : parts) {
                // Vital parts keep at least 1. / 要害部位至少保留 1。
                health[part.ordinal()] = Math.max(1, Math.round(part.maxHealth() * percent / 100.0f));
            }
            HudSnapshotConditions conditions = i % 5 == 2
                    ? HudSnapshotConditions.heavyBleeding(parts[i % parts.length]) : HudSnapshotConditions.NONE;
            Arrival arrival = i % 7 == 3 ? Arrival.AFTER_DEATH : i % 7 == 5 ? Arrival.DAMAGED_AFTER_DEATH
                    : Arrival.BEFORE_DEATH;
            standIns.add(new StandIn(name, health, conditions, arrival));
        }
        return new HudSnapshotSpectators(standIns, -1, View.NONE);
    }

    private static int[] full() {
        BodyPart[] parts = BodyPart.values();
        int[] values = new int[parts.length];
        for (BodyPart part : parts) {
            values[part.ordinal()] = part.maxHealth();
        }
        return values;
    }
}
