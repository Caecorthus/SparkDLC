package dev.caecorthus.sparkdlc.gamemode.teamfight;

import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorPiece;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSet;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.ArmorSetEdit;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import dev.caecorthus.sparkdlc.headset.HeadsetSlots;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntFunction;

/**
 * What a team fight loadout may contain, decided in one place for the server and the two screens (owner 2026-12-05):
 * the gun catalog built from TACZ's index, which items may stand in an armor set, and the sanitizing of what a
 * client sent. Launchers are forbidden: a gun of TACZ type {@code rpg} or one whose own bullet explodes (the RPG-7,
 * the M320) is not in the catalog, and neither is an attachment that makes bullets explode (the HE ammunition mod),
 * since "every attachment unlocked" must not bring explosives back.
 * 团队战配装可以包含什么，在这一处为服务端与两个界面统一决定（所有者 2026-12-05）：由 TACZ 索引生成的枪械目录、哪些物品可以放进
 * 护甲套，以及对客户端发来内容的校正。禁止发射器：TACZ 类型为 {@code rpg} 的枪，或自身子弹会爆炸的枪（RPG-7、M320）不在目录中；
 * 让子弹爆炸的配件（高爆弹药改装）同样不在，因为“全部配件解锁”不应把爆炸物带回来。
 */
public final class TeamFightLoadouts {
    /** TACZ's tab type of the launchers. / 发射器在 TACZ 中的分类。 */
    public static final String LAUNCHER_TYPE = "rpg";

    // The guns a player who never saved a loadout starts with, where the gun packs have them.
    // 从未保存过配装的玩家的默认枪械（枪包中存在时）。
    private static final Identifier DEFAULT_PRIMARY = Identifier.of(TaczGuns.MOD_ID, "m4a1");
    private static final Identifier DEFAULT_SECONDARY = Identifier.of(TaczGuns.MOD_ID, "glock_17");
    private static final String DEFAULT_PRIMARY_TYPE = "rifle";

    private static final long CATALOG_LIFETIME_NANOS = 5_000_000_000L;
    private static @Nullable GunCatalog cachedCatalog;
    private static long cachedCatalogAt;

    private TeamFightLoadouts() {
    }

    /**
     * Whether {@code item} may stand in {@code piece} of an armor set: an armor item of that slot, or for the headset
     * an item the headset slot takes. Air never fits.
     * {@code item} 能否放进护甲套的 {@code piece} 位置：对应槽位的护甲物品；耳机位置则为耳机槽接受的物品。空气永远不行。
     */
    public static boolean fits(ArmorPiece piece, Item item) {
        if (item == Items.AIR) {
            return false;
        }
        if (piece.slot() == null) {
            return HeadsetSlots.acceptsType(item.getClass());
        }
        return item instanceof ArmorItem armor && armor.getSlotType() == piece.slot();
    }

    /** Whether {@code stack} may stand in {@code piece}; an empty stack never fits. / {@code stack} 能否放进 {@code piece}；空物品堆永远不行。 */
    public static boolean fits(ArmorPiece piece, ItemStack stack) {
        return !stack.isEmpty() && fits(piece, stack.getItem());
    }

    /**
     * The catalog of the gun packs as this side sees them; {@link GunCatalog#EMPTY} without TACZ. Building it asks TACZ
     * about every gun and attachment pair, so one build is kept for {@link #CATALOG_LIFETIME_NANOS}: a client that
     * sends its loadout again and again costs a lookup, and reloaded gun packs are seen a few seconds later.
     * 本端所见枪包的目录；没有 TACZ 时为 {@link GunCatalog#EMPTY}。生成它需要就每一对枪与配件询问 TACZ，因此一次生成的结果会保留
     * {@link #CATALOG_LIFETIME_NANOS}：反复发送配装的客户端只花一次查找的代价，重新加载的枪包会在几秒后生效。
     */
    public static synchronized GunCatalog catalog() {
        if (!TaczGuns.isLoaded()) {
            return GunCatalog.EMPTY;
        }
        long now = System.nanoTime();
        if (cachedCatalog == null || now - cachedCatalogAt >= CATALOG_LIFETIME_NANOS) {
            cachedCatalog = buildCatalog();
            cachedCatalogAt = now;
        }
        return cachedCatalog;
    }

    private static GunCatalog buildCatalog() {
        List<GunCatalog.AttachmentEntry> attachments = new ArrayList<>();
        for (TaczGuns.Attachment attachment : TaczGuns.attachments()) {
            GunSlot slot = GunSlot.byName(attachment.slot());
            if (slot != null && !attachment.hidden() && !attachment.explosive()) {
                attachments.add(new GunCatalog.AttachmentEntry(attachment.id(), slot));
            }
        }
        List<GunCatalog.GunEntry> guns = new ArrayList<>();
        for (TaczGuns.Gun gun : TaczGuns.guns()) {
            String type = gun.type().toLowerCase(Locale.ROOT);
            if (gun.explosive() || LAUNCHER_TYPE.equals(type)) {
                continue;
            }
            List<Integer> fitting = new ArrayList<>();
            for (int index = 0; index < attachments.size(); index++) {
                if (TaczGuns.allows(gun.id(), attachments.get(index).id())) {
                    fitting.add(index);
                }
            }
            guns.add(new GunCatalog.GunEntry(gun.id(), type, gun.magazine(),
                    TeamFightRules.reserveFor(type, gun.magazine()), fitting));
        }
        return new GunCatalog(attachments, guns);
    }

    /**
     * What of {@code wish} is granted: a primary that is a catalog gun and no pistol, a secondary that is a catalog
     * pistol, each with only the attachments the catalog lists for it in that slot, and an armor set that exists (else
     * none). Gear needs no check beyond its mask, the one melee weapon and the numbers of static ropes and grenades,
     * all of which the record itself bounds.
     * {@code wish} 中被准许的部分：主武器须是目录中的非手枪枪械，副武器须是目录中的手枪，各自只保留目录为其该槽位列出的配件；护甲套须
     * 存在（否则不选）。道具除掩码、唯一的近战武器以及静力绳与手雷的数量外无需校验，而这些都由记录自身限制。
     */
    public static Loadout sanitize(Loadout wish, GunCatalog catalog, List<ArmorSet> armorSets) {
        return new Loadout(
                wish.primary().flatMap(gun -> sanitize(gun, catalog, false)),
                wish.secondary().flatMap(gun -> sanitize(gun, catalog, true)),
                wish.gear(),
                wish.staticRopes(),
                wish.grenades(),
                find(armorSets, wish.armorSet()) == null ? "" : wish.armorSet());
    }

    private static Optional<GunChoice> sanitize(GunChoice wish, GunCatalog catalog, boolean secondary) {
        GunCatalog.GunEntry gun = catalog.gun(wish.gunId());
        if (gun == null || gun.secondary() != secondary) {
            return Optional.empty();
        }
        Map<GunSlot, Identifier> attachments = new EnumMap<>(GunSlot.class);
        wish.attachments().forEach((slot, id) -> {
            if (catalog.allows(gun, slot, id)) {
                attachments.put(slot, id);
            }
        });
        return Optional.of(new GunChoice(gun.id(), attachments));
    }

    /**
     * The loadout a player starts with: the saved one, or for a player who never saved one the mode's default (an
     * M4A1 or else the first rifle or gun, a Glock 17 or else the first pistol, a knife, the first armor set).
     * Sanitized either way, so a gun or set that is gone is dropped.
     * 玩家开局使用的配装：已保存的配装；从未保存过的玩家则用模式默认配装（M4A1，否则第一把步枪或第一把枪；Glock 17，否则第一把手枪；
     * 一把刀；第一套护甲）。两种情况都会校正，已不存在的枪或护甲套会被去掉。
     */
    public static Loadout orDefault(@Nullable Loadout saved, GunCatalog catalog, List<ArmorSet> armorSets) {
        if (saved != null) {
            return sanitize(saved, catalog, armorSets);
        }
        return new Loadout(
                defaultGun(catalog, false),
                defaultGun(catalog, true),
                Loadout.EMPTY.gear(),
                armorSets.isEmpty() ? "" : armorSets.getFirst().name());
    }

    private static Optional<GunChoice> defaultGun(GunCatalog catalog, boolean secondary) {
        Identifier preferred = secondary ? DEFAULT_SECONDARY : DEFAULT_PRIMARY;
        GunCatalog.GunEntry pick = null;
        for (GunCatalog.GunEntry gun : catalog.guns()) {
            if (gun.secondary() != secondary) {
                continue;
            }
            if (gun.id().equals(preferred)) {
                return Optional.of(GunChoice.bare(gun.id()));
            }
            if (pick == null || (!secondary && !DEFAULT_PRIMARY_TYPE.equals(pick.type())
                    && DEFAULT_PRIMARY_TYPE.equals(gun.type()))) {
                pick = gun;
            }
        }
        return pick == null ? Optional.empty() : Optional.of(GunChoice.bare(pick.id()));
    }

    /** The set called {@code name}, or null. / 名为 {@code name} 的护甲套，没有则为 null。 */
    public static @Nullable ArmorSet find(List<ArmorSet> armorSets, String name) {
        if (name.isEmpty()) {
            return null;
        }
        for (ArmorSet set : armorSets) {
            if (set.name().equals(name)) {
                return set;
            }
        }
        return null;
    }

    /**
     * The armor sets an administrator stores out of what the editor sent: at most {@link ArmorSet#MAX_SETS}, a
     * nameless set or a second one of a name (ignoring case) dropped. Every piece is resolved on this side
     * ({@link ArmorSetEdit}): kept from the stored set the edit names, emptied, or copied from the slot of the
     * administrator's inventory that {@code inventory} answers for ({@link ArmorSetEdit#WORN_HEADSET} included). A
     * piece that does not {@link #fits} its place is left empty.
     * 从编辑界面发来的内容中得出管理员保存的护甲套：至多 {@link ArmorSet#MAX_SETS} 套，没有名称或名称重复（忽略大小写）的套被丢弃。
     * 每个部件都在本端解析（{@link ArmorSetEdit}）：沿用该编辑所指的已保存护甲套、清空，或从 {@code inventory} 给出的管理员背包栏位
     * （包括 {@link ArmorSetEdit#WORN_HEADSET}）复制。不 {@link #fits} 所在位置的部件留空。
     */
    public static List<ArmorSet> editSets(List<ArmorSet> stored, List<ArmorSetEdit> edits,
            IntFunction<ItemStack> inventory) {
        List<ArmorSet> kept = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ArmorSetEdit edit : edits) {
            if (kept.size() >= ArmorSet.MAX_SETS) {
                break;
            }
            ArmorSet set = ArmorSet.named(edit.name());
            if (set.name().isEmpty() || !names.add(set.name().toLowerCase(Locale.ROOT))) {
                continue;
            }
            @Nullable ArmorSet source = find(stored, edit.source());
            for (ArmorPiece piece : ArmorPiece.values()) {
                int slot = edit.slot(piece);
                ItemStack stack = slot == ArmorSetEdit.EMPTY ? ItemStack.EMPTY
                        : slot == ArmorSetEdit.KEEP ? (source == null ? ItemStack.EMPTY : source.piece(piece))
                        : inventory.apply(slot);
                if (stack != null && fits(piece, stack)) {
                    set = set.with(piece, stack);
                }
            }
            kept.add(set);
        }
        return kept;
    }
}
