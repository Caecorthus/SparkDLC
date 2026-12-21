package dev.caecorthus.sparkdlc.client.role.civilian.prophet;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.caecorthus.sparkdlc.client.role.civilian.prophet.ProphetLayout.Rect;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.opengl.GL11;

/** The folio, its 16 px illustrations and fitted text. / 册页、16 像素插图与按宽度裁好的文字。 */
final class ProphetPaint {
    static final int CREAM = 0xFFFFF3D8;
    static final int GOLD = 0xFFFFDC67;
    static final int INK = 0xFF30203B;
    static final int RED = 0xFF92233C;
    static final int ALERT = 0xFFFF9299;
    static final int RULE = 0xFFD8BC95;
    static final int DIM = 0xFF665365;
    static final int MUTED = 0xFFCFC3DF;
    static final int HOVER = 0xFF49395F;
    private static final Identifier SYMBOLS = texture("symbols");

    // Last row of the atlas, after the two sets of causes. / 图集末行，排在两组死因后。
    enum Mark {
        TIME, COINS, WARNING, QUILL, EYE, CHECK, CROSS, STAR, BACK, NEXT, CLOSED_EYE
    }

    record Label(String text, int width) {
    }

    private final ProphetLayout frame;
    private final Identifier sheet;
    private final TextRenderer font;

    ProphetPaint(ProphetLayout frame, String sheet, TextRenderer font) {
        this.frame = frame;
        this.sheet = texture(sheet);
        this.font = font;
    }

    private static Identifier texture(String name) {
        return Identifier.of("sparkdlc", "textures/gui/prophet/" + name + ".png");
    }

    Label fit(Text text, int width) {
        String value = text.getString();
        int measured = font.getWidth(value);
        if (measured <= width) {
            return new Label(value, measured);
        }
        int room = width - font.getWidth("…");
        String clipped = room <= 0 ? "" : font.trimToWidth(value, room) + "…";
        return new Label(clipped, font.getWidth(clipped));
    }

    static void scrim(DrawContext c, int width, int height) {
        c.fill(0, 0, width, height, 0x940C0917);
    }

    void draw(DrawContext c, Runnable contents) {
        MatrixStack matrices = c.getMatrices();
        boolean blending = GL11.glIsEnabled(GL11.GL_BLEND);
        float[] color = RenderSystem.getShaderColor();
        float red = color[0];
        float green = color[1];
        float blue = color[2];
        float alpha = color[3];
        matrices.push();
        try {
            matrices.translate(frame.x(), frame.y(), 0);
            matrices.scale(frame.scale(), frame.scale(), 1.0F);
            c.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            c.fill(3, 4, frame.w() + 2, frame.h() + 2, 0x60000000);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            c.drawTexture(sheet, 0, 0, 0, 0, frame.w(), frame.h(), frame.w(), frame.h());
            contents.run();
        } finally {
            matrices.pop();
            c.setShaderColor(red, green, blue, alpha);
            if (blending) {
                RenderSystem.enableBlend();
            } else {
                RenderSystem.disableBlend();
            }
        }
    }

    /** Flush solid fills before changing layers for icons and type. / 先提交纯色填充，再切换图层绘制图标和文字。 */
    @SuppressWarnings("deprecation")
    static void batch(DrawContext c, Runnable fills) {
        c.draw(fills);
    }

    static void mark(DrawContext c, Mark icon, int x, int y) {
        symbol(c, icon.ordinal(), 2, x, y);
    }

    static void symbol(DrawContext c, int column, int row, int x, int y) {
        // A text or fill flush can disable blending. / 提交文字或填充批次可能会关闭混合。
        RenderSystem.enableBlend();
        c.drawTexture(SYMBOLS, x, y, column * 16, row * 16, 16, 16, 192, 48);
    }

    static void fill(DrawContext c, Rect area, int color) {
        c.fill(area.x(), area.y(), area.right(), area.bottom(), color);
    }

    static void ribbon(DrawContext c, Rect area, int color) {
        int middle = area.y() + area.h() / 2;
        c.fill(area.x() + 3, area.y(), area.right(), area.bottom(), color);
        for (int i = 0; i < 3; i++) {
            c.fill(area.x() + i, area.y(), area.x() + i + 1, middle - 3 + i, color);
            c.fill(area.x() + i, middle + 3 - i, area.x() + i + 1, area.bottom(), color);
        }
    }

    void title(DrawContext c, Label label, int center, int y) {
        MatrixStack matrices = c.getMatrices();
        matrices.push();
        matrices.translate(center - label.width(), y, 0);
        matrices.scale(2.0F, 2.0F, 1.0F);
        text(c, label, 0, 0, CREAM);
        matrices.pop();
    }

    void centered(DrawContext c, Label label, Rect area, int color) {
        text(c, label, area.x() + (area.w() - label.width()) / 2, area.y() + (area.h() - 8) / 2, color);
    }

    void text(DrawContext c, Label label, int x, int y, int color) {
        c.drawText(font, label.text(), x, y, color, false);
    }
}
