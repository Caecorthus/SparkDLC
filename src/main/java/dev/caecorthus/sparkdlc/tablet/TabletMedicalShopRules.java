package dev.caecorthus.sparkdlc.tablet;

import dev.caecorthus.sparkdlc.health.medical.MedicalKind;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Pure rules of the tablet's medical shop (owner 2026-12-05: "平板给所有人开一个医疗商城（仅血量模式）", every SparkDLC
 * medical item for 25 to 150 coins). Both sides: the client page and the server purchase read the same catalogue and
 * prices. The shop is open to every living round player while health mode is on, whatever their role or faction; it
 * sells for coins only, charged like a Wathe shop purchase (personal coins, then the killer team purse).
 * 平板医疗商城的纯规则（所有者 2026-12-05：“平板给所有人开一个医疗商城（仅血量模式）”，SparkDLC 的全部医疗物品，售价 25 至 150
 * 金币）。两端共用：客户端页面与服务端购买读取同一份目录与价格。血量模式开启时，商城面向每名存活的局内玩家，与职业、阵营无关；
 * 只收金币，扣款方式与 Wathe 商店购买相同（先个人金币，再杀手团队钱包）。
 */
public final class TabletMedicalShopRules {
    /** Cheapest and dearest price the owner allowed. / 所有者允许的最低与最高价格。 */
    public static final int MIN_PRICE = 25;
    public static final int MAX_PRICE = 150;
    /** Every medical item, in {@link MedicalKind} order (the design table's). / 全部医疗物品，按 MedicalKind 顺序（即设计表顺序）。 */
    public static final List<MedicalKind> CATALOGUE = List.of(MedicalKind.values());

    private TabletMedicalShopRules() {
    }

    /**
     * The coin price of one fresh item. Cheap single fixes (band-aid, tourniquet) sit at the bottom, the reusable or
     * whole-body treatments (medkits, the regeneration injector, R-03, the professional surgery kit) at the top.
     * 一件全新物品的金币价格。便宜的单次处理（创口贴、止血带）在最低档，可重复使用或作用于全身的治疗（急救包、再生强效剂、
     * R-03、专业手术包）在最高档。
     */
    public static int price(MedicalKind kind) {
        return switch (kind) {
            case BAND_AID -> 25;
            case TOURNIQUET -> 40;
            case BANDAGE, HEMOSTATIC, SPLINT, TRANQUILIZER -> 50;
            case CONCENTRATED_SEDATIVE -> 60;
            case STIMULANT, EXPERIMENTAL_HEMOSTATIC, FIELD_SURGERY_KIT -> 75;
            case AFAK -> 100;
            case R03_SERUM, PRO_SURGERY_KIT -> 125;
            case REGEN_INJECTOR, PRO_MEDKIT -> 150;
        };
    }

    /**
     * Whether the shop is open to a player: health mode on and the player playing and alive in the round.
     * 商城是否对玩家开放：血量模式开启，且玩家在局内存活。
     */
    public static boolean isOpen(boolean healthMode, boolean playingAndAlive) {
        return healthMode && playingAndAlive;
    }

    /** The kind whose published id is {@code id}, or null. / 已发布 id 为 {@code id} 的种类，或 null。 */
    public static @Nullable MedicalKind byId(String id) {
        for (MedicalKind kind : CATALOGUE) {
            if (kind.id().equals(id)) {
                return kind;
            }
        }
        return null;
    }
}
