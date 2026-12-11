package dev.caecorthus.sparkdlc.client.tablet.screen;

import dev.caecorthus.sparkdlc.sabotage.EnginePhase;
import dev.caecorthus.sparkdlc.sabotage.SabotageType;
import dev.caecorthus.sparkdlc.tablet.net.TabletSnapshot;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;

import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.CARD_R;
import static dev.caecorthus.sparkdlc.client.tablet.screen.TabletSectionPainter.visibleWidth;

/**
 * Stateless painters for the Conductor's power monitor: the system cards (lights, engine) and one row per junction box.
 * Pure presentation of {@link TabletSnapshot.PowerRow}; the server decided what is in it.
 * 列车长配电监控的无状态绘制器：系统卡片（灯光、动力）与每个接线箱一行。只呈现 {@link TabletSnapshot.PowerRow}，内容由服务端决定。
 */
final class TabletPowerMonitorPainter {
    static final int SYSTEM_H = 40;
    static final int SYSTEM_STEP = 46;
    static final int BOX_ROW_H = 26;
    static final int BOX_ROW_STEP = 30;

    private static final String KEY = TabletSectionPainter.KEY + "power_monitor.";
    private static final int SYSTEM_TILE = 26;
    private static final int SYSTEM_GLYPH = 16;
    private static final int BOX_TILE = 18;
    private static final int BOX_GLYPH = 12;
    private static final int INSET = 7;
    private static final int PILL_H = 14;
    private static final int PILL_PAD = 6;

    private TabletPowerMonitorPainter() {
    }

    /** Green while normal; a pried box and a limping engine amber; a blackout, a hack and a halted train red. */
    static int tone(TabletSnapshot.PowerRow row) {
        if (row.stateWire() == TabletSnapshot.PowerRow.NORMAL) {
            return TabletTheme.SUCCESS;
        }
        if (row.box()) {
            return row.stateWire() == TabletSnapshot.PowerRow.BOX_BROKEN ? TabletTheme.WARNING : TabletTheme.DANGER;
        }
        if (row.circuitWire() == SabotageType.ENGINE.wire()) {
            return EnginePhase.byWire(row.stateWire()) == EnginePhase.WRECKED ? TabletTheme.DANGER : TabletTheme.WARNING;
        }
        return TabletTheme.DANGER;
    }

    /** The state word of a row; an unknown state (newer server) reads as "?". / 一行的状态文字；未知状态（更新的服务端）显示「?」。 */
    static String stateText(TabletSnapshot.PowerRow row) {
        String key;
        if (row.box()) {
            key = switch (row.stateWire()) {
                case TabletSnapshot.PowerRow.NORMAL -> "box.closed";
                case TabletSnapshot.PowerRow.BOX_BROKEN -> "box.broken";
                case TabletSnapshot.PowerRow.BOX_HACKED -> "box.hacked";
                default -> null;
            };
        } else if (row.circuitWire() == SabotageType.ENGINE.wire()) {
            EnginePhase phase = EnginePhase.byWire(row.stateWire());
            key = row.stateWire() == TabletSnapshot.PowerRow.NORMAL ? "engine.normal" : phase == null ? null
                    : switch (phase) {
                        case CRITICAL -> "engine.critical";
                        case WRECKED -> "engine.wrecked";
                        case EMERGENCY -> "engine.emergency";
                    };
        } else {
            key = switch (row.stateWire()) {
                case TabletSnapshot.PowerRow.NORMAL -> "lights.normal";
                case TabletSnapshot.PowerRow.LIGHTS_OUT -> "lights.out";
                default -> null;
            };
        }
        return key == null ? "?" : Text.translatable(KEY + key).getString();
    }

    /** One system card: type tile, the system's name, and its state in the state's tone. / 一张系统卡片：类型图块、系统名与带状态色的状态。 */
    static void systemCard(TabletCanvas c, TextRenderer tr, int x, int y, int w, TabletSnapshot.PowerRow row, long now) {
        if (w <= 0) {
            return;
        }
        int tone = tone(row);
        boolean alarm = row.stateWire() != TabletSnapshot.PowerRow.NORMAL;
        c.roundRect(x, y, w, SYSTEM_H, CARD_R, alarm ? TabletTheme.mix(TabletTheme.SURFACE, tone, 0.08f)
                : TabletTheme.SURFACE);
        if (alarm) {
            c.roundRectOutline(x, y, w, SYSTEM_H, CARD_R, 1f, TabletTheme.withAlpha(tone, 0x55));
        }
        int tileX = x + INSET;
        int tileY = y + (SYSTEM_H - SYSTEM_TILE) / 2;
        c.roundRect(tileX, tileY, SYSTEM_TILE, SYSTEM_TILE, 7f, TabletTheme.withAlpha(tone, 0x2E));
        float glyphOffset = (SYSTEM_TILE - SYSTEM_GLYPH) / 2f;
        SabotageType type = SabotageType.byWire(row.circuitWire());
        // The engine's gear moves like on the killers' card: it shudders while damaged, turns slowly on emergency power.
        // 动力的齿轮与杀手卡片上的动作相同：受损时抖动，应急运行时缓慢转动。
        EnginePhase phase = type == SabotageType.ENGINE ? EnginePhase.byWire(row.stateWire()) : null;
        TabletSabotagePainter.typeGlyph(c, type, tileX + glyphOffset, tileY + glyphOffset, SYSTEM_GLYPH,
                TabletSabotagePainter.gearTurn(phase, now), tone);
        int textX = tileX + SYSTEM_TILE + 8;
        int textW = Math.max(0, x + w - INSET - textX);
        c.text(tr, TabletCanvas.trim(tr, systemName(type), textW), textX, y + 8, TabletTheme.TEXT_2);
        c.text(tr, TabletCanvas.trim(tr, stateText(row), textW), textX, y + 22, tone);
    }

    /** One junction box: type tile, "Lights box 1", and its state as a pill on the right. / 一个接线箱：类型图块、「灯光接线箱 1」与右侧的状态胶囊。 */
    static void boxRow(TabletCanvas c, TextRenderer tr, int x, int y, int w, TabletSnapshot.PowerRow row) {
        if (w <= 0) {
            return;
        }
        int tone = tone(row);
        boolean alarm = row.stateWire() != TabletSnapshot.PowerRow.NORMAL;
        int centerY = y + BOX_ROW_H / 2;
        int textY = centerY - 4;
        c.roundRect(x, y, w, BOX_ROW_H, CARD_R, alarm ? TabletTheme.mix(TabletTheme.SURFACE, tone, 0.07f)
                : TabletTheme.SURFACE);
        int tileX = x + 4;
        int tileY = centerY - BOX_TILE / 2;
        int tileTone = alarm ? tone : TabletTheme.TEXT_2;
        c.roundRect(tileX, tileY, BOX_TILE, BOX_TILE, 5f, TabletTheme.withAlpha(tileTone, alarm ? 0x2E : 0x1F));
        float glyphOffset = (BOX_TILE - BOX_GLYPH) / 2f;
        SabotageType type = SabotageType.byWire(row.circuitWire());
        TabletSabotagePainter.typeGlyph(c, type, tileX + glyphOffset, tileY + glyphOffset, BOX_GLYPH, 0f, tileTone);

        String state = stateText(row);
        int right = x + w - 8;
        int textX = tileX + BOX_TILE + 8;
        int pillW = Math.min(visibleWidth(tr, state) + 2 * PILL_PAD, Math.max(0, right - textX));
        int pillX = right - pillW;
        c.roundRect(pillX, centerY - PILL_H / 2, pillW, PILL_H, PILL_H / 2f, TabletTheme.withAlpha(tone, 0x2E));
        c.text(tr, TabletCanvas.trim(tr, state, Math.max(0, pillW - 2 * PILL_PAD)), pillX + PILL_PAD, textY, tone);
        int nameW = pillX - 6 - textX;
        if (nameW > 0) {
            c.text(tr, TabletCanvas.trim(tr, boxName(type, row.index()), nameW), textX, textY, TabletTheme.TEXT);
        }
    }

    private static String systemName(@Nullable SabotageType type) {
        return type == null ? "?" : Text.translatable(KEY + "system." + type.id()).getString();
    }

    private static String boxName(@Nullable SabotageType type, int index) {
        return type == null ? "?" : Text.translatable(KEY + "box." + type.id(), index).getString();
    }
}
