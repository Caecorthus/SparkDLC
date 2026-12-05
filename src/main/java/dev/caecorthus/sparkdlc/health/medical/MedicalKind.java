package dev.caecorthus.sparkdlc.health.medical;

/**
 * The fifteen medical items (owner 2026-12-01), in the table order of the design. Pure data, both sides: each kind
 * knows its id path (the item id is {@code sparkdlc:<id>}), its uses (durability points; the last point spent removes
 * the item) and its use time in ticks ({@code 0} = instant, {@link #CONTINUOUS} = a medkit that treats once a second
 * while it is held). What each kind does is {@link MedicalRules} and {@link MedicalTreatments}. The ids are published
 * names: never rename one.
 *
 * 十五种医疗物品（所有者 2026-12-01），按设计表格的顺序。纯数据，两端共用：每种都知道自己的 id 路径（物品 id 为
 * {@code sparkdlc:<id>}）、使用次数（耐久点数；用掉最后一点即移除物品）与使用时间（刻；{@code 0} 为即时，{@link #CONTINUOUS}
 * 为急救包，持续按住期间每秒治疗一次）。各种类的作用见 {@link MedicalRules} 与 {@link MedicalTreatments}。id 是已发布的名字：
 * 不要改名。
 */
public enum MedicalKind {
    BAND_AID("band_aid", 1, 0),
    BANDAGE("bandage", 5, 0),
    TOURNIQUET("tourniquet", 1, 0),
    HEMOSTATIC("hemostatic", 3, 0),
    SPLINT("splint", 1, 0),
    CONCENTRATED_SEDATIVE("concentrated_sedative", 4, 80),
    TRANQUILIZER("tranquilizer", 1, 20),
    STIMULANT("stimulant", 1, 20),
    EXPERIMENTAL_HEMOSTATIC("experimental_hemostatic", 1, 20),
    REGEN_INJECTOR("regen_injector", 1, 20),
    R03_SERUM("r03_serum", 1, 20),
    AFAK("afak", 400, MedicalKind.CONTINUOUS),
    PRO_MEDKIT("pro_medkit", 600, MedicalKind.CONTINUOUS),
    FIELD_SURGERY_KIT("field_surgery_kit", 1, 160),
    PRO_SURGERY_KIT("pro_surgery_kit", 4, 300);

    /** The use time of a medkit: no end, one treatment step a second. / 急救包的使用时间：没有终点，每秒一步治疗。 */
    public static final int CONTINUOUS = -1;

    private final String id;
    private final int uses;
    private final int useTicks;

    MedicalKind(String id, int uses, int useTicks) {
        this.id = id;
        this.uses = uses;
        this.useTicks = useTicks;
    }

    /** The id path, e.g. {@code band_aid}. / id 路径，例如 {@code band_aid}。 */
    public String id() {
        return id;
    }

    /** Durability points of a fresh item. / 全新物品的耐久点数。 */
    public int uses() {
        return uses;
    }

    /** Use time in ticks: 0 instant, {@link #CONTINUOUS} a medkit. / 使用时间（刻）：0 为即时，{@link #CONTINUOUS} 为急救包。 */
    public int useTicks() {
        return useTicks;
    }

    /** Acts at once on a click. / 点击即生效。 */
    public boolean instant() {
        return useTicks == 0;
    }

    /** A medkit: treats once a second while held. / 急救包：按住期间每秒治疗一次。 */
    public boolean continuous() {
        return useTicks == CONTINUOUS;
    }
}
