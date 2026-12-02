package dev.caecorthus.sparkdlc.health;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The nine parts of a player's body-health pool, each with its own maximum. Pure data, shared by both sides. The two
 * feet (owner 2026-12-01) came last, after the seven parts the pool had before, which is why they follow the legs.
 *
 * <p>The declaration order is a contract: {@link BodyHealthComponent} writes its sync packet in this order, so a
 * part is added at the end and none is reordered. {@link #id()} is what {@code /sparkdlc:healthMode set} takes and
 * what the client names its assets and lang keys after; do not rename one.</p>
 *
 * 玩家部位血量池的九个部位，各有自己的上限。纯数据，两端共用。双脚（所有者 2026-12-01）是在原有七个部位之后加入的，因此排在
 * 双腿之后。
 *
 * <p>声明顺序属于契约：{@link BodyHealthComponent} 按此顺序写同步包，因此新部位只能追加在末尾，已有部位不得调换顺序。
 * {@link #id()} 是 {@code /sparkdlc:healthMode set} 接受的参数，也是客户端资源与语言键的命名依据；不要改名。</p>
 */
public enum BodyPart {
    HEAD(35),
    CHEST(85),
    ABDOMEN(70),
    LEFT_ARM(60),
    RIGHT_ARM(60),
    LEFT_LEG(65),
    RIGHT_LEG(65),
    LEFT_FOOT(20),
    RIGHT_FOOT(20);

    private final int maxHealth;
    private final String id;

    BodyPart(int maxHealth) {
        this.maxHealth = maxHealth;
        this.id = name().toLowerCase(Locale.ROOT);
    }

    /**
     * The BASE maximum of this part: full health and the default, the same for everybody. A player's current maximum
     * may be lower ({@link BodyHealthComponent#maxHealth(BodyPart)}); whatever means "this player's maximum" reads that.
     * 该部位的基础上限：即满血量与默认值，对所有人相同。玩家的当前上限可能更低（{@link BodyHealthComponent#maxHealth(BodyPart)}）；
     * 凡表示“该玩家的上限”之处读取的是后者。
     */
    public int maxHealth() {
        return maxHealth;
    }

    /** Stable snake_case name, e.g. {@code left_arm}. / 稳定的蛇形命名，例如 {@code left_arm}。 */
    public String id() {
        return id;
    }

    /**
     * Whether this is a vital part (head and chest): a pool with a vital part at zero is lethal
     * ({@link BodyDamageRules#isLethal}).
     * 是否为要害部位（头部与胸部）：要害部位归零的血量池即为致死状态（{@link BodyDamageRules#isLethal}）。
     */
    public boolean vital() {
        return this == HEAD || this == CHEST;
    }

    /** The part with this {@link #id()}, or null. / 具有该 {@link #id()} 的部位，没有则为 null。 */
    public static @Nullable BodyPart byId(String id) {
        for (BodyPart part : values()) {
            if (part.id.equals(id)) {
                return part;
            }
        }
        return null;
    }
}
