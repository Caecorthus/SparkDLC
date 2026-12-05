package dev.caecorthus.sparkdlc.item.noose;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Every number and every pure decision of the Noose ({@code sparkdlc:noose}, 套绳; 二阶堂希罗's shop item, owner spec
 * 2026-12-04). It is hung under a block (its DOWN face). A player who walks under it, other than the killer faction and
 * the Undercover, is caught: the rope drops, lifts the victim into the air and holds it there, muted and unable to
 * act, for {@link #STRANGLE_TICKS}, then the victim dies of {@code sparkdlc:strangled} credited to the placer, passing
 * shields like the Rope. With the body-health mode on, the head loses {@link #HEALTH_DAMAGE_POINTS} every
 * {@link #HEALTH_DAMAGE_INTERVAL_TICKS} from {@link #HEALTH_DAMAGE_START_TICKS} on. Any living player who holds
 * right-click on the victim for {@link #RESCUE_TICKS} frees it; the strangle clock (and the head damage) stands still
 * while the rescue runs. A noose catches once; a victim it strangled stays hanging in it as a corpse (owner 2026-12-05),
 * otherwise it is gone. It breaks like the Seeker's car (one accepted hit of any weapon) while no living player hangs
 * from it. No Minecraft state is read here, so every rule is unit-testable.
 * 套绳（{@code sparkdlc:noose}，二阶堂希罗的商店道具，所有者规格 2026-12-04）的全部数值与纯判定。它挂在方块底面（DOWN 面）。
 * 除杀手阵营与卧底外，从它下方经过的玩家会被套住：绳子落下，把受害者吊到半空并固定，期间无法说话、无法行动，
 * {@link #STRANGLE_TICKS} 后以 {@code sparkdlc:strangled} 死亡，击杀记在放置者名下，与绳索一样无视护盾。开启血量系统时，从
 * {@link #HEALTH_DAMAGE_START_TICKS} 起每 {@link #HEALTH_DAMAGE_INTERVAL_TICKS} 对头部造成 {@link #HEALTH_DAMAGE_POINTS} 点伤害。
 * 任何存活玩家对受害者持续右键 {@link #RESCUE_TICKS} 即可将其救下；解救进行期间勒杀计时（及头部伤害）暂停。套绳只触发一次；
 * 被它勒死的受害者以尸体的形式继续挂在绳上（所有者 2026-12-05），其他情况下套绳消失。没有活人被吊着时，它与搜寻者小车一样可被
 * 打坏（任何武器的一次有效命中）。本类不读取任何 Minecraft 状态，因此每条规则都可单元测试。
 */
public final class NooseRules {
    public static final Identifier ITEM_ID = SparkDLC.id("noose");
    public static final Identifier ENTITY_ID = SparkDLC.id("noose");
    /** The thrown noose in flight. / 飞行中的投掷套绳。 */
    public static final Identifier PROJECTILE_ENTITY_ID = SparkDLC.id("noose_projectile");
    /** Affect-action id asked of SparkFactionAPI when the noose catches a player. / 套住玩家时向阵营 API 询问的动作 id。 */
    public static final Identifier CATCH_ACTION_ID = SparkDLC.id("noose_catch");
    /** Replay global events. / 回放全局事件。 */
    public static final Identifier REPLAY_CAUGHT_EVENT = SparkDLC.id("noose_caught");
    public static final Identifier REPLAY_RESCUED_EVENT = SparkDLC.id("noose_rescued");
    public static final Identifier REPLAY_BROKEN_EVENT = SparkDLC.id("noose_broken");

    public static final int PRICE = 25;
    /** Nooses one placer may have hanging at once. / 同一放置者同时挂在场上的套绳上限。 */
    public static final int MAX_ACTIVE_PER_OWNER = 2;

    // ---- Entity geometry (the entity is the knot under the block) / 实体几何（实体是方块下方的绳结） ----
    /** Hit box edge; the entity's top face touches the block's underside. / 命中箱边长；实体顶面贴住方块底面。 */
    public static final float BOX_SIZE = 0.3F;
    /** Aiming margin for ray weapons (the Seeker camera's). / 射线武器的瞄准余量（与搜寻者摄像头相同）。 */
    public static final double TARGETING_MARGIN = 0.15D;
    /** Idle rope length from the block's underside to the top of the loop. / 空闲时从方块底面到绳圈顶部的绳长。 */
    public static final double IDLE_ROPE_LENGTH = 0.9D;
    /** Radius of the drawn loop. / 绘制的绳圈半径。 */
    public static final double LOOP_RADIUS = 0.2D;

    // ---- Placement / 放置 ----
    public static final double PLACE_REACH = 4.5D;
    /**
     * Free height under the block: room for a standing player (owner fix 2026-12-04: train cars are about two blocks
     * high, and anyone who can walk under a noose can be hanged by it; {@link #hangFeetY} lifts as far as the room
     * allows).
     * 方块下方的净空高度：容得下一名站立的玩家（所有者修正 2026-12-04：列车车厢约两格高，能从套绳下走过的人就能被它吊起；
     * {@link #hangFeetY} 在空间允许的范围内提起）。
     */
    public static final double MIN_CLEARANCE = 1.8D;
    /** Closest another noose may hang (centre to centre). / 与另一套绳的最小间距（中心到中心）。 */
    public static final double MIN_SPACING = 1.5D;

    // ---- Throw (owner 2026-12-04) / 投掷（所有者 2026-12-04） ----
    /** Launch speed of a thrown noose (a snowball's 1.5 is a little faster). / 投掷速度（雪球为 1.5，略快）。 */
    public static final float THROW_SPEED = 1.2F;
    /** Spread of a throw (vanilla's snowball divergence). / 投掷散布（原版雪球的散布）。 */
    public static final float THROW_DIVERGENCE = 1.0F;
    /** Item cooldown after a throw, so nooses cannot be sprayed. / 投掷后的物品冷却，防止连续乱扔。 */
    public static final int THROW_COOLDOWN_TICKS = 10;
    /** A throw still flying after this long falls to the ground as an item. / 飞行超过这么久的投掷套绳作为物品掉落。 */
    public static final int MAX_FLIGHT_TICKS = 100;
    /** How far outside the struck face a dropped noose appears. / 掉落的套绳出现在被撞面外侧的距离。 */
    public static final double DROP_FACE_OFFSET = 0.15D;

    // ---- Trigger / 触发 ----
    /** Half-width of the column under the noose that catches a player. / 套绳下方触发柱的半宽。 */
    public static final double TRIGGER_HALF_WIDTH = 0.35D;
    /** Depth of that column below the block's underside. / 触发柱从方块底面向下的深度。 */
    public static final double TRIGGER_DEPTH = 3.5D;

    // ---- Hanging / 吊起 ----
    /** How far the victim is lifted at most. / 受害者最多被提起的高度。 */
    public static final double LIFT_HEIGHT = 1.0D;
    /** Ticks the lift takes. / 提起过程的 tick 数。 */
    public static final int LIFT_TICKS = 10;
    /** The victim's feet stay at least this far under the block's underside. / 受害者脚底至少位于方块底面下方这么远。 */
    public static final double HEAD_CLEARANCE = 1.85D;

    // ---- Strangling / 勒杀 ----
    public static final int STRANGLE_TICKS = 15 * 20;
    public static final int HEALTH_DAMAGE_START_TICKS = 5 * 20;
    public static final int HEALTH_DAMAGE_INTERVAL_TICKS = 20;
    public static final int HEALTH_DAMAGE_POINTS = 3;

    // ---- Rescue / 解救 ----
    public static final int RESCUE_TICKS = 7 * 20;
    /**
     * A rescue ends when no press came for this long. Vanilla repeats an entity use every 4 ticks while the key is
     * held and the crosshair stays on the target, so letting go, looking away and walking away all end it (the
     * Hunter trap dismantle's timeout).
     * 超过这么久没有新的按压，解救即中断。原版在按住按键且准星停在目标上时每 4 tick 重复一次实体使用，因此松开、移开视线或走开都会
     * 中断（与猎人陷阱拆除的超时相同）。
     */
    public static final int RESCUE_PRESS_TIMEOUT_TICKS = 12;

    /** Furthest a rescuer's eye may be from the victim's body box. / 解救者眼睛与受害者身体箱体的最远距离。 */
    public static final double RESCUE_REACH = 4.5D;
    /**
     * Each accepted rescue press floors the rescuer's carried items for this long, so they stay locked exactly while
     * the channel can still be continued (the Hunter trap dismantle's press timeout + 1).
     * 每次有效的解救按压把解救者携带的物品冷却抬到至少这么久，使其恰好在解救仍可继续期间保持锁定（猎人陷阱拆除的按压超时 + 1）。
     */
    public static final int RESCUE_HELD_ITEM_COOLDOWN_TICKS = RESCUE_PRESS_TIMEOUT_TICKS + 1;

    // ---- Sounds and upkeep / 音效与维护 ----
    /** A choke is heard this often while a victim hangs. / 受害者被吊期间每隔这么久发出一次窒息声。 */
    public static final int CHOKE_INTERVAL_TICKS = 20;
    /** Fixed range of the noose's sounds (the Rope's choke range). / 套绳音效的固定传播距离（与绳索窒息声相同）。 */
    public static final float SOUND_RANGE = 8.0F;
    /** How often a hanging noose checks the block it hangs from. / 套绳检查所挂方块的间隔。 */
    public static final int SUPPORT_CHECK_INTERVAL_TICKS = 10;
    /**
     * Half size of the probe at the top of the knot that the block it hangs from must still reach (owner 2026-12-05,
     * the static rope's rule: whatever block was struck holds it, as long as that block is still there).
     * 绳结顶部探测盒的半边长，所挂方块必须仍然触及该探测盒（所有者 2026-12-05，沿用包芯静力绳的规则：被撞到的任何方块都能挂住，
     * 只要该方块还在）。
     */
    public static final double SUPPORT_PROBE = 0.02D;

    /** Render distance of the noose and its outline, squared (the Seeker devices' 64). / 渲染距离平方（64 格）。 */
    public static final double RENDER_DISTANCE_SQUARED = 64.0D * 64.0D;

    private NooseRules() {
    }

    /**
     * Who walks under a noose unharmed: the effective killer faction (the Impostor trait included) and the Undercover,
     * whom killers see as a teammate. An unknown faction fails closed, as spared, like the Mini Wither's killer team:
     * a trap never kills on a guess.
     * 谁能从套绳下安然走过：有效阵营为杀手（含内鬼词条）以及被杀手视作队友的卧底。阵营未知时按豁免处理（失败关闭），与小凋灵的杀手队伍
     * 一致：陷阱绝不凭猜测杀人。
     */
    public static boolean isSpared(@Nullable Identifier effectiveFaction, boolean undercover) {
        return undercover || effectiveFaction == null || FactionIds.KILLER.equals(effectiveFaction);
    }

    /** Height of the entity's feet for a noose hung under the block at {@code blockY}. / 挂在该方块下方的套绳实体脚底高度。 */
    public static double entityY(int blockY) {
        return blockY - (double) BOX_SIZE;
    }

    /** Squared distance from a point to a box (0 inside). / 点到箱体的距离平方（在内部为 0）。 */
    public static double distanceSquaredToBox(double x, double y, double z, double minX, double minY, double minZ,
                                              double maxX, double maxY, double maxZ) {
        double dx = Math.max(Math.max(minX - x, 0.0D), x - maxX);
        double dy = Math.max(Math.max(minY - y, 0.0D), y - maxY);
        double dz = Math.max(Math.max(minZ - z, 0.0D), z - maxZ);
        return dx * dx + dy * dy + dz * dz;
    }

    /** Whether a choke sound is due on this strangle tick. / 本勒杀 tick 是否发出窒息声。 */
    public static boolean chokeDue(int hangTicks) {
        return hangTicks > 0 && hangTicks % CHOKE_INTERVAL_TICKS == 0;
    }

    /**
     * Feet height of a hanged victim: lifted by {@link #LIFT_HEIGHT} from where it stood, but never so high that the
     * head enters the block the noose hangs from, and never below where it stood (under a ceiling barely a player
     * high the victim is held where it stands).
     * 被吊受害者的脚底高度：从原站立高度提起 {@link #LIFT_HEIGHT}，但不会高到让头部进入套绳所挂的方块，也不会低于原站立高度
     * （天花板仅一人高时，受害者在原地被吊住）。
     */
    public static double hangFeetY(double startFeetY, double ropeTopY) {
        return Math.max(startFeetY, Math.min(startFeetY + LIFT_HEIGHT, ropeTopY - HEAD_CLEARANCE));
    }

    /** Eased lift progress in [0, 1] after {@code liftTicks} (fractional) ticks. / 提起进度（缓出），取值 [0, 1]。 */
    public static double liftProgress(double liftTicks) {
        double t = Math.max(0.0D, Math.min(1.0D, liftTicks / LIFT_TICKS));
        return 1.0D - (1.0D - t) * (1.0D - t);
    }

    /** Feet height of the victim during the lift. / 提起过程中受害者的脚底高度。 */
    public static double victimFeetY(double startFeetY, double ropeTopY, double liftTicks) {
        double target = hangFeetY(startFeetY, ropeTopY);
        return startFeetY + (target - startFeetY) * liftProgress(liftTicks);
    }

    /** Whether the head takes damage on this strangle tick. / 本勒杀 tick 是否对头部造成伤害。 */
    public static boolean healthDamageDue(int hangTicks) {
        return hangTicks >= HEALTH_DAMAGE_START_TICKS && hangTicks < STRANGLE_TICKS
                && (hangTicks - HEALTH_DAMAGE_START_TICKS) % HEALTH_DAMAGE_INTERVAL_TICKS == 0;
    }

    /** Whether the strangle clock has run out. / 勒杀计时是否已走完。 */
    public static boolean strangleComplete(int hangTicks) {
        return hangTicks >= STRANGLE_TICKS;
    }

    /** Strangle progress in [0, 1], driving the victim's screen effect. / 勒杀进度 [0, 1]，驱动受害者的画面效果。 */
    public static double strangleProgress(double hangTicks) {
        return Math.max(0.0D, Math.min(1.0D, hangTicks / STRANGLE_TICKS));
    }

    /** Whether a rescue has lasted long enough. / 解救是否已持续足够久。 */
    public static boolean rescueComplete(int rescueTicks) {
        return rescueTicks >= RESCUE_TICKS;
    }

    /** Whether a rescue channel has gone without a press for too long. / 解救是否已过久没有按压。 */
    public static boolean rescueTimedOut(long now, long lastPress) {
        return now - lastPress > RESCUE_PRESS_TIMEOUT_TICKS;
    }

    /** Seconds left, rounded up, for a HUD line. / 供 HUD 显示的剩余秒数（向上取整）。 */
    public static int secondsLeft(int ticksLeft) {
        return Math.max(0, (ticksLeft + 19) / 20);
    }
}
