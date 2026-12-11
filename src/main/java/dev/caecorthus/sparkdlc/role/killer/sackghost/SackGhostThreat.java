/*
 * Derived from StarRailExpress MaChenXuRoleData (updateThreat) at commit 0b90bbf (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.killer.sackghost;

import dev.caecorthus.sparkdlc.item.pistol.Pistols;
import dev.caecorthus.sparkdlc.role.civilian.apprentice.abilities.murdersense.MurderSenseAbility;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * The Sack Ghost's gun warning (StarRailExpress {@code updateThreat}): every 5 ticks of the role's clock the ghost
 * learns whether an enemy within 15 blocks carries a gun (level 1) or holds one (level 2). While its realm is open and
 * its body lies somewhere, the warning is about the body, which is what a gun can reach then. A role power: it reads
 * the ghost's enemies ({@link SackGhostTargets#roleEnemy}) and only looks at what they carry; no item is touched.
 * 布袋鬼的枪械警示（StarRailExpress 的 {@code updateThreat}）：职业时钟每 5 刻，布袋鬼得知 15 格内是否有敌人携带枪（1 级）或手持枪
 * （2 级）。里世界开启且本体躺在某处时，警示针对本体——那时枪能打到的是本体。这是职业能力：它读取布袋鬼的敌人
 * （{@link SackGhostTargets#roleEnemy}），只查看他们携带的东西，不改动任何物品。
 */
public final class SackGhostThreat {
    /**
     * The entries of {@link MurderSenseAbility#DANGEROUS_ITEM_IDS} that are no gun: blades, clubs, thrown things and
     * poisons. Every other entry of that set is a firearm outside the two gun tags (the AXMC, the M1903A4, the M16A4),
     * so a rifle added there later warns the ghost without a change here. A game test pins the split, so a new entry
     * of that set is sorted deliberately.
     * {@link MurderSenseAbility#DANGEROUS_ITEM_IDS} 中不是枪的条目：刀剑、棍棒、投掷物与毒物。该集合的其余条目都是两个枪械标签之外
     * 的枪（AXMC、M1903A4、M16A4），因此日后加入那里的步枪无需改动此处就会向布袋鬼示警。游戏测试固定了这一划分，使该集合的新条目
     * 必须被有意归类。
     */
    private static final Set<Identifier> DANGEROUS_BUT_NO_GUN = Set.of(
            Identifier.of("wathe", "knife"),
            Identifier.of("wathe", "bat"),
            Identifier.of("wathe", "grenade"),
            Identifier.of("wathe", "poison_vial"),
            Identifier.of("wathe", "scorpion"),
            Identifier.of("noellesroles", "poison_needle"),
            Identifier.of("noellesroles", "poison_gas_bomb"),
            Identifier.of("noellesroles", "throwing_axe"),
            Identifier.of("sparkdlc", "ceremonial_sword"),
            Identifier.of("sparkdlc", "fire_poker")
    );

    private SackGhostThreat() {
    }

    /**
     * Whether a stack is a gun for the warning: Wathe's {@code wathe:guns} tag, the {@code sparkdlc:pistols} tag, or a
     * firearm outside both that the Murder Sense list names ({@link MurderSenseAbility#DANGEROUS_ITEM_IDS} without its
     * melee, thrown and poison entries). Reads the item alone, so both sides agree.
     * 物品堆在警示中是否算枪：Wathe 的 {@code wathe:guns} 标签、{@code sparkdlc:pistols} 标签，或两者之外、被杀意感知清单点名的枪
     * （{@link MurderSenseAbility#DANGEROUS_ITEM_IDS} 去掉其中的近战、投掷与毒物条目）。只读取物品本身，因此两端一致。
     */
    public static boolean isGun(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        if (stack.isIn(WatheItemTags.GUNS) || Pistols.isPistol(stack)) {
            return true;
        }
        Identifier id = Registries.ITEM.getId(stack.getItem());
        return MurderSenseAbility.DANGEROUS_ITEM_IDS.contains(id) && !DANGEROUS_BUT_NO_GUN.contains(id);
    }

    /** A gun in the main hand or the offhand. / 主手或副手拿着枪。 */
    public static boolean holdsGun(ServerPlayerEntity player) {
        return isGun(player.getMainHandStack()) || isGun(player.getOffHandStack());
    }

    /**
     * A gun anywhere on the player: held, on the cursor, or in any inventory slot (armour and offhand included).
     * 玩家身上任何位置有枪：手持、鼠标上，或任一物品栏位（含护甲与副手）。
     */
    public static boolean carriesGun(ServerPlayerEntity player) {
        if (holdsGun(player) || isGun(player.currentScreenHandler.getCursorStack())) {
            return true;
        }
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (isGun(inventory.getStack(slot))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Where the warning is measured from: the lying body while the ghost's realm is open and a body is recorded, else
     * the ghost itself. Null answers "the ghost". / 警示的测量中心：里世界开启且记录了本体时为躺着的本体，否则为布袋鬼自己。
     * 返回 null 即“布袋鬼自己”。
     */
    static @Nullable Vec3d bodyCentre(ServerPlayerEntity ghost, SackGhostComponent state) {
        return SackGhostRealmService.isOpen(ghost) ? state.bodyOrigin() : null;
    }

    /**
     * Measures the threat now and writes it to the ghost's component (synced when it changed): the highest level any
     * enemy within 15 blocks of the centre gives, 2 for a held gun, 1 for a carried one. Called by the role's ticker.
     * 立即测量威胁并写入布袋鬼的组件（变化时同步）：中心 15 格内各敌人给出的最高等级，手持枪为 2，携带枪为 1。由职业计时器调用。
     */
    static void update(ServerPlayerEntity ghost, SackGhostComponent state, GameWorldComponent game) {
        Vec3d body = bodyCentre(ghost, state);
        Vec3d centre = body == null ? ghost.getPos() : body;
        int threat = SackGhostRules.THREAT_NONE;
        for (ServerPlayerEntity target : ghost.getServerWorld().getPlayers()) {
            double distanceSquared = target.getPos().squaredDistanceTo(centre);
            if (distanceSquared > SackGhostRules.THREAT_RANGE * SackGhostRules.THREAT_RANGE
                    || !SackGhostTargets.roleEnemy(ghost, target, game)) {
                continue;
            }
            boolean held = holdsGun(target);
            threat = Math.max(threat, SackGhostRules.gunThreat(true, distanceSquared, held || carriesGun(target), held));
            if (threat == SackGhostRules.THREAT_HELD) {
                break;
            }
        }
        state.setThreat(threat, body != null);
    }
}
