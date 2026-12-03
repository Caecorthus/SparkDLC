package dev.caecorthus.sparkdlc.attack.api;

import dev.caecorthus.sparkdlc.attack.ProtectionDispatch;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The one registry of the protections, with ids, in one order, for both damage modes. A feature registers its
 * immunities and shields ({@link ProtectionRule}), the repeats ({@link AttackRepeat}) and the pierce floors
 * ({@link PierceFloor}) here, from {@code SparkDLC#registerProtections} only, whose written order is the asking order:
 * within each list the rules are asked in registration order, every immunity before any shield, and the first shield
 * that takes an attack is the one that is spent. An id is {@code sparkdlc:<snake_case>}, a constant owned by the
 * protection's feature; it names the protection for the classic adapter ({@link ClassicProtection}) and the tests, and
 * is never saved nor sent. The core names no protection.
 *
 * 各项保护唯一的登记表，带 id、一种顺序，两种伤害模式共用。各功能在此注册其免疫与护盾（{@link ProtectionRule}）、重复规则
 * （{@link AttackRepeat}）与穿透下限（{@link PierceFloor}），且只从 {@code SparkDLC#registerProtections} 注册，那里的书写顺序就是
 * 询问顺序：每张列表按注册顺序询问，所有免疫先于任何护盾，第一个接下攻击的护盾就是被消耗的那一个。id 为
 * {@code sparkdlc:<snake_case>}，是该保护所属功能拥有的常量；它为原模式适配器（{@link ClassicProtection}）与测试指明保护，从不
 * 保存、也不上线路。核心不点名任何保护。
 */
public final class Protections {
    private static final Map<Identifier, Entry> BY_ID = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final List<ProtectionRule> IMMUNITIES = new CopyOnWriteArrayList<>();
    private static final List<ProtectionRule> SHIELDS = new CopyOnWriteArrayList<>();
    private static final List<Identifier> IMMUNITY_IDS = new CopyOnWriteArrayList<>();
    private static final List<Identifier> SHIELD_IDS = new CopyOnWriteArrayList<>();
    private static final List<Named<AttackRepeat>> REPEATS = new CopyOnWriteArrayList<>();
    private static final List<Named<PierceFloor>> PIERCE_FLOORS = new CopyOnWriteArrayList<>();
    private static final List<Named<ClassicPierceReserve>> CLASSIC_RESERVES = new CopyOnWriteArrayList<>();

    private Protections() {
    }

    /** A registered protection: its id, its stage and its rule. / 一项已注册的保护：id、阶段与规则。 */
    public record Entry(Identifier id, AttackScope.Stage stage, ProtectionRule rule) {
    }

    private record Named<T>(Identifier id, T rule) {
    }

    /**
     * Adds an immunity: asked about every attack, before any shield, in registration order; the first that voids an
     * attack ends it and nothing is spent on it.
     * 添加一项免疫：每次攻击都会询问，先于任何护盾，按注册顺序；第一个判其无效者即结束它，不为它消耗任何东西。
     */
    public static void registerImmunity(Identifier id, ProtectionRule rule) {
        add(new Entry(id, AttackScope.Stage.IMMUNITIES, Objects.requireNonNull(rule, "rule")));
        IMMUNITY_IDS.add(id);
        IMMUNITIES.add(rule);
    }

    /**
     * Adds a shield: asked, after every immunity and in registration order, about every attack offered to shields;
     * the first that takes the attack ends it, so registration order is the order a victim's protections are spent in.
     * 添加一个护盾：在所有免疫之后、按注册顺序，就每次交给护盾的攻击询问；第一个接下攻击者即结束它，因此注册顺序就是受害者各项
     * 保护被消耗的顺序。
     */
    public static void registerShield(Identifier id, ProtectionRule rule) {
        add(new Entry(id, AttackScope.Stage.SHIELDS, Objects.requireNonNull(rule, "rule")));
        SHIELD_IDS.add(id);
        SHIELDS.add(rule);
    }

    /**
     * Adds a repeat: asked, in registration order, about an attack a shield has just taken whole. / 添加一条重复规则：
     * 按注册顺序，就刚被护盾整个接下的攻击询问。
     */
    public static void registerRepeat(Identifier id, AttackRepeat rule) {
        REPEATS.add(new Named<>(unique(id), Objects.requireNonNull(rule, "rule")));
    }

    /**
     * Adds a pierce floor: asked once per attack when its budget is set; the largest floor wins, so the order does not
     * matter. / 添加一条穿透下限：每次攻击在设定额度时询问一次；取最大者，因此顺序无关。
     */
    public static void registerPierceFloor(Identifier id, PierceFloor rule) {
        PIERCE_FLOORS.add(new Named<>(unique(id), Objects.requireNonNull(rule, "rule")));
    }

    /**
     * Transitional: adds a pierce budget a weapon still keeps around its classic kill ({@link ClassicPierceReserve}).
     * 过渡用：添加一份武器仍保存在其原模式击杀外围的穿透额度（{@link ClassicPierceReserve}）。
     */
    public static void registerClassicPierceReserve(Identifier id, ClassicPierceReserve reserve) {
        CLASSIC_RESERVES.add(new Named<>(unique(id), Objects.requireNonNull(reserve, "reserve")));
    }

    private static void add(Entry entry) {
        synchronized (BY_ID) {
            unique(entry.id());
            BY_ID.put(entry.id(), entry);
        }
    }

    private static Identifier unique(Identifier id) {
        Objects.requireNonNull(id, "id");
        synchronized (BY_ID) {
            if (BY_ID.containsKey(id) || named(REPEATS, id) || named(PIERCE_FLOORS, id) || named(CLASSIC_RESERVES, id)) {
                throw new IllegalStateException("protection id registered twice: " + id);
            }
        }
        return id;
    }

    private static boolean named(List<? extends Named<?>> list, Identifier id) {
        for (Named<?> named : list) {
            if (named.id().equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** The protection registered under {@code id}, or null. / 以 {@code id} 注册的保护；没有则为 null。 */
    public static @Nullable Entry entry(Identifier id) {
        return BY_ID.get(id);
    }

    /** The ids of one stage, in asking order. / 某一阶段的 id，按询问顺序。 */
    public static List<Identifier> ids(AttackScope.Stage stage) {
        return List.copyOf(stage == AttackScope.Stage.IMMUNITIES ? IMMUNITY_IDS : SHIELD_IDS);
    }

    /** The ids of the repeats, in asking order. / 重复规则的 id，按询问顺序。 */
    public static List<Identifier> repeatIds() {
        return ids(REPEATS);
    }

    /** The ids of the pierce floors. / 穿透下限的 id。 */
    public static List<Identifier> pierceFloorIds() {
        return ids(PIERCE_FLOORS);
    }

    private static List<Identifier> ids(List<? extends Named<?>> list) {
        List<Identifier> ids = new ArrayList<>(list.size());
        for (Named<?> named : list) {
            ids.add(named.id());
        }
        return List.copyOf(ids);
    }

    /**
     * The attack's pierce budget: its own {@link Attack#pierce()} raised to the largest {@link PierceFloor}. Asks
     * every floor once. / 攻击的穿透额度：其自身的 {@link Attack#pierce()} 提升到最大的 {@link PierceFloor}。每个下限问一次。
     */
    public static int pierceOf(Attack attack) {
        int pierce = attack.pierce();
        for (Named<PierceFloor> floor : PIERCE_FLOORS) {
            pierce = Math.max(pierce, floor.rule().floor(attack));
        }
        return pierce;
    }

    /**
     * The one ask of a landing that judges a whole attack before it lands (the body-health pool): every immunity,
     * then every shield if the attack is offered to them, on the budget {@link #pierceOf}.
     * 在攻击落下之前整体评判它的落点（部位血量池）唯一的一次询问：所有免疫，攻击交给护盾时再问所有护盾，额度为 {@link #pierceOf}。
     */
    public static ProtectionDecision decide(Attack attack) {
        return ProtectionDispatch.decide(IMMUNITIES, SHIELDS, attack, pierceOf(attack));
    }

    /**
     * Whether a registered {@link AttackRepeat} lands {@code attack}, just taken whole by a shield, once more.
     * 是否有已注册的 {@link AttackRepeat} 让刚被护盾整个接下的 {@code attack} 再落一次。
     */
    public static boolean repeats(Attack attack) {
        for (Named<AttackRepeat> repeat : REPEATS) {
            if (repeat.rule().repeats(attack)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Transitional: spends one pierce of a classic {@code attack} from the first reserve that has one.
     * 过渡用：从第一份尚有额度的储备中为原模式 {@code attack} 花一次穿透。
     */
    public static boolean spendClassicReserve(Attack attack) {
        for (Named<ClassicPierceReserve> reserve : CLASSIC_RESERVES) {
            if (reserve.rule().trySpend(attack)) {
                return true;
            }
        }
        return false;
    }
}
