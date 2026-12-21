package dev.caecorthus.sparkdlc.client.role.civilian.seeker.console;

/**
 * Two equal device bays. Confirmation replaces the primary keys without moving the instruments.
 * 两个等宽设备舱。二次确认替换主按键，仪表位置不变。
 */
record SeekerConsoleLayout(int x, int y, int width, int height) {
    static final int PLATE_WIDTH = 160;
    static final int PLATE_HEIGHT = 56;
    static final int KEY_HEIGHT = 26;
    static final int LINE = 11;
    private static final int RIM = 12;
    private static final int GAP = 8;
    private static final int HEADER = 32;
    private static final int READOUT = 40;

    static SeekerConsoleLayout centered(int width, int height, int hintLines) {
        int panel = Math.min(width - 16, 2 * (RIM + PLATE_WIDTH) + GAP) & ~1;
        int body = HEADER + PLATE_HEIGHT + READOUT + KEY_HEIGHT * 2 + GAP + RIM;
        int full = body + (hintLines == 0 ? 0 : 4 + hintLines * LINE);
        return new SeekerConsoleLayout((width - panel) / 2, (height - full) / 2, panel, full);
    }

    int innerWidth() {
        return width - 2 * RIM;
    }

    int bayWidth() {
        return (innerWidth() - GAP) / 2;
    }

    /** At 320 px, “Search Car” and “Battery 100%” need all 128 px. / 最窄时英文设备名和满电提示共需 128 像素。 */
    int captionInset() {
        return Math.clamp((bayWidth() - 128) / 2, 4, 6);
    }

    int left() {
        return x + RIM;
    }

    int right() {
        return left() + bayWidth() + GAP;
    }

    int plateY() {
        return y + HEADER;
    }

    int primaryY() {
        return plateY() + PLATE_HEIGHT + READOUT;
    }

    int footerY() {
        return primaryY() + KEY_HEIGHT + GAP;
    }

    int hintY() {
        return footerY() + KEY_HEIGHT + 4;
    }

    int footerWidth(boolean tablet) {
        return tablet ? (innerWidth() - 2 * GAP) / 3 : bayWidth();
    }

    int tabletX() {
        return x + (width - footerWidth(true)) / 2;
    }
}
