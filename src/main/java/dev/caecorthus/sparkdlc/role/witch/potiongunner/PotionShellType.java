package dev.caecorthus.sparkdlc.role.witch.potiongunner;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;

import java.util.Optional;

/**
 * The four Potion Gunner shells. The serialized key is stored on a loaded launcher and must stay stable.
 * 药炮手的四种炮弹。序列化 key 存在已装填的炮筒上，必须保持稳定。
 */
public enum PotionShellType {
    /**
     * Blindness + Slowness II, non-allies only. 7×7 since owner 2026-12-12 ("其他弹药的范围也扩大点"), 5 until then.
     * 失明 + 缓慢 II，仅非己方。自所有者 2026-12-12（“其他弹药的范围也扩大点”）起为 7×7，此前为 5。
     */
    DK("dk", "gw_dk_shell", 50, 7, false, 0x4B3B8F),
    /**
     * Extra skill and item cooldown, non-allies only. 9×9 since owner 2026-12-12, 7 until then.
     * 额外技能与物品冷却，仅非己方。自所有者 2026-12-12 起为 9×9，此前为 7。
     */
    AC("ac", "gw_ac_shell", 100, 9, false, 0x2FB8C9),
    /**
     * Steals gold for the gunner, non-allies only. 9×9 since owner 2026-12-12 ("给经济的那个炮弹的范围 + 偷经济的能力
     * 大幅加强"), 3 until then.
     * 为药炮手偷取金币，仅非己方。自所有者 2026-12-12（“给经济的那个炮弹的范围 + 偷经济的能力大幅加强”）起为 9×9，此前为 3。
     */
    MR("mr", "gw_mr_shell", 125, 9, false, 0xE0B23A),
    /**
     * Kills everyone, the gunner and witch teammates included. A 10-block cube, half edge 5, since owner 2026-12-05
     * ("爆炸范围扩大到半径为 5"); 9 from owner 2026-11-30 ("炸的范围…奇小无比"), 5 until then. The cube is centred on
     * the burst point, not on a block, so an even edge is as good as an odd one.
     * 炸死所有人，含药炮手本人与魔女队友。自所有者 2026-12-05（“爆炸范围扩大到半径为 5”）起为 10 格立方体（半边长 5）；
     * 2026-11-30（“炸的范围…奇小无比”）起为 9，此前为 5。立方体以爆点而非方块为中心，所以偶数边长与奇数边长并无区别。
     */
    TR("tr", "tr_shell", 200, 10, true, 0xD8432F);

    private final String key;
    private final String path;
    private final int price;
    private final int size;
    private final boolean hitsEveryone;
    private final int color;

    PotionShellType(String key, String path, int price, int size, boolean hitsEveryone, int color) {
        this.key = key;
        this.path = path;
        this.price = price;
        this.size = size;
        this.hitsEveryone = hitsEveryone;
        this.color = color;
    }

    /** Stable serialized key. / 稳定的序列化 key。 */
    public String key() {
        return key;
    }

    public Identifier itemId() {
        return SparkDLC.id(path);
    }

    public String shopEntryId() {
        return "sparkdlc_potion_gunner_" + path;
    }

    public int price() {
        return price;
    }

    /**
     * Edge length N of the N×N×N blast cube; what stands in the blast's way is judged by {@code PotionBlastCover}.
     * N×N×N 爆炸立方体的边长 N；爆炸途中的遮挡由 {@code PotionBlastCover} 判定。
     */
    public int size() {
        return size;
    }

    public boolean hitsEveryone() {
        return hitsEveryone;
    }

    /** Trail and debris tint. / 烟迹与碎片颜色。 */
    public int color() {
        return color;
    }

    public static Optional<PotionShellType> byKey(String key) {
        for (PotionShellType type : values()) {
            if (type.key.equals(key)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
