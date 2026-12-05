package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.item.noose.NooseClientState;
import dev.caecorthus.sparkdlc.item.noose.NooseEntity;
import dev.caecorthus.sparkdlc.item.noose.NooseRules;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.client.WatheClient;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;

/**
 * One picture of {@code ./gradlew runHudSnapshot -PhudSnapshotMode=noose}: the Noose (套绳) as the real client draws it.
 * {@link NooseSnapshotStage} puts the server into the scene; {@link #notInState} says what this client has not received
 * of it yet. The camera always looks north from {@link HudSnapshotRound#STAGE} (or hangs there, for the victim), at the
 * stage's wall with its coloured band; only the pitch changes. {@code -PhudSnapshotCases=a,b} picks scenes by name.
 * {@code ./gradlew runHudSnapshot -PhudSnapshotMode=noose} 的一张图片：真实客户端绘制的套绳。{@link NooseSnapshotStage} 把服务端
 * 置入场景；{@link #notInState} 说明本客户端还没收到哪些内容。镜头总是从 {@link HudSnapshotRound#STAGE}（受害者则吊在该处）朝北，
 * 看向台子上带彩色条带的墙；只有俯仰角不同。{@code -PhudSnapshotCases=a,b} 按名字选取场景。
 */
enum NooseSnapshotScene {
    /** An idle noose three blocks ahead, seen slightly from below. / 前方三格处的空闲套绳，略微仰视。 */
    IDLE("noose_idle", Layout.IDLE, false, -14.0F, 0.0F, -1, -1),
    /** The stand-in hanged three blocks ahead, facing the camera. / 替身被吊在前方三格处，面朝镜头。 */
    HANGED_OTHER("noose_hanged_other", Layout.HANGED_OTHER, false, -6.0F, 0.0F, 100, -1),
    /** The same, the stand-in facing west: its left side, the rope behind its neck. / 同上，替身朝西：可见其左侧与颈后的绳子。 */
    HANGED_OTHER_SIDE("noose_hanged_other_side", Layout.HANGED_OTHER, false, -6.0F, 90.0F, 100, -1),
    /** The local player hanged, 12 s left: the strangle view at 20%. / 本地玩家被吊，剩 12 秒：勒杀画面效果 20%。 */
    VICTIM_EARLY("noose_victim_early", Layout.VICTIM, false, -8.0F, 0.0F, 60, -1),
    /** The local player hanged, 2 s left: the strangle view at 90%. / 本地玩家被吊，剩 2 秒：勒杀画面效果 90%。 */
    VICTIM_LATE("noose_victim_late", Layout.VICTIM, false, -8.0F, 0.0F, 270, -1),
    /** The local player halfway through rescuing the hanged stand-in. / 本地玩家解救被吊替身进行到一半。 */
    RESCUER("noose_rescuer", Layout.RESCUER, false, -6.0F, 0.0F, 100, 69),
    /**
     * The local player a killer holding instinct: one noose ahead, one behind the wall, both outlined.
     * 本地玩家为杀手并按住本能键：一个套绳在前方，一个在墙后，二者都有描边。
     */
    INSTINCT("noose_instinct", Layout.INSTINCT, true, -12.0F, 0.0F, -1, -1);

    enum Layout { IDLE, HANGED_OTHER, VICTIM, RESCUER, INSTINCT }

    /** North, at the wall. / 朝北，正对墙。 */
    static final float CAMERA_YAW = 180.0F;
    /** How close the client's strangle progress must be to the held clock's. / 客户端勒杀进度与维持计时的允许偏差。 */
    private static final float PROGRESS_TOLERANCE = 0.02F;
    /** Synced clocks alternate between two values (see {@link NooseSnapshotStage#pin}). / 同步计时在两个值之间交替。 */
    private static final int CLOCK_TOLERANCE = 2;

    private final String fileName;
    private final Layout layout;
    private final boolean killer;
    private final float pitch;
    private final float standInYaw;
    private final int hangTicks;
    private final int rescueTicks;

    NooseSnapshotScene(String fileName, Layout layout, boolean killer, float pitch, float standInYaw, int hangTicks,
            int rescueTicks) {
        this.fileName = fileName;
        this.layout = layout;
        this.killer = killer;
        this.pitch = pitch;
        this.standInYaw = standInYaw;
        this.hangTicks = hangTicks;
        this.rescueTicks = rescueTicks;
    }

    String fileName() {
        return fileName;
    }

    Layout layout() {
        return layout;
    }

    float pitch() {
        return pitch;
    }

    float standInYaw() {
        return standInYaw;
    }

    /** Strangle ticks held while someone hangs, or -1. / 有人被吊时维持的勒杀 tick，否则为 -1。 */
    int hangTicks() {
        return hangTicks;
    }

    /** Rescue ticks held, or -1 when nobody rescues. / 维持的解救 tick；无人解救时为 -1。 */
    int rescueTicks() {
        return rescueTicks;
    }

    Role role() {
        return killer ? WatheRoles.KILLER : WatheRoles.CIVILIAN;
    }

    /** The local player's state for the scene: role only, no tasks. / 该场景中本地玩家的状态：只有身份，没有任务。 */
    HudSnapshotCase hudCase() {
        return HudSnapshotCase.plain(fileName, role());
    }

    /** Wathe's instinct key is held in the instinct scene only. / 只在本能场景中按住 Wathe 的本能键。 */
    void holdKeys() {
        if (WatheClient.instinctKeybind != null) {
            WatheClient.instinctKeybind.setPressed(layout == Layout.INSTINCT);
        }
    }

    /**
     * What this client does not show yet of the scene, or null when everything is in place: the round running for the
     * local player with the scene's role, the nooses, a fully lifted victim, the held clocks, the instinct key.
     * 本客户端尚未呈现该场景的哪些内容；全部到位时返回 null：对局对本地玩家进行中且身份正确、套绳、完全提起的受害者、维持的计时、
     * 本能键。
     */
    String notInState(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return "no player";
        }
        List<String> missing = new ArrayList<>();
        if (client.getOverlay() != null || client.currentScreen != null) {
            missing.add("a screen is up");
        }
        GameWorldComponent game = GameWorldComponent.KEY.get(client.world);
        if (!GameFunctions.isPlayerPlayingAndAlive(player)) {
            missing.add("not playing and alive");
        }
        if (game.getRole(player) != role()) {
            missing.add("role is " + (game.getRole(player) == null ? null : game.getRole(player).identifier()));
        }
        List<NooseEntity> nooses = new ArrayList<>();
        for (Entity entity : client.world.getEntities()) {
            if (entity instanceof NooseEntity noose) {
                nooses.add(noose);
            }
        }
        int expected = layout == Layout.INSTINCT ? 2 : 1;
        if (nooses.size() != expected) {
            missing.add(nooses.size() + " noose(s), not " + expected);
        }
        switch (layout) {
            case IDLE, INSTINCT -> {
                for (NooseEntity noose : nooses) {
                    if (noose.isOccupied()) {
                        missing.add("a noose is occupied");
                    }
                }
                if (layout == Layout.INSTINCT
                        && (WatheClient.instinctKeybind == null || !WatheClient.instinctKeybind.isPressed())) {
                    missing.add("the instinct key is not held");
                }
            }
            case HANGED_OTHER, RESCUER -> {
                NooseEntity noose = nooses.isEmpty() ? null : nooses.get(0);
                PlayerEntity victim = noose == null ? null : noose.victim();
                if (victim == null || victim == player) {
                    missing.add("nobody else hangs (victim " + victim + ")");
                } else {
                    checkLiftedAndClock(noose, missing);
                    if (Math.abs(MathHelper.wrapDegrees(victim.getHeadYaw() - standInYaw)) > 3.0F) {
                        missing.add("stand-in head yaw is " + victim.getHeadYaw());
                    }
                }
                if (layout == Layout.RESCUER && (!NooseClientState.isRescuing()
                        || Math.abs(NooseClientState.rescueTicks() - rescueTicks) > CLOCK_TOLERANCE)) {
                    missing.add("rescuing " + NooseClientState.isRescuing() + " at " + NooseClientState.rescueTicks());
                }
            }
            case VICTIM -> {
                if (!(player.getVehicle() instanceof NooseEntity noose) || !NooseClientState.isHanging()) {
                    missing.add("the local player does not hang (vehicle " + player.getVehicle() + ")");
                } else {
                    checkLiftedAndClock(noose, missing);
                    float target = (float) NooseRules.strangleProgress(hangTicks);
                    float shown = NooseClientState.strangleProgress(1.0F);
                    if (Math.abs(shown - target) > PROGRESS_TOLERANCE) {
                        missing.add("strangle progress is " + shown + ", not " + target);
                    }
                }
            }
        }
        String trouble = NooseSnapshotStage.trouble();
        if (trouble != null) {
            missing.add(trouble);
        }
        return missing.isEmpty() ? null : String.join("; ", missing);
    }

    private void checkLiftedAndClock(NooseEntity noose, List<String> missing) {
        if (noose.liftTicks(0.0F) < NooseRules.LIFT_TICKS) {
            missing.add("still lifting");
        }
        if (Math.abs(noose.hangTicks() - hangTicks) > CLOCK_TOLERANCE) {
            missing.add("hang ticks are " + noose.hangTicks() + ", not " + hangTicks);
        }
    }

    /**
     * The scenes named by a comma-separated list, in the list's order; blank selects every scene.
     * 逗号分隔列表所点名的场景，按列表顺序；留空则选择全部场景。
     */
    static List<NooseSnapshotScene> select(String names) {
        if (names == null || names.isBlank()) {
            return List.of(values());
        }
        Map<String, NooseSnapshotScene> byName = new LinkedHashMap<>();
        for (NooseSnapshotScene scene : values()) {
            byName.put(scene.fileName, scene);
        }
        List<NooseSnapshotScene> selected = new ArrayList<>();
        for (String name : names.split(",")) {
            String trimmed = name.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            NooseSnapshotScene scene = byName.get(trimmed);
            if (scene == null) {
                throw new IllegalArgumentException("unknown noose scene '" + trimmed + "'; known scenes: "
                        + byName.keySet());
            }
            if (!selected.contains(scene)) {
                selected.add(scene);
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no noose scene selected by '" + names + "'; known scenes: "
                    + byName.keySet());
        }
        return selected;
    }
}
