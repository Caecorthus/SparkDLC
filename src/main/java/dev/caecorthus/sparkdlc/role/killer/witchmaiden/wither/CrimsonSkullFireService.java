package dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither;

import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.WitchMaidenRules;
import dev.caecorthus.sparkdlc.role.killer.witchmaiden.wither.net.FireCrimsonSkullC2SPayload;
import dev.caecorthus.sparkdlc.role.witch.potiongunner.shell.PotionBlastGeometry;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

import java.util.Optional;

/**
 * Wither Gohei left-click: the summoned Mini Wither fires a crimson skull at the point under the crosshair, for 75 mana
 * and a 15 s Gohei cooldown (owner Q4/Q7). The skull leaves the Wither, not the eye, so a target close to the owner is
 * aimed at directly.
 * 凋灵御币左键：已召唤的小凋灵朝准星下的点射出赤色凋灵之首，花费 75 魔力，御币冷却 15 秒（所有者 Q4/Q7）。头颅从小凋灵而非
 * 眼睛射出，因此靠近主人的目标会被直接瞄准。
 * Owner 2026-12-01 ("凡是单独作为物品永远不绑定角色"): the holder's role is never read; whoever holds the Gohei fires it.
 * What the shot leans on is the holder's own state ({@link #verdict}): a holder who has unlocked a Mini Wither of his
 * own must have it out, as before, and the skull leaves it; a holder with no Wither to call fires the same skull from
 * the same point at his side. The 75 mana is the Gohei's cost for every holder (owner 2026-12-01: a holder without a
 * mana pool would otherwise fire for the cooldown alone, more cheaply than the Witch Maiden): a holder with no mana
 * pool cannot pay it and gets the "not enough mana" answer.
 * 所有者 2026-12-01（“凡是单独作为物品永远不绑定角色”）：从不读取持有者的职业；谁持有御币谁就能射击。射击所依赖的是持有者
 * 自己的状态（{@link #verdict}）：已解锁自己小凋灵的持有者仍须先召唤它，头颅从它射出；没有小凋灵可召唤的持有者从身侧同一
 * 位置射出同样的头颅。75 魔力是御币对每个持有者的花费（所有者 2026-12-01：否则没有魔力池的持有者只承担冷却就能射击，
 * 比巫女还便宜）：没有魔力池的持有者付不起，得到“魔力不足”的答复。
 */
public final class CrimsonSkullFireService {
    static final String NO_WITHER_KEY = "message.sparkdlc.mini_wither.not_summoned";
    static final String NOT_ENOUGH_MANA_KEY = "message.sparkdlc.mini_wither.not_enough_mana";
    private static final float LAUNCH_VOLUME = 1.0F;
    private static final float LAUNCH_PITCH = 0.75F;

    private CrimsonSkullFireService() {
    }

    public static void fire(ServerPlayerEntity player, FireCrimsonSkullC2SPayload payload) {
        if (player == null || payload == null || OffMatchUse.mode(player) != OffMatchUse.Mode.MATCH
                || player.isSpectator() || ControlExpertStun.isStunned(player)
                || SeekerRemoteSessionService.isLocked(player)) {
            return;
        }
        ItemStack gohei = player.getMainHandStack();
        if (!WitherGoheiInventoryRules.isGohei(gohei)
                || SparkTraitsApi.blocksWeaponAction(player, gohei)
                || player.getItemCooldownManager().isCoolingDown(gohei.getItem())) {
            return;
        }
        MiniWitherPlayerComponent wither = MiniWitherPlayerComponent.KEY.get(player);
        WitchPlayerComponent mana = WitchPlayerComponent.KEY.get(player);
        switch (verdict(wither.isUnlocked(), wither.isActive(), mana.hasManaSystem(), mana.getMana())) {
            case NO_WITHER -> {
                player.sendMessage(Text.translatable(NO_WITHER_KEY).withColor(WitchMaidenRules.COLOR), true);
                return;
            }
            case NOT_ENOUGH_MANA -> {
                player.sendMessage(Text.translatable(NOT_ENOUGH_MANA_KEY, MiniWitherRules.CRIMSON_MANA_COST)
                        .withColor(WitchMaidenRules.COLOR), true);
                return;
            }
            case FIRE -> {
            }
        }
        float yaw = payload.hasAim() ? MathHelper.wrapDegrees(payload.yaw()) : player.getYaw();
        float pitch = payload.hasAim() ? MathHelper.clamp(payload.pitch(), -90.0F, 90.0F) : player.getPitch();
        Vec3d anchor = MiniWitherAnchor.position(player);
        Vec3d aim = aimPoint(player, yaw, pitch);
        if (!MiniWitherSkullEntity.launch(player, MiniWitherSkullEntity.Kind.CRIMSON, MiniWitherRules.Mode.HOSTILE,
                anchor, aim)) {
            return;
        }
        if (wither.isActive()) {
            Vec3d shot = aim.subtract(anchor);
            wither.setAim(MiniWitherRules.yawOf(shot), MiniWitherRules.pitchOf(shot));
        }
        mana.spendMana(MiniWitherRules.CRIMSON_MANA_COST);
        player.getItemCooldownManager().set(gohei.getItem(), MiniWitherRules.CRIMSON_COOLDOWN_TICKS);
        ServerWorld world = player.getServerWorld();
        world.playSound(null, anchor.x, anchor.y, anchor.z,
                SparkDlcSounds.miniWither(MiniWitherSoundSlot.CRIMSON_SHOOT), SoundCategory.PLAYERS, LAUNCH_VOLUME,
                LAUNCH_PITCH);
    }

    /** How one Gohei click resolves. / 一次御币点击的结算。 */
    enum Verdict {
        FIRE,
        /** The holder has a Mini Wither of his own and it is not out. / 持有者拥有自己的小凋灵，但它不在场。 */
        NO_WITHER,
        NOT_ENOUGH_MANA
    }

    /**
     * Pure: decided from the holder's own state, never the role. {@code witherUnlocked} and {@code witherActive} are
     * the holder's {@link MiniWitherPlayerComponent} (only a Witch Maiden's two tasks ever unlock it); {@code hasMana}
     * is whether the holder has a mana pool at all; without one the cost cannot be paid, whatever {@code mana} says.
     * 纯函数：依据持有者自己的状态判定，从不读取职业。{@code witherUnlocked} 与 {@code witherActive} 来自持有者的
     * {@link MiniWitherPlayerComponent}（只有巫女完成两个任务才会解锁）；{@code hasMana} 表示持有者是否拥有魔力池；没有魔力池就付不起花费，
     * 无论 {@code mana} 是多少。
     */
    static Verdict verdict(boolean witherUnlocked, boolean witherActive, boolean hasMana, int mana) {
        if (witherUnlocked && !witherActive) {
            return Verdict.NO_WITHER;
        }
        return hasMana && mana >= MiniWitherRules.CRIMSON_MANA_COST ? Verdict.FIRE : Verdict.NOT_ENOUGH_MANA;
    }

    /**
     * What the crosshair rests on within 48 blocks: the first living player, else the first block, else the end of the
     * range. The click aimed at the owner's delayed client view, so players are tested against their lag-compensated
     * volumes ({@link PlayerHitboxHistory#hitVolumes}); the skull then aims at that player's current box
     * ({@link MiniWitherRules#crimsonAimOnTarget}), or a moving target would be missed and the skull would burst on
     * the wall behind it (fix 2026-10-25). With health mode on, where the ray enters one of the player's current
     * body-part boxes ({@link PlayerHitVolumes}) comes first, so an arm out of the box or a crouching, crawling or
     * sleeping body is aimed at where it is drawn; with it off that test is the box's own first test, unchanged.
     * 准星在 48 格内落在的位置：第一名存活玩家，否则第一个方块，否则射程末端。点击时主人瞄准的是客户端的延迟画面，因此按玩家的
     * 延迟补偿体积（{@link PlayerHitboxHistory#hitVolumes}）检测；头颅随后瞄准该玩家的当前箱体
     * （{@link MiniWitherRules#crimsonAimOnTarget}），否则移动中的目标会被打空，头颅在其身后的墙上炸开（2026-10-25 修复）。
     * 健康模式开启时先取射线进入该玩家当前身体部位箱体（{@link PlayerHitVolumes}）之处，使伸出碰撞箱的手臂或潜行、爬行、睡觉
     * 的身体按其绘制位置被瞄准；关闭时这一检测正是对碰撞箱的首个检测，不变。
     */
    static Vec3d aimPoint(ServerPlayerEntity player, float yaw, float pitch) {
        Vec3d eye = player.getEyePos();
        Vec3d end = eye.add(PotionBlastGeometry.direction(yaw, pitch).multiply(MiniWitherRules.CRIMSON_RANGE));
        HitResult block = player.getWorld().raycast(new RaycastContext(eye, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getPos();
        }
        ServerPlayerEntity target = null;
        double nearest = Double.POSITIVE_INFINITY;
        for (ServerPlayerEntity candidate : player.getServerWorld().getPlayers()) {
            if (!isAimable(player, candidate)) {
                continue;
            }
            double entry = HitscanLagRules.entryDistanceSquared(eye, end,
                    PlayerHitboxHistory.hitVolumes(player, candidate, MiniWitherRules.CRIMSON_AIM_MARGIN));
            if (entry >= 0.0 && entry < nearest) {
                target = candidate;
                nearest = entry;
            }
        }
        if (target == null) {
            return end;
        }
        if (PlayerHitVolumes.contains(target, eye, 0.0)) {
            return eye;
        }
        Optional<Vec3d> entry = PlayerHitVolumes.raycast(target, eye, end, 0.0);
        return entry.isPresent() ? entry.get()
                : MiniWitherRules.crimsonAimOnTarget(eye, end, Math.sqrt(nearest), target.getBoundingBox());
    }

    private static boolean isAimable(ServerPlayerEntity owner, ServerPlayerEntity candidate) {
        return candidate != owner && GameFunctions.isPlayerAliveAndSurvival(candidate)
                && GameFunctions.isPlayerPlayingAndAlive(candidate);
    }
}
