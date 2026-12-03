package dev.caecorthus.sparkdlc.role.civilian.savior;

import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.stream.IntStream;

/**
 * Numbers shared by the Savior's pistol and lightsaber. The pistol copies Wathe's revolver (30-block client pick,
 * 65-block server tolerance, 10 s cooldown, one lethal shot). The lightsaber copies Wathe's bat attributes.
 * 救世主手枪与光剑共用的数值。手枪复制 Wathe 左轮（客户端 30 格选靶、服务端 65 格容差、10 秒冷却、一击必杀）；
 * 光剑复制 Wathe 球棒的属性。
 */
public final class SaviorRules {
    public static final Identifier ROLE_ID = SparkDLC.id("savior");
    /** Wathe's native Vigilante, the role its gun receiver asks about. / Wathe 原生义警，其枪械接收器询问的职业。 */
    public static final Identifier VIGILANTE_ID = Identifier.of("wathe", "vigilante");
    /** Minecraft {@code §b} aqua, the role color requested by the owner. / 所有者指定的 {@code §b} 青色。 */
    public static final int ROLE_COLOR = 0x55FFFF;
    public static final Identifier PISTOL_ID = SparkDLC.id("savior_pistol");
    public static final Identifier LIGHTSABER_ID = SparkDLC.id("savior_lightsaber");

    /** Round-start weapon cooldowns: pistol 60 s, lightsaber 45 s. / 开局武器冷却：手枪 60 秒、光剑 45 秒。 */
    public static final int PISTOL_START_COOLDOWN_TICKS = 60 * 20;
    public static final int LIGHTSABER_START_COOLDOWN_TICKS = 45 * 20;
    /** Lightsaber kill cooldown: 30 s. The pistol always returns to its 10 s cooldown, kill or miss. / 光剑击杀冷却 30 秒；手枪命中与否都只回 10 秒。 */
    public static final int LIGHTSABER_KILL_COOLDOWN_TICKS = 30 * 20;
    /**
     * A fully charged lightsaber hit on the body-health pool, vanilla points (owner's damage sheet, 2026-11-30:
     * {@code savior_lightsaber.hit = 100}, 1000 body points, more than the whole pool): the lightsaber's attack-damage
     * attribute, read from the stack ({@code health.MeleeAttackDamage}). / 部位血量池上满蓄力光剑的一击，原版点数（所有者
     * 伤害表，2026-11-30：{@code savior_lightsaber.hit = 100}，即 1000 部位点，超过整个血量池）：即光剑的攻击伤害属性，从物品堆
     * 读取（{@code health.MeleeAttackDamage}）。
     */
    public static final float LIGHTSABER_HIT_DAMAGE = 100.0F;
    /**
     * The shield layers a lightsaber hit pierces on the body-health pool: its kill settles up to ten times
     * ({@link #settleKill}), each settlement able to spend one layer, so the hit pierces nine and a tenth takes it
     * whole (owner 2026-11-30: extra settlements become extra layers pierced, not extra damage).
     * 部位血量池上光剑一击击穿的护盾层数：其击杀最多结算十次（{@link #settleKill}），每次结算可消耗一层，因此这一击击穿九层，
     * 第十层把它整个接下（所有者 2026-11-30：多出的结算变为多击穿的护盾层，而不是多出的伤害）。
     */
    public static final int LIGHTSABER_PIERCE_LAYERS = 9;

    /** Wathe revolver cooldown: 0 min 10 s. / Wathe 左轮冷却：0 分 10 秒。 */
    public static final int PISTOL_COOLDOWN_TICKS = 200;
    /** Wathe revolver client pick distance. / Wathe 左轮客户端选靶距离。 */
    public static final double PISTOL_CLIENT_RANGE = 30.0D;
    /** Wathe revolver server tolerance (a laggy client may report farther). / Wathe 左轮服务端容差（延迟客户端可报更远）。 */
    public static final double PISTOL_SERVER_TOLERANCE = 65.0D;
    /** Wathe revolver local recoil after vanilla captured the aim. / 原版记录瞄准方向后施加的本地后坐。 */
    public static final float PISTOL_RECOIL_PITCH = 4.0F;
    /** Wathe's innocent-shooting punishment is scheduled four ticks later. / Wathe 误杀惩罚延迟四刻执行。 */
    public static final int PUNISH_DELAY_TICKS = 4;
    /**
     * Health mode (owner's damage sheet, 2026-11-30, {@code savior_pistol.shot}): a pistol shot is 100 vanilla points
     * (1000 body points, more than the whole pool) on the part it strikes, through the armour over it.
     * 血量模式（所有者伤害表，2026-11-30，{@code savior_pistol.shot}）：手枪一枪对其击中的部位造成 100 点原版伤害（1000 点部位
     * 伤害，超过整个血量池），经过该部位的护甲。
     */
    public static final float PISTOL_SHOT_DAMAGE = 100.0F;
    /**
     * Health mode (owner 2026-11-30): the shield layers a pistol hit breaks through, the nine settlements of
     * {@link #settleKill} after the first. / 血量模式（所有者 2026-11-30）：手枪一击可击穿的护盾层数，即 {@link #settleKill}
     * 首次之后的九次结算。
     */
    public static final int PISTOL_SHIELD_LAYERS_PIERCED = 9;
    /**
     * Player-inventory indices of the two main rows Wathe's LimitedInventoryScreen locks (only client-side; this mod's
     * LimitedInventoryRows reopens 27–35). The hidden revolver lives at 9 ({@code SaviorLoadoutService}).
     * Wathe LimitedInventoryScreen 锁定的两行主背包索引（仅客户端锁定；本模组的 LimitedInventoryRows 重新开放 27–35）。
     * 隐藏左轮位于 9 号（{@code SaviorLoadoutService}）。
     */
    public static final int HIDDEN_REVOLVER_SLOT = 9;
    public static final int LOCKED_MAIN_FIRST_SLOT = 9;
    public static final int LOCKED_MAIN_LAST_SLOT = 26;
    /** Server melee reach for client-picked non-player targets: vanilla 3 + 1. / 客户端选中非玩家目标时的服务端近战距离：原版 3 + 1。 */
    public static final double LIGHTSABER_MELEE_REACH = 4.0D;

    /** Must equal the {@code sounds.json} keys: dotted paths, not underscores. / 必须与 {@code sounds.json} 的键一致：点路径，不是下划线。 */
    public static final Identifier PISTOL_SHOOT_SOUND_ID = SparkDLC.id("item.savior_pistol.shoot");
    public static final Identifier PISTOL_CLICK_SOUND_ID = SparkDLC.id("item.savior_pistol.click");
    public static final Identifier LIGHTSABER_HIT_SOUND_ID = SparkDLC.id("item.savior_lightsaber.hit");
    /**
     * The weapons' own kill reasons. They are terminal for the role rules that ask {@link #isTerminalKill}, but are
     * never registered as trait terminal death reasons ({@code SparkTraitsApi.registerTerminalDeathReason}): trait
     * protections (Last Escape, Last Stand, Depression, Stands Firm) still apply to them.
     * 两把武器自己的击杀死因。对查询 {@link #isTerminalKill} 的职业规则而言它们算终结，但从不登记为词条终结死因
     * （{@code SparkTraitsApi.registerTerminalDeathReason}）：词条保护（绝处逢生、背水一战、抑郁、立场坚定）对其照常生效。
     */
    public static final Identifier PISTOL_DEATH_REASON = SparkDLC.id("savior_pistol_kill");
    public static final Identifier LIGHTSABER_DEATH_REASON = SparkDLC.id("lightsaber_kill");
    public static final Identifier LIGHTSABER_IGNITE_SOUND_ID = SparkDLC.id("item.savior_lightsaber.ignite");
    public static final Identifier LIGHTSABER_HUM_SOUND_ID = SparkDLC.id("item.savior_lightsaber.hum");
    public static final Identifier LIGHTSABER_SWING_SOUND_ID = SparkDLC.id("item.savior_lightsaber.swing");
    public static final Identifier GUNSHOT_PARTICLE_ID = SparkDLC.id("gunshot");

    /** G-skill initial and per-use cooldown: 60 s (the owner's unspecified x, kept in one place). / G 技能开局与使用后冷却 60 秒。 */
    public static final int DOMAIN_INITIAL_COOLDOWN_TICKS = 60 * 20;
    public static final int DOMAIN_COOLDOWN_TICKS = 60 * 20;
    /** The domain expands around the Savior for 10 s. / 领域以救世主为中心持续 10 秒。 */
    public static final int DOMAIN_DURATION_TICKS = 10 * 20;
    public static final double DOMAIN_RADIUS = 15.0D;
    public static final double DOMAIN_RADIUS_SQUARED = DOMAIN_RADIUS * DOMAIN_RADIUS;
    /** Effects are refreshed every tick with a short tail so leaving the domain drops them promptly. / 每刻刷新并留短尾，离开领域后效果迅速消失。 */
    public static final int DOMAIN_EFFECT_REFRESH_TICKS = 20;
    /** Domain members without the Savior's role color are outlined in pure white. / 领域中非救世主的玩家使用纯白描边。 */
    public static final int DOMAIN_WHITE_HIGHLIGHT = 0xFFFFFF;

    private SaviorRules() {
    }

    public static boolean isSavior(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * True only when Wathe's gun path asks about the native Vigilante and the shooter is a Savior, so the police gun
     * exemptions (10 s revolver cooldown, no mood loss per gun kill) apply without changing any other role's answer.
     * 仅当 Wathe 枪械路径询问原生义警且射手是救世主时为真，从而获得警用枪械豁免（左轮冷却 10 秒、枪杀不扣理智）而不改变
     * 其他职业的结果。
     */
    public static boolean countsAsNativeVigilanteForGun(@Nullable Role queried, @Nullable Role actual) {
        return queried != null && VIGILANTE_ID.equals(queried.identifier()) && isSavior(actual);
    }

    /**
     * Any holder (owner, 2026-11-09: "武器给谁都可以用", the AXMC precedent): while a Wathe game is running, the pistol
     * and the lightsaber work for any living round participant who holds them; off-match anyone may use them (creative
     * testing). They still vanish when their holder dies or leaves a live round ({@code SaviorLoadoutService}), so a
     * corpse never hands them on.
     * 任何持有者（所有者 2026-11-09：“武器给谁都可以用”，与 AXMC 先例一致）：Wathe 对局进行中，手枪与光剑对持有它们的任何存活
     * 参与者生效；对局外任何人都可使用（创造模式测试）。持有者死亡或在进行中的对局里断线时它们仍随之消失
     * （{@code SaviorLoadoutService}），因此尸体永远不会把它们传下去。
     */
    public static boolean mayUseWeapons(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return !game.isRunning() || GameFunctions.isPlayerPlayingAndAlive(player);
    }

    /**
     * Server, before any sound or consequence: {@code SparkFactionApi.canAffectPlayer} must allow both the weapon's
     * action and the kill's own death reason, because the faction core's {@code killPlayer} HEAD veto judges the kill
     * by that reason; checking both keeps the punishment from firing for a kill that would then be vetoed.
     * 服务端，在任何音效或后果之前：{@code SparkFactionApi.canAffectPlayer} 必须同时放行武器动作与击杀自身的死因，因为阵营核心的
     * {@code killPlayer} HEAD 否决按该死因判定；两者都查，避免惩罚已触发而击杀随后被否决。
     */
    public static boolean mayAffect(ServerPlayerEntity actor, ServerPlayerEntity target, Identifier action,
                                    Identifier deathReason, GameWorldComponent game) {
        return SparkFactionApi.canAffectPlayer(actor, target, action, game)
                && (action.equals(deathReason) || SparkFactionApi.canAffectPlayer(actor, target, deathReason, game));
    }

    /**
     * Effective good alignment, the same rule Knight/Recruit use: the Impostor trait is excluded and Conscience is
     * included. The Savior's innocent-shooting punishment must use this instead of the raw role flag.
     * 有效好人阵营，与骑士/新兵同口径：排除内鬼、包含善良杀手。救世主的误杀惩罚必须用它，而不是原始职业标记。
     */
    public static boolean isGoodPlayer(@Nullable PlayerEntity player, GameWorldComponent game) {
        return player != null && game != null
                && FactionIds.CIVILIAN.equals(SparkFactionApi.resolveEffectiveFaction(player, game));
    }

    /**
     * True for the two Savior weapon reasons. "Terminal" here is local to the role rules that ask this method: the
     * Saint, the NoellesRoles shields, the Charon pardon and the Hiro return treat these kills as unstoppable. Trait
     * protections are not part of it (see {@link #PISTOL_DEATH_REASON}).
     * 救世主两把武器的死因。这里的“终结”仅限查询本方法的职业规则：圣徒、NoellesRoles 护盾、卡戎宽恕与希罗回归视其为不可阻挡。
     * 词条保护不在此列（见 {@link #PISTOL_DEATH_REASON}）。
     *
     * <p>It reads the attack's own reason, never a death cause ({@code attack.api.DeathCause}): every caller answers an
     * attack before it lands, and the kill of a bleed-out is no attack (owner ruling 1, 2026-12-03), so no caller
     * ever has to tell a Savior wound's bleed-out from another.
     * 它读取攻击自身的死因，而非解析后的死因（{@code attack.api.DeathCause}）：每个调用方都在攻击落下之前作答，而流血致死的击杀
     * 不是攻击（所有者裁决 1，2026-12-03），因此没有调用方需要把救世主伤口的流血致死与其他流血致死区分开。</p>
     */
    public static boolean isTerminalKill(@Nullable Identifier deathReason) {
        return PISTOL_DEATH_REASON.equals(deathReason) || LIGHTSABER_DEATH_REASON.equals(deathReason);
    }

    /**
     * The delayed innocent-kill punishment applies to any holder who is still alive in the round: a shooter who died or
     * left it in the four ticks keeps everything (the death already took the weapons).
     * 延迟的误杀惩罚作用于仍在对局中存活的任何持有者：四刻内已死亡或离开对局的射手不受影响（死亡已收走武器）。
     */
    static boolean isPunishable(ServerPlayerEntity shooter) {
        return GameFunctions.isPlayerPlayingAndAlive(shooter);
    }

    /** Removes one stack of {@code item} from the inventory; false when none was found. / 移除一件该物品；未找到时返回 false。 */
    static boolean takeOne(PlayerInventory inventory, Item item) {
        for (int slot = 0; slot < inventory.size(); slot++) {
            if (inventory.getStack(slot).isOf(item)) {
                inventory.removeStack(slot, 1);
                return true;
            }
        }
        return false;
    }

    /**
     * Owner decision 2026-11-16 (PR #234): the punishment no longer drops a gun. The Savior's planted revolver (slot
     * {@link #HIDDEN_REVOLVER_SLOT} first, then any other slot) moves into the selected hotbar slot, so the punished
     * Savior goes on with a plain Wathe revolver. A stack still held in that slot moves to the first free slot the
     * player can reach ({@link #displacedHandOrder}); only when none is free does it take the revolver's old slot, so
     * nothing is deleted or dropped. No revolver is created: a Savior who carries none (it was already handed over and
     * lost) gets nothing, which keeps one revolver per Savior. The revolver inherits the cooldown still running on the
     * confiscated weapon {@code used} ({@link SaviorCooldowns#carryOver}), so the punishment never brings the next
     * shot forward. Only the Savior has a planted revolver: for any other holder the confiscated Savior weapon is the
     * whole loss and their own guns stay (USEC any-holder precedent).
     * 所有者 2026-11-16 决定（PR #234）：惩罚不再掉落枪支。救世主的预置左轮（先查 {@link #HIDDEN_REVOLVER_SLOT} 号槽，再查
     * 其他槽）移到当前选中的快捷栏槽，被惩罚的救世主改用普通的 Wathe 左轮。该槽里原有的物品移到玩家够得着的第一个空槽
     * （{@link #displacedHandOrder}）；没有空槽时才放进左轮原来的槽位，因此不会删除或掉落任何物品。不会新建左轮：身上没有
     * 左轮的救世主（那把已经交出并丢失）什么也得不到，保持每名救世主只有一把左轮。左轮继承被没收武器 {@code used} 上仍在运行的
     * 冷却（{@link SaviorCooldowns#carryOver}），因此惩罚不会让下一枪提前。只有救世主身上有预置左轮：其他持有者只损失被没收的
     * 救世主武器，自己的枪保持不动（USEC 任何持有者先例）。
     */
    static void swapInRevolver(ServerPlayerEntity shooter, Item used) {
        if (!isSavior(GameWorldComponent.KEY.get(shooter.getWorld()).getRole(shooter))) {
            return;
        }
        PlayerInventory inventory = shooter.getInventory();
        if (inventory.contains(stack -> stack.isOf(WatheItems.REVOLVER))) {
            SaviorCooldowns.carryOver(shooter, used, WatheItems.REVOLVER);
        }
        int selected = inventory.selectedSlot;
        ItemStack hand = inventory.getStack(selected);
        if (hand.isOf(WatheItems.REVOLVER)) {
            return;
        }
        int from = inventory.getStack(HIDDEN_REVOLVER_SLOT).isOf(WatheItems.REVOLVER) ? HIDDEN_REVOLVER_SLOT : -1;
        for (int index = 0; from < 0 && index < inventory.size(); index++) {
            if (inventory.getStack(index).isOf(WatheItems.REVOLVER)) {
                from = index;
            }
        }
        if (from < 0) {
            return;
        }
        ItemStack revolver = inventory.getStack(from);
        int free = hand.isEmpty() ? -1 : SaviorLoadoutService.firstEmpty(displacedHandOrder(selected),
                index -> inventory.getStack(index).isEmpty());
        inventory.setStack(from, ItemStack.EMPTY);
        if (!hand.isEmpty()) {
            inventory.setStack(free >= 0 ? free : from, hand);
        }
        inventory.setStack(selected, revolver);
        inventory.markDirty();
    }

    /**
     * Pure: where the stack pushed out of the hand may go, in order: the other hotbar slots, then the second visible
     * row 27–35 (the limited inventory, {@code LimitedInventoryRows}). Never rows 9–26, which Wathe's
     * LimitedInventoryScreen locks: a key or tool parked there could not be taken back.
     * 纯函数：被挤出手的物品可去的槽位，按顺序：其余快捷栏槽，再到第二可见行 27–35（受限物品栏，
     * {@code LimitedInventoryRows}）。绝不放进 Wathe LimitedInventoryScreen 锁住的 9–26 行：钥匙或工具放进去就再也拿不回来。
     */
    static int[] displacedHandOrder(int selected) {
        return IntStream.concat(
                IntStream.range(0, PlayerInventory.getHotbarSize()).filter(index -> index != selected),
                IntStream.range(LOCKED_MAIN_LAST_SLOT + 1, PlayerInventory.MAIN_SIZE)).toArray();
    }

    /**
     * Settles the hit up to ten times, stopping as soon as the victim is no longer playing and alive. Each settlement
     * can spend one shield layer, so stacked protections are not missed by a single kill attempt.
     * 最多结算 10 次，目标一旦不再存活立即停止。每次结算可消耗一层护盾，避免单次尝试漏掉多层保护。
     */
    public static void settleKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        for (int attempt = 0; attempt < 10 && GameFunctions.isPlayerPlayingAndAlive(victim); attempt++) {
            GameFunctions.killPlayer(victim, true, killer, deathReason);
        }
    }
}
