package dev.caecorthus.sparkdlc.role.killer.magician;

import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.health.MeleeAttackDamage;
import dev.caecorthus.sparkdlc.health.hitbox.BodyHitboxes;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.item.blade.BladeRules;
import dev.caecorthus.sparkdlc.item.blade.BladeStrike;
import dev.caecorthus.sparkdlc.item.knife.WatheKnife;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerWeaponTarget;
import dev.caecorthus.sparkdlc.record.AchievementRecords;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.util.hitscan.RangedOriginScope;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.WatheParticles;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Hand;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 播放动作执行层。第一层只实现 Wathe 原版匕首、左轮和普通交互；
 * 第二层通过 {@link MagicianPlaybackActionAdapters} 让扩展职业接入自己的武器。
 */
public final class MagicianPlaybackActionExecutor {
    private MagicianPlaybackActionExecutor() {}
    public static void execute(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible, MagicianRecordedAction action) {
        ItemStack stack = proxy.getMainHandStack();
        // 皮套回放是录制好的独立时间线，不应继承真实玩家/上一动作留下的物品冷却。
        // 每条动作执行前清掉代理冷却，真实玩家和其他实体的冷却完全不受影响。
        if (!stack.isEmpty()) proxy.getItemCooldownManager().remove(stack.getItem());
        MagicianPlaybackActionAdapter adapter = MagicianPlaybackActionAdapters.find(stack);
        if (adapter != null && action.type() != MagicianRecordedAction.Type.SELECT_SLOT) {
            adapter.execute(owner, proxy, visible, stack.copy());
            return;
        }
        switch (action.type()) {
            case ATTACK -> attack(owner, proxy, visible);
            case USE_MAIN_HAND -> use(proxy, visible, Hand.MAIN_HAND, action.blockHit());
            case USE_OFF_HAND -> use(proxy, visible, Hand.OFF_HAND, action.blockHit());
            case RELEASE_USE_ITEM -> release(owner, proxy, visible);
            case SWING_MAIN_HAND -> visible.playReplaySwing(Hand.MAIN_HAND);
            case SWING_OFF_HAND -> visible.playReplaySwing(Hand.OFF_HAND);
            case SELECT_SLOT -> proxy.getInventory().selectedSlot = Math.max(0, Math.min(8, action.intValue()));
            case GUN_SHOOT -> shoot(owner, proxy, visible);
            case KNIFE_STAB -> knife(owner, proxy, visible);
            case BAT_HIT -> bat(owner, proxy, visible);
        }
    }
    private static void attack(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible) {
        // Players only: vanilla attack() has no reach check, so a crow stand-in would punch the hidden body from afar.
        // 只选玩家：原版 attack() 不检查距离，乌鸦替身会让拳头隔空打到隐藏的本体。
        ServerPlayerEntity target = pickPlayer(owner, proxy, MagicianConstants.KNIFE_RANGE);
        if (target == null) return;
        // 普通左键必须继续走 Minecraft 原版伤害链，不能把空手挥击错误变成瞬杀。A recorded ATTACK is a left-click
        // that reached the attack chain (a punch, also with a knife in hand, as in Wathe); a full-charge bat kill is
        // recorded separately as BAT_HIT. / 录制的 ATTACK 是进入攻击链的左键（与 Wathe 一致，手持刀也只是普通一拳）；
        // 满蓄力球棒击杀另行录制为 BAT_HIT。
        // Body-health mode: where the pool covers the target (the attack core's gate), a vanilla attack would land body
        // damage answered for by the attacker, here the fake proxy (and a knife click would put the knife's costs on
        // it), so the replayed punch stays what it was outside health mode, harmless: the swing only, no attack.
        // Elsewhere it attacks as before. / 部位血量模式：血量池覆盖目标时（攻击核心的关口），原版攻击会落下由攻击者（此处为
        // 假代理）负责的部位伤害（刀的左键还会把刀的代价记在代理身上），因此回放的拳击保持血量模式之外的样子，不造成伤害：只挥手，
        // 不攻击。其余情况照旧攻击。
        if (!Attacks.landsOnPool(target)) proxy.attack(target);
        proxy.swingHand(Hand.MAIN_HAND); visible.playReplaySwing(Hand.MAIN_HAND);
    }
    /**
     * Replays a full-charge bat kill the Magician landed while recording (recorded at the accepted full-charge swing,
     * {@code item.bat.WatheBat.strike}, or at any other bat kill call, so a weak swing never replays as a kill). The bat
     * must be in the proxy's main hand at this frame.
     * 回放录制期间魔术师打出的满蓄力球棒击杀（在被接受的满蓄力挥击处录制，{@code item.bat.WatheBat.strike}，或在其他任何球棒击杀
     * 调用处录制，弱挥击永远不会回放成击杀）。该帧代理主手必须持球棒。
     */
    private static void bat(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible) {
        if (!proxy.getMainHandStack().isOf(WatheItems.BAT)) return;
        ServerPlayerEntity target = target(owner, proxy, MagicianConstants.KNIFE_RANGE);
        // A nearer Partygoer takes the blow with the bat's hit sound and swing. / 更近的派对客挨下这一棒，照常播放球棒命中声并挥手。
        Entity partygoer = nearerPartygoer(proxy, MagicianConstants.KNIFE_RANGE, target);
        if (partygoer != null) {
            double x = partygoer.getX(), y = partygoer.getEyeY(), z = partygoer.getZ();
            if (PartygoerWeaponTarget.killByWeapon(owner, partygoer, GameConstants.DeathReasons.BAT)) {
                proxy.getWorld().playSound(null, x, y, z, WatheSounds.ITEM_BAT_HIT, SoundCategory.PLAYERS, 3.0F, 1.0F);
                proxy.swingHand(Hand.MAIN_HAND);
                visible.playReplaySwing(Hand.MAIN_HAND);
            }
            return;
        }
        if (breaksDevice(owner, proxy, target, MagicianConstants.KNIFE_RANGE, SeekerBreakSource.MELEE)) {
            proxy.swingHand(Hand.MAIN_HAND);
            visible.playReplaySwing(Hand.MAIN_HAND);
            return;
        }
        if (target == null) return;
        boolean standIn = target != pickPlayer(owner, proxy, MagicianConstants.KNIFE_RANGE);
        // On the body-health pool the replayed blow deals what the bat's own swing deals: the attack damage of the bat
        // in the proxy's hand (MeleeAttackDamage). / 部位血量池上回放的一击与球棒自身的挥击相同：代理手中球棒的攻击伤害
        // （MeleeAttackDamage）。
        float damage = MeleeAttackDamage.of(proxy.getMainHandStack());
        puppetBlow(owner, visible, target, WatheItems.BAT, kill -> replayedHit(owner, proxy, target,
                GameConstants.DeathReasons.BAT, MagicianConstants.KNIFE_RANGE, damage, standIn, kill));
        proxy.getWorld().playSound(null, target.getX(), target.getEyeY(), target.getZ(),
                WatheSounds.ITEM_BAT_HIT, SoundCategory.PLAYERS, 3.0F, 1.0F);
        proxy.swingHand(Hand.MAIN_HAND);
        visible.playReplaySwing(Hand.MAIN_HAND);
    }
    /**
     * A Seeker device nearer than {@code target} on the puppet's look takes the blow, as the owner's. A crow that
     * stands in for its owner keeps the blow.
     * 皮套视线上比 {@code target} 更近的搜寻者设备挨下这一击，记在主人名下。代替主人的乌鸦保留这一击。
     */
    private static boolean breaksDevice(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy,
                                        @Nullable ServerPlayerEntity target, double range, SeekerBreakSource source) {
        return target == pickPlayer(owner, proxy, range)
                && SeekerDeviceHits.onPuppetBlow(owner, proxy, target, range, source);
    }
    private static void use(MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible, Hand hand, @Nullable BlockHitResult recorded) {
        ItemStack stack = proxy.getStackInHand(hand);
        if (recorded != null) {
            ActionResult result = proxy.interactionManager.interactBlock(proxy, proxy.getWorld(), stack, hand, recorded);
            if (result.isAccepted()) { visible.playReplaySwing(hand); return; }
        }
        if (stack.isOf(WatheItems.REVOLVER)) return;
        // M67 seam: the proxy's M67 is not refused as freshly equipped (no-op for other items).
        // M67 接缝：代理的 M67 不会因“刚装备”被拒（其他物品不受影响）。
        MagicianM67Replay.beforeReplayedUse(proxy, stack);
        ActionResult result = proxy.interactionManager.interactItem(proxy, proxy.getWorld(), stack, hand);
        if (result.isAccepted() && !proxy.isUsingItem()) visible.playReplaySwing(hand);
    }
    private static void release(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible) {
        // A knife release never stabs by itself: only the KNIFE_STAB recorded at Wathe's accepted-stab anchor does,
        // so a released knife that Wathe or a trait refused never replays as a kill.
        // 松开刀本身从不刺击：只有在 Wathe 已接受刺击锚点录制的 KNIFE_STAB 才会，因此被 Wathe 或词条拒绝的松手
        // 不会回放成击杀。
        // A held M67 releases inside the M67's own release scope, as the recorded packet did; anything
        // else stops as before. / 手持的 M67 与录制的数据包一样在其松手作用域内松手；其他物品照旧停止使用。
        MagicianM67Replay.releaseUse(proxy); visible.setReplayUseState(false, null); visible.setReplayItemUseTimeLeft(0);
    }
    private static void shoot(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible) {
        ItemStack stack = proxy.getMainHandStack();
        if (!stack.isOf(WatheItems.REVOLVER)) return;
        // 真实左轮开枪会先发机械上膛声，再发射击声；回放代理没有客户端物品 use 链，需在服务端补齐。
        proxy.getWorld().playSound(null, proxy.getX(), proxy.getEyeY(), proxy.getZ(),
                WatheSounds.ITEM_REVOLVER_CLICK, SoundCategory.PLAYERS, 0.5F, 1.0F);
        ServerPlayerEntity target = target(owner, proxy, MagicianConstants.REVOLVER_RANGE);
        // A nearer Partygoer takes the bullet; the shot then records as Wathe records a real shot at one (a miss).
        // 更近的派对客挨下这一枪；这一枪随后与 Wathe 记录真实射向派对客的一枪一样记为未命中。
        Entity partygoer = nearerPartygoer(proxy, MagicianConstants.REVOLVER_RANGE, target);
        if (partygoer != null || breaksDevice(owner, proxy, target, MagicianConstants.REVOLVER_RANGE,
                SeekerBreakSource.REVOLVER)) target = null;
        if (target != null) {
            GameRecordManager.recordItemUse(owner, net.minecraft.registry.Registries.ITEM.getId(WatheItems.REVOLVER), target, null);
            ServerPlayerEntity shot = target;
            boolean standIn = shot != pickPlayer(owner, proxy, MagicianConstants.REVOLVER_RANGE);
            puppetBlow(owner, visible, shot, WatheItems.REVOLVER, kill -> replayedHit(owner, proxy, shot,
                    GameConstants.DeathReasons.GUN, MagicianConstants.REVOLVER_RANGE,
                    MagicianConstants.REPLAYED_REVOLVER_DAMAGE, standIn, kill));
        } else {
            GameRecordManager.recordItemUse(owner, net.minecraft.registry.Registries.ITEM.getId(WatheItems.REVOLVER), null, null);
            if (partygoer != null) PartygoerWeaponTarget.killByWeapon(owner, partygoer, GameConstants.DeathReasons.GUN);
        }
        RangedSmokeCarve.gunShot(proxy, partygoer != null ? partygoer : target, MagicianConstants.REVOLVER_RANGE); // BEAR: bullet tunnel / 弹道通道
        proxy.getWorld().playSound(null, proxy.getX(), proxy.getEyeY(), proxy.getZ(), WatheSounds.ITEM_REVOLVER_SHOOT, SoundCategory.PLAYERS, 5f, 1f);
        // Wathe 原版火花是客户端手部特效；回放代理没有真实客户端手部，因此补发服务端粒子让所有客户端可见。
        if (proxy.getWorld() instanceof ServerWorld world) {
            world.spawnParticles(WatheParticles.GUNSHOT, proxy.getX(), proxy.getEyeY() - 0.15D, proxy.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        proxy.getItemCooldownManager().set(WatheItems.REVOLVER, GameConstants.ITEM_COOLDOWNS.getOrDefault(WatheItems.REVOLVER, 0));
        visible.playReplaySwing(Hand.MAIN_HAND);
    }
    private static void knife(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, MagicianPlaybackEntity visible) {
        // The recorded stab passed Wathe's receiver with a knife in hand; the replay needs the knife in hand too.
        // 录制的刺击是手持刀通过 Wathe 接收器的；回放同样要求手中有刀。
        if (!proxy.getMainHandStack().isOf(WatheItems.KNIFE) && !proxy.getOffHandStack().isOf(WatheItems.KNIFE)) return;
        ServerPlayerEntity target = target(owner, proxy, MagicianConstants.KNIFE_RANGE);
        // A nearer Partygoer takes the stab with the stab's sound, swing and cooldown; no item-use record, as for a real
        // stab on one (the Partygoer feature takes that stab before Wathe's record and records the kill itself).
        // 更近的派对客挨下这一刺，照常播放刺击声、挥手并进入冷却；与真实刺向派对客一样不写物品使用记录（派对客功能在 Wathe
        // 记录之前接管那一刺，并自行记录击杀）。
        Entity partygoer = nearerPartygoer(proxy, MagicianConstants.KNIFE_RANGE, target);
        if (partygoer != null) {
            if (PartygoerWeaponTarget.killByWeapon(owner, partygoer, GameConstants.DeathReasons.KNIFE)) {
                partygoer.playSound(WatheSounds.ITEM_KNIFE_STAB, 1f, 1f); proxy.swingHand(Hand.MAIN_HAND); visible.playReplaySwing(Hand.MAIN_HAND);
                proxy.getItemCooldownManager().set(WatheItems.KNIFE, BladeRules.KNIFE_KILL_COOLDOWN_TICKS);
            }
            return;
        }
        if (breaksDevice(owner, proxy, target, MagicianConstants.KNIFE_RANGE, SeekerBreakSource.KNIFE_STAB)) {
            proxy.swingHand(Hand.MAIN_HAND); visible.playReplaySwing(Hand.MAIN_HAND);
            return;
        }
        if (target == null) return;
        GameRecordManager.recordItemUse(owner, net.minecraft.registry.Registries.ITEM.getId(WatheItems.KNIFE), target, null);
        // Body-health mode (item.knife.WatheKnife): every stab the Magician landed was recorded, lethal or not, and
        // each replays as the knife's blow with the owner answering for it: 7 damage on the part the puppet's look
        // strikes where the pool applies to the target, the old kill where it does not or when a crow stood in for its
        // owner. The recorded stab was accepted when it was made, so the replay asks for no stance.
        // 部位血量模式（item.knife.WatheKnife）：魔术师刺中的每一刺无论是否致命都已录制，回放时各自作为小刀的一击、由主人负责：
        // 血量池适用于目标时，对皮套视线击中的部位造成 7 点伤害；不适用时或乌鸦替其主人挨刺时，仍为原有的击杀。录制的刺击在
        // 当时已被接受，因此回放不要求架势。
        boolean standIn = target != pickPlayer(owner, proxy, MagicianConstants.KNIFE_RANGE);
        // The proxy's own knife cooldown, as Wathe sets it after a stab that costs a kill, is shown at the stab only: the
        // proxy's cooldowns are cleared before every replayed action, so nothing is owed to a later bleed-out.
        // 代理自己的刀冷却与 Wathe 在付出击杀代价的一刺之后设置的一致，只在刺击当时显示：每条回放动作之前都会清掉代理的冷却，
        // 因此不欠之后的流血致死任何东西。
        puppetBlow(owner, visible, target, WatheItems.KNIFE, record -> WatheKnife.stabFrom(owner, target,
                        proxy.getEyePos(), proxy.getRotationVec(1.0F))
                .throughStandIn(standIn)
                .whenVictimDies(record)
                .onOutcome(outcome -> {
                    if (outcome.costsAKill()) {
                        proxy.getItemCooldownManager().set(WatheItems.KNIFE,
                                BladeRules.KNIFE_KILL_COOLDOWN_TICKS);
                    }
                })
                .strike(() -> GameFunctions.killPlayer(target, true, owner, GameConstants.DeathReasons.KNIFE)));
        target.playSound(WatheSounds.ITEM_KNIFE_STAB, 1f, 1f); proxy.swingHand(Hand.MAIN_HAND); visible.playReplaySwing(Hand.MAIN_HAND);
    }
    /**
     * A replayed revolver shot or bat blow on {@code target}, answered for by the owner, one attack struck through the
     * attack core with {@code killPlayer(target, true, owner, deathReason)}, the puppet's old kill, as its kill: that
     * kill where the body-health pool does not take it or a Raven Form crow stood in for its owner ({@code standIn});
     * on the pool, {@code damage} on the part the puppet's look ray ({@code range} long, from the proxy's eyes)
     * strikes, resolved as the puppet's replayed stab and shotgun resolve theirs ({@code BodyHitboxes.resolve} with no
     * shooter: the current pose and the view-delay-rewound ones, since no client aimed it), through the armour over it,
     * coming from the proxy's eyes, and that old kill only if the hit leaves the pool lethal. The source names the proxy
     * as what dealt it and the owner as attacker, so it is never read as the owner's own hand-held blow. {@code record}
     * (W17) follows a real death of {@code target}, at once or at a bleed-out of the wound.
     * 回放的一枪或一棒落在 {@code target} 身上，由主人负责：经攻击核心打出的一次攻击，以皮套原有的击杀
     * {@code killPlayer(target, true, owner, deathReason)} 作为击杀：血量池不接下它或化鸦乌鸦替其主人挨下时（{@code standIn}）即为
     * 该击杀；在血量池上，皮套视线射线（自代理眼睛起，长 {@code range}）击中的部位——与皮套回放的刺击和霰弹枪的求解方式相同（无射手
     * 的 {@code BodyHitboxes.resolve}：当前姿态与按视图滞后回溯的姿态，因为没有客户端瞄准）——经其上护甲承受 {@code damage}，来自
     * 代理的眼睛，只有受击让血量池致死才执行那个原有的击杀。伤害来源以代理为直接来源、主人为攻击者，因此绝不会被当作主人亲手的
     * 一击。{@code record}（W17）跟随 {@code target} 的真实死亡，立即或在伤口流血致死时执行。
     */
    private static void replayedHit(ServerPlayerEntity owner, MagicianPlaybackFakePlayer proxy, ServerPlayerEntity target,
                                    Identifier deathReason, double range, float damage, boolean standIn,
                                    Runnable record) {
        ServerWorld world = target.getServerWorld();
        Vec3d start = proxy.getEyePos();
        BodyPart part = BodyHitboxes.resolve(null, target, start,
                start.add(proxy.getRotationVec(1.0F).multiply(range))).part();
        BladeStrike.strike(BodyHit
                .of(target, world.getDamageSources().create(DamageTypes.PLAYER_ATTACK, proxy, owner), owner,
                        deathReason)
                .on(EnumSet.of(part), damage)
                .from(start)
                .whenVictimDies(record)
                .build(), standIn, () -> GameFunctions.killPlayer(target, true, owner, deathReason));
    }
    /**
     * A puppet's blow, followed by achievement record W17 only when it took: {@code blow} strikes the puppet's attack
     * and declares the record handed to it as what that attack does when its victim really dies of it, at once or at
     * a bleed-out of the wound it leaves (owner ruling 5, 2026-12-03); a parry, a shield, a protection or a wound the
     * victim survives records nothing. The disguise's death state is read before the blow, so a puppet disguised as its
     * own victim reads false.
     * 皮套的一击，仅当击杀生效时才写入成就记录 W17：{@code blow} 打出皮套的攻击，并把交给它的记录声明为受害者真的因这次攻击而死时
     * 所做的事——立即，或在它留下的伤口流血致死时（所有者裁决 5，2026-12-03）；格挡、护盾、保护，或受害者承受住的伤势都不记录。
     * 伪装对象的死亡状态在这一击之前读取，因此伪装成受害者本人的皮套记为未死亡。
     */
    private static void puppetBlow(ServerPlayerEntity owner, MagicianPlaybackEntity visible, ServerPlayerEntity target,
                                   Item weapon, Consumer<Runnable> blow) {
        GameWorldComponent game = GameWorldComponent.KEY.get(target.getWorld());
        UUID disguise = visible.disguise();
        boolean disguiseDead = disguise != null && game.isPlayerDead(disguise);
        Identifier weaponId = Registries.ITEM.getId(weapon);
        Runnable record = () -> AchievementRecords.magicianPuppetKill(owner, target, weaponId, disguise, disguiseDead);
        RangedOriginScope.run(visible.getEyePos(), () -> blow.accept(record)); // BEAR: the puppet is the origin / 皮套即来源
    }
    /**
     * The player the puppet's weapon hits, picked like Wathe's own knife/revolver targeting
     * ({@code ProjectileUtil.getCollision}: the nearest entity along the look ray, cut by blocks, so nothing is hit
     * through walls or closed doors). Never the Magician who owns the puppet (the proxy carries the owner's UUID, so
     * the UUID check excludes both), never a spectator or a dead player.
     * 皮套武器命中的玩家，与 Wathe 自身刀/左轮选目标方式一致（{@code ProjectileUtil.getCollision}：沿视线的最近实体，
     * 被方块截断，因此不会隔墙或隔着关闭的门命中）。永远不会是皮套主人魔术师（代理使用主人的 UUID，UUID 检查同时排除二者），
     * 也不会是旁观者或已死亡玩家。
     */
    private static @Nullable ServerPlayerEntity target(ServerPlayerEntity owner, PlayerEntity proxy, double range) {
        ServerPlayerEntity picked = pickPlayer(owner, proxy, range);
        // Raven Form seam (the lethal gun/knife/bat replays only): a crow strictly nearer on the puppet's look ray stands
        // in for its owner. / 化鸦接缝（仅致命的枪/刀/球棒回放）：皮套视线上严格更近的乌鸦以其主人代入。
        ServerPlayerEntity crowOwner = proxy instanceof ServerPlayerEntity attacker
                ? BlackRavenCrowHits.nearerOnLook(attacker, picked, range) : null;
        return crowOwner != null ? crowOwner : picked;
    }
    /**
     * The players-only half of {@link #target}: the nearest eligible player on the puppet's block-clipped look ray,
     * never a Raven Form crow's owner. / {@link #target} 只选玩家的一半：皮套按方块截断的视线上最近的合格玩家，绝不是化鸦乌鸦的主人。
     */
    private static @Nullable ServerPlayerEntity pickPlayer(ServerPlayerEntity owner, PlayerEntity proxy, double range) {
        HitResult hit = ProjectileUtil.getCollision(proxy,
                e -> e instanceof ServerPlayerEntity p && !p.getUuid().equals(owner.getUuid())
                        && !p.isSpectator() && GameFunctions.isPlayerAliveAndSurvival(p),
                range);
        return hit instanceof EntityHitResult entityHit
                && entityHit.getEntity() instanceof ServerPlayerEntity target ? target : null;
    }
    /**
     * Partygoer seam (owner rule 2026-10-21: whatever kills a player kills a Partygoer in one hit): the
     * killable Partygoer the replayed weapon's ray meets strictly nearer than {@code player} (the {@link #target} pick,
     * or null), else null; the player behind it is then not hit. Picked on the same ray as {@link #target}
     * ({@code ProjectileUtil.getCollision}, cut by blocks), with entries compared on that ray: the Partygoer's on its
     * box, the player's on its hit volumes ({@link PlayerHitVolumes}: the vanilla box, or with health mode on the
     * body-part boxes the pick itself went through).
     * 派对客接缝（所有者规则 2026-10-21：能杀死玩家的东西一击打死派对客）：回放武器射线上严格近于 {@code player}
     * （{@link #target} 的选中结果，或 null）的可击杀派对客，否则为 null；此时其后的玩家不会被命中。与 {@link #target} 在同一条
     * 射线上选取（{@code ProjectileUtil.getCollision}，被方块截断），并在该射线上比较入射距离：派对客按其碰撞箱，玩家按其命中
     * 体积（{@link PlayerHitVolumes}：原版碰撞箱；健康模式开启时为选取本身所经由的身体部位箱体）。
     */
    private static @Nullable Entity nearerPartygoer(PlayerEntity proxy, double range, @Nullable PlayerEntity player) {
        HitResult hit = ProjectileUtil.getCollision(proxy, PartygoerWeaponTarget::isKillable, range);
        if (!(hit instanceof EntityHitResult entityHit)) return null;
        Entity partygoer = entityHit.getEntity();
        if (player == null) return partygoer;
        Vec3d start = proxy.getEyePos();
        Vec3d end = start.add(proxy.getRotationVec(0.0F).multiply(range));
        return partygoerFirst(entryDistanceSquared(start, end, partygoer.getBoundingBox()),
                PlayerHitVolumes.raycast(player, start, end, 0.0).map(start::squaredDistanceTo)
                        .orElse(Double.POSITIVE_INFINITY)) ? partygoer : null;
    }
    /** Strictly nearer wins; a tie keeps the player. / 严格更近者胜出；等距时保留玩家。 */
    static boolean partygoerFirst(double partygoerDistanceSquared, double playerDistanceSquared) {
        return partygoerDistanceSquared < playerDistanceSquared;
    }
    /**
     * Squared distance to where {@code start → end} enters {@code box}, as {@code getCollision} measures it; infinite
     * when it never does. / {@code start → end} 进入 {@code box} 处的距离平方，与 {@code getCollision} 的测量一致；
     * 不相交时为无穷大。
     */
    private static double entryDistanceSquared(Vec3d start, Vec3d end, Box box) {
        return box.raycast(start, end).map(start::squaredDistanceTo).orElse(Double.POSITIVE_INFINITY);
    }
}
