package dev.caecorthus.sparkdlc.gamemode.rainvillage;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * The seven keepsakes (信物) of the Rain-Prayer Village (owner 2026-12-15): each is held by one of the village's dead at
 * one place, and is gained by releasing that dead one. They are state of the round ({@link RainVillageRiteComponent}),
 * never items. The {@link #id()} is the save name and the command word, the ordinal the wire value.
 * 祈雨村的七件信物（所有者 2026-12-15）：每件都由村中的一名亡魂留在一处地方，超度该亡魂即可获得。它们是对局的状态
 * （{@link RainVillageRiteComponent}），从来不是物品。{@link #id()} 是存盘名与命令中的写法，序号是网络所用的值。
 */
public enum RainVillageRelic {
    /** 裂纹瓷碗: the herb shop, its owner. / 草药堂，草药店老板。 */
    MEDICINE_BOWL("medicine_bowl"),
    /** 枣木织梭: the old well, the villagers who drank from it. / 古井，喝了井水的村民。 */
    SHUTTLE("shuttle"),
    /** 笑脸纸人: the funeral shop, its owner. / 白事铺，白事铺老板。 */
    PAPER_BRIDE("paper_bride"),
    /** 驱邪符: the Dragon King temple, the rain priestess. / 龙王庙，雨神婆。 */
    TALISMAN("talisman"),
    /** 罪账册: the ancestral hall, the village chief. / 祠堂，柏村长。 */
    LEDGER("ledger"),
    /** 血字麻布: the dungeon, the blacksmith. / 地牢，铁匠李。 */
    BLOOD_LETTER("blood_letter"),
    /** 苦楝花手帕: the old locust tree, Ma Xiaozhi. / 老槐树，马晓织。 */
    HANDKERCHIEF("handkerchief");

    private static final RainVillageRelic[] VALUES = values();

    private final String id;
    private final String nameKey;
    private final Identifier texture;

    RainVillageRelic(String id) {
        this.id = id;
        this.nameKey = "message.sparkdlc.rain_village.relic." + id;
        this.texture = SparkDLC.id("textures/gui/rain_village/relic/" + id + ".png");
    }

    public String id() {
        return id;
    }

    /** The lang key of the keepsake's name. / 信物名称的语言键。 */
    public String nameKey() {
        return nameKey;
    }

    /** The lang key of the place it is bound to. / 信物所在地名的语言键。 */
    public String placeKey() {
        return nameKey + ".place";
    }

    /** The lang key of the dead one who holds it. / 持有信物的亡魂的语言键。 */
    public String deadKey() {
        return nameKey + ".dead";
    }

    /** The 32x32 icon. / 32x32 图标。 */
    public Identifier texture() {
        return texture;
    }

    /** The keepsake saved as {@code id}, null for anything else. / 以 {@code id} 存盘的信物；其他值返回 null。 */
    static @Nullable RainVillageRelic byId(String id) {
        for (RainVillageRelic relic : VALUES) {
            if (relic.id.equals(id)) {
                return relic;
            }
        }
        return null;
    }
}
