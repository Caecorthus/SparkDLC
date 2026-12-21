package dev.caecorthus.sparkdlc.client.role.civilian.usec;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentLayout.Rect;
import dev.caecorthus.sparkdlc.client.role.civilian.usec.UsecAttachmentModel.Card;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecAmmoType;
import dev.caecorthus.sparkdlc.role.civilian.usec.UsecRifleState;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.Identifier;

/**
 * The atlas holds the open case and two patches including their shadows. The round uses the same silhouette and
 * ammo tint as the tray. / 图集包含枪盒和两块带阴影的配件贴图。膛内子弹与托盘共用轮廓和弹种颜色。
 */
final class UsecAttachmentRifleArt {
    private static final Identifier CASE = SparkDLC.id("textures/gui/axmc_case.png");
    private static final int WIDTH = 412;
    private static final int HEIGHT = 264;

    private UsecAttachmentRifleArt() {
    }

    static void draw(DrawContext context, UsecRifleState rifle) {
        context.drawTexture(CASE, 0, 0, 0, 0, WIDTH, UsecAttachmentLayout.PANEL_H, WIDTH, HEIGHT);
        if (rifle.hasMagazine()) {
            context.drawTexture(CASE, 151, 61, 0, 232, 44, 31, WIDTH, HEIGHT);
        }
        if (rifle.suppressor()) {
            context.drawTexture(CASE, 331, 39, 44, 232, 72, 29, WIDTH, HEIGHT);
        }
        if (rifle.chamber() != null) {
            round(context, 157, 47, rifle.chamber());
        }
    }

    /** Bounds on the lid, used to highlight the part belonging to a station. / 鼠标指向配件位时标出枪上的对应部位。 */
    static Rect location(Card card, boolean suppressed) {
        return switch (card) {
            case CHAMBER -> new Rect(151, 43, 32, 13);
            case MAGAZINE -> new Rect(152, 62, 39, 24);
            case MUZZLE -> suppressed ? new Rect(333, 39, 65, 22) : new Rect(335, 41, 32, 18);
        };
    }

    static void round(DrawContext context, int x, int y, UsecAmmoType ammo) {
        int tint = 0xFF000000 | ammo.color();
        context.fill(x, y, x + 11, y + 5, 0xFFAD6D31);
        context.fill(x, y, x + 11, y + 3, 0xFFFFCA70);
        context.fill(x, y + 1, x + 11, y + 2, 0xFFFFF1B9);
        context.fill(x + 1, y, x + 2, y + 5, 0xFF7F522C);
        context.fill(x + 11, y + 1, x + 13, y + 4, 0xFFEBB45C);
        context.fill(x + 13, y + 1, x + 18, y + 4, tint);
        context.fill(x + 13, y + 1, x + 17, y + 2, UsecAttachmentPaint.ammoColor(ammo));
        if (ammo == UsecAmmoType.AP) {
            context.fill(x + 8, y, x + 10, y + 5, tint);
            context.fill(x + 18, y + 2, x + 20, y + 3, 0xFFFFD7C2);
        }
    }
}
