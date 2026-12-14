package dev.caecorthus.sparkdlc.gametest.hudsnapshot;

import dev.caecorthus.sparkdlc.client.health.ward.WardHudRules;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.PlayerMoodComponent.Task;
import dev.doctor4t.wathe.index.WatheItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Each local ward sequence starts at a rendered zero so its remembered high is independent of case order.
 * A third value is a change to the settled second value, captured while its cue is still visible.
 * 每组本地灵障数值都从已绘制的一帧零值开始，之前的用例不会影响峰值。第三个值在第二个值稳定后设置，趁变化提示仍可见时截图。
 */
enum WardSnapshotScene {
    WARD_ZERO(0),
    WARD_SMALL(0, 7),
    WARD_4DIGIT(0, 5_000),
    WARD_7DIGIT(0, 1_234_567),
    WARD_HIT(0, 5_000, 1_750),
    WARD_GAIN(0, 8, 32),
    WARD_BROKEN(0, 80, 0),
    WARD_INVENTORY(0, 1_234_567),
    WARD_SPECTATOR(0);

    private final int[] points;

    WardSnapshotScene(int... points) {
        this.points = points;
    }

    HudSnapshotCase hudCase() {
        String name = name().toLowerCase(Locale.ROOT);
        return switch (this) {
            case WARD_SPECTATOR -> HudSnapshotCase.spectator(name, WatheRoles.CIVILIAN, HudSnapshotSpectators.ward());
            case WARD_INVENTORY -> HudSnapshotCase.inventory(name, WatheRoles.CIVILIAN,
                    HudSnapshotInventory.builder().slot(0, () -> WatheItems.KEY).build()).inLanguage("en_us");
            default -> {
                HudSnapshotCase local = HudSnapshotCase.civilian(name, 0.87f, Task.EAT, Task.DRINK);
                yield this == WARD_4DIGIT ? local.inLanguage("en_us") : local;
            }
        };
    }

    WardHudRules.Cue captureCue() {
        return switch (this) {
            case WARD_HIT -> WardHudRules.Cue.HIT;
            case WARD_GAIN -> WardHudRules.Cue.GAIN;
            case WARD_BROKEN -> WardHudRules.Cue.BREAK;
            default -> WardHudRules.Cue.STILL;
        };
    }

    int points(int step) {
        return points[step];
    }

    boolean hasNext(int step) {
        return step + 1 < points.length;
    }

    static List<WardSnapshotScene> select(String names) {
        if (names == null || names.isBlank()) {
            return List.of(values());
        }
        List<WardSnapshotScene> selected = new ArrayList<>();
        for (String token : names.split(",")) {
            String name = token.trim();
            if (!name.isEmpty()) {
                WardSnapshotScene scene = valueOf(name.toUpperCase(Locale.ROOT));
                if (!selected.contains(scene)) {
                    selected.add(scene);
                }
            }
        }
        if (selected.isEmpty()) {
            throw new IllegalArgumentException("no ward scene selected by '" + names + "'");
        }
        return selected;
    }
}
