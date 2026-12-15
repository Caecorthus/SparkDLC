package dev.caecorthus.sparkdlc.client.role.civilian.usec;

import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Button;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Card;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Label;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Panel-local geometry for the case lid, three stations and sliding tray. Rectangles exclude the right and bottom
 * edges like DrawContext.fill. Only whole rows enter the tray, for both drawing and input.
 * 枪盒上盖、三个配件位和滑动托盘的局部坐标。矩形与 fill 一样不含右边和下边。绘制和点击都只取托盘里的完整行。
 */
public record UsecAttachmentLayout(double originX, double originY, double scale) {
    public static final int PANEL_W = 412;
    public static final int PANEL_H = 232;
    static final Rect PANEL = new Rect(0, 0, PANEL_W, PANEL_H);
    static final Rect LID = new Rect(0, 0, PANEL_W, 92);
    static final int ROW_H = 22;
    static final int VISIBLE_ROWS = 3;
    static final Rect TRAY = new Rect(8, 159, 396, ROW_H * VISIBLE_ROWS);
    static final int PITCH = 23;
    private static final int BUTTON_H = 18;

    public record Rect(int x, int y, int w, int h) {
        public int right() {
            return x + w;
        }

        public int bottom() {
            return y + h;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }
    }

    /** Keep glyphs on whole pixels wherever possible. / 屏幕放得下时，文字只按整数倍缩放。 */
    public static UsecAttachmentLayout of(int width, int height) {
        double fit = Math.min((width - 8.0) / PANEL_W, (height - 8.0) / PANEL_H);
        double scale = fit < 1 ? Math.max(0.25, fit) : Math.min(2, Math.floor(fit));
        return new UsecAttachmentLayout(Math.floor((width - PANEL_W * scale) / 2),
                Math.floor((height - PANEL_H * scale) / 2), scale);
    }

    public double localX(double screenX) {
        return (screenX - originX) / scale;
    }

    public double localY(double screenY) {
        return (screenY - originY) / scale;
    }

    static Rect station(Card card) {
        return switch (card) {
            case CHAMBER -> new Rect(8, 94, 90, 45);
            case MAGAZINE -> new Rect(101, 94, 204, 45);
            case MUZZLE -> new Rect(308, 94, 96, 45);
        };
    }

    static int clampScroll(int first, int count) {
        return Math.clamp(first, 0, Math.max(0, count - VISIBLE_ROWS));
    }

    static Rect row(int index, int first) {
        return new Rect(TRAY.x(), TRAY.y() + (index - first) * ROW_H, TRAY.w() - 6, ROW_H);
    }

    static int rowAt(double y, int first) {
        return first + (int) (y - TRAY.y()) / ROW_H;
    }

    static Rect thumb(int first, int count) {
        int height = Math.max(6, TRAY.h() * VISIBLE_ROWS / count);
        int y = TRAY.y() + first * (TRAY.h() - height) / (count - VISIBLE_ROWS);
        return new Rect(TRAY.right() - 3, y, 3, height);
    }

    static Rect icon(Rect area) {
        return new Rect(area.x() + 4, area.y() + 1, 22, 20);
    }

    /**
     * Keep magazine actions in the same order on the rifle and on every spare, regardless of model order.
     * 枪上和备用弹匣的操作顺序一致，不依赖模型中的按钮顺序。
     */
    static Rect button(Rect area, Label label) {
        boolean loose = area.h() == ROW_H;
        int y = area.bottom() - BUTTON_H - (loose ? 2 : 3);
        if (loose && (label == Label.CHAMBER || label == Label.ATTACH)) {
            return new Rect(area.right() - 65, y, 62, BUTTON_H);
        }
        if (!loose && !area.equals(station(Card.MAGAZINE))) {
            return new Rect(area.x() + 4, y, area.w() - 8, BUTTON_H);
        }
        int column = switch (label) {
            case LOAD_FMJ -> 0;
            case LOAD_AP -> 1;
            case UNLOAD -> 2;
            case REMOVE, INSERT -> 3;
            default -> throw new IllegalArgumentException(label.name());
        };
        int stride = loose ? 46 : 49;
        return new Rect(area.right() - (4 - column) * stride, y, stride - 3, BUTTON_H);
    }

    static @Nullable Button hit(Rect area, List<Button> buttons, double x, double y) {
        if (area.h() == ROW_H && !TRAY.contains(x, y)) {
            return null;
        }
        for (Button button : buttons) {
            if (button(area, button.label()).contains(x, y)) {
                return button;
            }
        }
        return null;
    }
}
