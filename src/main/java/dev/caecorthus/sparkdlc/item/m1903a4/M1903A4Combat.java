package dev.caecorthus.sparkdlc.item.m1903a4;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.item.gun.GunEyeRay;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotGuns;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * M1903A4 fire gate and server hitscan, following the Sphinx Hao "手"枪. The shot is server-authoritative along the
 * shooter's server rotation, which {@link M1903A4FireService} first turns to the press-time aim the fire payload
 * carries (owner 2026-12-05; a payload without aim leaves the rotation vanilla applied from the latest movement
 * packet, which can trail the client's press by about a tick): the eye ray of {@link #RANGE} cut at the first
 * collider block, nearest eligible player against lag-compensated volumes, then nearest wins against Raven Form
 * crows, Magician puppets and the Seeker / Partygoer / drone seam ({@link GunEyeRay#rifle}). A player hit (a crow's owner
 * included) is ONE
 * non-forced {@code killPlayer} with Wathe's {@code GUN} reason, so every shield, veto, BEAR ricochet, Bodyguard vest,
 * Knight duel rule and trait interception applies; only a real terminal death plays the kill confirmation, to
 * the shooter alone. Where the body-health pool covers the victim (health mode) the round is instead a hit of the
 * gun's damage on the body part the eye ray strikes, and that same kill runs only if it leaves the pool lethal
 * ({@link #strike}); the vest is then armour only, and the shields and the Rys-T answer the hit before it lands.
 * M1903A4 的开火门槛与服务端即时射线，沿用狮身豪“手”枪。射击沿射手的服务端朝向进行，为服务端权威；
 * {@link M1903A4FireService} 会先把该朝向转到开火数据包携带的按下瞬间朝向（所有者 2026-12-05；不带朝向的数据包保留原版
 * 从最近一个移动数据包应用的朝向，可能比客户端按键晚约一刻）：长 {@link #RANGE}、在第一个碰撞方块处截断的眼睛射线，
 * 对延迟补偿后的体积选取最近的合格玩家，然后与化鸦乌鸦、魔术师皮套及搜寻者 / 派对客 / 无人机接缝比较最近者
 * （{@link GunEyeRay#rifle}）。命中玩家（含乌鸦的主人）即一次以 Wathe {@code GUN} 死因进行的非强制 {@code killPlayer}，因此所有
 * 护盾、否决、BEAR 跳弹、保镖防弹衣、骑士决斗规则与词条拦截都生效；只有真正的最终死亡才会播放击杀确认音效，且只给
 * 射手本人。部位血量池覆盖受害者时（血量模式），这一发改为对眼睛射线击中的身体部位造成该枪伤害的一击，只有血量池因此进入
 * 致死状态时才执行同一次击杀（{@link #strike}）；此时防弹衣只是护甲，护盾与 Rys-T 在这一击落下之前作答。
 */
public final class M1903A4Combat {
    /** Gun range and crosshair range, both 50 blocks. / 射程与准星判定距离同为 50 格。 */
    public static final double RANGE = 50.0D;
    private static final double SMOKE_STEP = 1.0D;

    private M1903A4Combat() {
    }

    /**
     * The fire gate, asked once per fire intent ({@link M1903A4FireService#fire}; until 2026-12-05 it was asked at the
     * bow's charge start and again at its release). Raising the scope ({@code use}) never asks it. The server decides
     * with every fact; the client only predicts with what it sees (main hand, spectator, cooldown, rounds), so a client
     * that sends the intent for a refused rifle simply never fires.
     * 开火门槛，每次开火意图询问一次（{@link M1903A4FireService#fire}；2026-12-05 之前在拉弓开始蓄力与松开时各询问一次）。
     * 举镜（{@code use}）从不询问它。服务端用全部事实裁决；客户端只用自己可见的事实预测（主手、旁观、冷却、弹数），因此
     * 客户端为被拒绝的步枪发出开火意图也永远不会开火。
     */
    public static M1903A4Rules.Decision decide(PlayerEntity user, ItemStack rifle, Hand hand) {
        boolean mainHand = hand == Hand.MAIN_HAND && user.getMainHandStack() == rifle
                && rifle.getItem() instanceof M1903A4Item;
        boolean coolingDown = user.getItemCooldownManager().isCoolingDown(rifle.getItem());
        boolean loaded = M1903A4Item.getLoadedRounds(rifle) > 0;
        return gate(user, rifle, mainHand, coolingDown, loaded, false);
    }

    /**
     * The same gate for a gun any holder may pick up and fire (the M16A4), which states its own {@code mainHand},
     * {@code coolingDown} and {@code loaded} facts: a presentation use (no ACTIVE round, or a lobby holder) passes
     * instead of being refused, while a dead participant of an ACTIVE match still may not fire. The caller limits the
     * hitscan itself to a MATCH shooter, so nothing lethal leaks out of a live round.
     * 任何持有者都能拾取并开火的枪械（M16A4）所用的同一门槛，由调用方给出自己的 {@code mainHand}、{@code coolingDown} 与
     * {@code loaded} 事实：表现性使用（没有 ACTIVE 对局，或大厅持有者）放行而不是拒绝；ACTIVE 对局中已死亡的参与者仍然不能
     * 开火。即时射线本身由调用方限制为 MATCH 射手，因此进行中的对局不会漏出致命效果。
     */
    public static M1903A4Rules.Decision decideForOpenGun(PlayerEntity user, ItemStack gun, boolean mainHand,
                                                         boolean coolingDown, boolean loaded) {
        return gate(user, gun, mainHand, coolingDown, loaded, true);
    }

    /**
     * The one gate body. {@code presentationFires} is false for the M1903A4 (only a MATCH shooter passes) and true for
     * an open gun, where only {@link OffMatchUse.Mode#REFUSED} is turned away.
     * 唯一的门槛实现。{@code presentationFires} 对 M1903A4 为 false（只有 MATCH 射手通过），对开放枪械为 true（只拒绝
     * {@link OffMatchUse.Mode#REFUSED}）。
     */
    private static M1903A4Rules.Decision gate(PlayerEntity user, ItemStack gun, boolean mainHand, boolean coolingDown,
                                              boolean loaded, boolean presentationFires) {
        if (!(user instanceof ServerPlayerEntity shooter)) {
            return M1903A4Rules.decide(new M1903A4Rules.Facts(OffMatchUse.Mode.MATCH, mainHand, user.isSpectator(),
                    false, false, coolingDown, loaded));
        }
        OffMatchUse.Mode mode = OffMatchUse.mode(shooter,
                GameFunctions.isPlayerPlayingAndAlive(shooter) && !shooter.isSpectator());
        if (presentationFires && mode == OffMatchUse.Mode.PRESENTATION) {
            mode = OffMatchUse.Mode.MATCH;
        }
        return M1903A4Rules.decide(new M1903A4Rules.Facts(mode, mainHand, shooter.isSpectator(), isHeld(shooter),
                mainHand && SparkTraitsApi.blocksWeaponAction(shooter, gun), coolingDown, loaded));
    }

    /**
     * The Savior pistol's refusal set minus the trait gate (asked separately): Control Expert stun, Seeker remote
     * view, Kidnapper control, an active Wraith, a running Dominator forced-shot sequence; since owner 2026-11-20
     * ("检查一下吧") also the Engineer capture stun (with the Jester Moment freeze, which shares its component) and the
     * Taotie head daze, which had no query this class could reach while they lived in another jar. Both states cancel
     * a running item use when they start, which for this rifle only lowers the scope since 2026-12-05 (until then it
     * cleared a running charge); asking them here is what makes the gate refuse the shot.
     * 救世主手枪的拒绝集合（词条门槛另行询问）：控场专家眩晕、搜寻者远程视角、绑匪操控、激活的冤魂、进行中的支配者强制
     * 开枪序列；自所有者 2026-11-20（「检查一下吧」）起还包括工程师捕捉定身（连同共用其组件的小丑时刻定身）与饕餮头颅眩晕，
     * 它们曾在另一个 jar 中，本类够不到其查询。两种状态开始时会取消进行中的物品使用，自 2026-12-05 起这对本步枪只是放下
     * 瞄准镜（此前是清除进行中的蓄力）；在此询问才使门槛拒绝射击。
     */
    private static boolean isHeld(ServerPlayerEntity shooter) {
        return ControlExpertStun.isStunned(shooter)
                || EngineerStunnedPlayerComponent.KEY.get(shooter).isStunned()
                || TaotieHeadDaze.isDazed(shooter)
                || SeekerRemoteSessionService.isLocked(shooter)
                || KidnapperControlComponent.KEY.get(shooter).isControlled()
                || WraithStateService.isActive(shooter)
                || DominatorForcedShotGuns.refusesHandShot(shooter);
    }

    /**
     * Server half of one accepted shot, after the round was spent and the cooldown written: resolve, smoke, replay
     * (recorded before the kill, like Wathe's gun), then the one kill and its shooter-only confirmation.
     * 一次被接受射击的服务端部分，在耗弹与写入冷却之后：结算、烟迹、回放（与 Wathe 枪械一样在击杀之前记录），然后是唯一一次击杀
     * 及只有射手听得到的确认音效。
     */
    static void fire(ServerPlayerEntity shooter, ItemStack rifle) {
        fireRifle(shooter, rifle, SparkDlcItems.M1903A4_ID, RANGE, M1903A4Rules.SHOT_DAMAGE, true,
                SparkDlcSounds.M1903A4_KILL);
    }

    /**
     * Server half of one accepted rifle shot, shared by the M1903A4 and the M16A4: resolve, the BEAR smoke tunnel
     * (every hitscan ray carves one), the optional white trace, replay (recorded before the kill, like Wathe's gun),
     * then the one kill and its optional shooter-only confirmation. {@code recordId} is the gun the record names
     * (every round is recorded: the record is also the "really used" signal other features read, such as the
     * Ragpicker's loot spend); {@code damage} is what the round deals on the body-health pool, in vanilla points
     * ({@link #strike}); {@code whiteTrace} draws the sniper rifle's trail (the M16A4 fires fifteen rounds a
     * second, so it leaves none); a null {@code killSound} stays silent on a kill.
     * 一次被接受的步枪射击的服务端部分，由 M1903A4 与 M16A4 共用：结算、BEAR 烟雾通道（每条即时射线都会开出）、可选的白色
     * 弹道、回放（与 Wathe 枪械一样在击杀之前记录），然后是唯一一次击杀及可选的、只有射手听得到的确认音效。{@code recordId}
     * 是记录中的枪械（每一发都记录：该记录同时是其他功能读取的“确实使用过”信号，例如拾荒者战利品的消耗）；{@code damage}
     * 是这一发在部位血量池上造成的伤害，单位为原版点数（{@link #strike}）；{@code whiteTrace} 绘制狙击步枪的弹道（M16A4 每秒 15 发，因此不画）；{@code killSound} 为 null 时击杀不播放音效。
     */
    public static void fireRifle(ServerPlayerEntity shooter, ItemStack gun, Identifier recordId, double range,
                                 float damage, boolean whiteTrace, @Nullable SoundEvent killSound) {
        fireRifle(shooter, gun, recordId, range, damage, whiteTrace, killSound, null);
    }

    /**
     * {@link #fireRifle(ServerPlayerEntity, ItemStack, Identifier, double, float, boolean, SoundEvent)} with a target
     * rule of the round: when {@code onlyTargets} is set, every player it refuses is transparent to the round like an
     * ineligible one, and the round meets no crow, puppet, Partygoer or drone, so the only player it can ever touch is
     * one the rule accepts (the Judge's condemned-only M16A4). A nearer Seeker device still breaks (owner 2026-12-16).
     * 带一条子弹目标规则的 {@link #fireRifle(ServerPlayerEntity, ItemStack, Identifier, double, float, boolean, SoundEvent)}：
     * 设置 {@code onlyTargets} 时，它拒绝的每名玩家都像不合资格的玩家一样对子弹透明，并且子弹不碰乌鸦、皮套、派对客或无人机，
     * 因此它只可能触及规则接受的玩家（法官那把只打死囚的 M16A4）。更近的搜寻者设备仍会被打坏（所有者 2026-12-16）。
     */
    public static void fireRifle(ServerPlayerEntity shooter, ItemStack gun, Identifier recordId, double range,
                                 float damage, boolean whiteTrace, @Nullable SoundEvent killSound,
                                 @Nullable Predicate<ServerPlayerEntity> onlyTargets) {
        ServerWorld world = shooter.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GunEyeRay hit = GunEyeRay.rifle(shooter, gun, range, candidate -> isEligible(shooter, candidate, game),
                onlyTargets);
        Vec3d start = hit.start();
        Vec3d rayEnd = hit.end();
        ServerPlayerEntity victim = hit.victim();

        // A shot that reaches a placed reality anchor destroys it (owner 2026-11-27); this is the shared rifle path,
        // so an M16A4 round in a match does the same.
        // 子弹打到现实稳定锚就摧毁它（所有者 2026-11-27）；这是共用的步枪路径，因此对局中的 M16A4 子弹同样如此。
        RealityAnchorHits.destroyAlongRay(world, shooter, start, hit.stop());
        RangedSmokeCarve.ray(world, start, hit.stop()); // BEAR smoke: the round's tunnel / BEAR 烟雾：子弹的通道
        if (whiteTrace) {
            spawnSmoke(world, start, hit.stop());
        }
        NbtCompound extra = new NbtCompound();
        extra.putBoolean(M1903A4Rules.RECORD_HIT, victim != null);
        GameRecordManager.recordItemUse(shooter, recordId, victim, extra);

        if (victim != null && strike(shooter, victim, game, start, rayEnd, damage, hit.outright(), killSound)
                && killSound != null) {
            // Shooter only: bystanders must not learn the outcome, nor hear a Fiend / Charon feign fail.
            // 只给射手：旁观者不得得知结果，也不得听出魔人 / 卡戎假死。
            shooter.playSoundToPlayer(killSound, SoundCategory.PLAYERS, 1.0F, 1.0F);
        }
    }

    /**
     * The round at {@code victim}, one attack in both modes (2026-12-03, mode parity): a shot of {@code damage} vanilla
     * points on the part the ray {@code start → rayEnd} strikes, rewound for the shooter as the pick was, through the
     * armour over it, coming from the shooter's eyes, struck through {@code Attacks.strike} with one non-forced kill
     * with Wathe's gun reason; {@code outright} (the round reached the victim through a crow) keeps it that kill. On the
     * pool the shields and immunities answer it first, the victim shows the hurt only when it lands, and the kill runs
     * only if it leaves the pool lethal. True only for a real terminal death of this round, which the caller confirms
     * with {@code killSound}; a wound is no kill, but its victim's later bleed-out confirms the kill then, which the
     * attack carries by itself (owner ruling 5).
     * 射向 {@code victim} 的这一发，两种模式下都是一次攻击（2026-12-03，模式互通）：对射线 {@code start → rayEnd} 击中的部位造成
     * {@code damage} 点原版伤害的一枪，与选取目标时一样按射手回溯，经该部位上的护甲，来自射手的眼睛，经 {@code Attacks.strike} 以一次
     * 使用 Wathe 枪击死因的非强制击杀出手；{@code outright}（这一发经由乌鸦命中受害者）使其保持该击杀。血量池上护盾与免疫先行作答，只有
     * 落下时受害者才有受击表现，只有血量池因此致死才执行击杀。只有这一发造成真正的最终死亡才返回 true，由调用方以 {@code killSound}
     * 确认；造成伤势不算击杀，但其受害者之后的流血致死会在那时确认击杀，由攻击自行带过去（所有者裁决 5）。
     */
    private static boolean strike(ServerPlayerEntity shooter, ServerPlayerEntity victim, GameWorldComponent game,
                                  Vec3d start, Vec3d rayEnd, float damage, boolean outright,
                                  @Nullable SoundEvent killSound) {
        boolean aliveBefore = GameFunctions.isPlayerPlayingAndAlive(victim);
        BodyHit.Builder round = GunBodyShot.shot(shooter, victim, GameConstants.DeathReasons.GUN)
                .onRay(shooter, start, rayEnd, damage)
                .outright(outright);
        // The confirmation at once is the caller's (the test below, as ever); the attack carries it to a later
        // bleed-out of this round's wound. / 当场的确认由调用方负责（下方的判定，一如既往）；攻击把它带到这一发伤口之后的
        // 流血致死。
        boolean[] struck = {false};
        if (killSound != null) {
            round.whenVictimDies(() -> {
                if (struck[0] && shooter.isAlive()) {
                    shooter.playSoundToPlayer(killSound, SoundCategory.PLAYERS, 1.0F, 1.0F);
                }
            });
        }
        // A Saint's round stays off the pool there and keeps its kill call: her mixin roots and makes the victim glow.
        // 圣徒的一发在那里不进入血量池、保留其击杀调用：由她的 mixin 禁锢受害者并使其发光。
        Attacks.strike(round.build(),
                () -> GameFunctions.killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN));
        struck[0] = true;
        return M1903A4Rules.confirmsKill(true, aliveBefore, game.isPlayerDead(victim.getUuid()),
                SparkTraitsApi.isLastStandDeathIntercepted(victim));
    }

    /**
     * Eligibility before geometry: never the shooter, only a living role holder (no spectator, creative or active
     * Wraith), honouring the faction core's structural veto, the Last Escape trait and Vendetta isolation.
     * 资格先于几何：永不选中射手本人，只选存活的职业持有者（非旁观、非创造、非激活冤魂），并遵守阵营核心的结构性否决、
     * 绝处逢生词条与复仇者隔离。
     */
    static boolean isEligible(ServerPlayerEntity shooter, ServerPlayerEntity candidate, GameWorldComponent game) {
        if (candidate == shooter || candidate.getUuid().equals(shooter.getUuid())) {
            return false;
        }
        return RoundParticipants.ROLE_HOLDER.test(candidate, game)
                && SparkFactionApi.canAffectPlayer(shooter, candidate, GameConstants.DeathReasons.GUN, game)
                && !SparkTraitsApi.isLastEscapeActive(candidate)
                && M1903A4Rules.vendettaAllows(VendettaInteractionService.isActiveVendetta(shooter),
                VendettaInteractionService.isActiveVendetta(candidate),
                VendettaInteractionService.isExactPair(shooter, candidate));
    }

    /** White smoke from the eye to where the round stopped. / 从眼睛到子弹停止处的白色烟迹。 */
    private static void spawnSmoke(ServerWorld world, Vec3d from, Vec3d to) {
        Vec3d path = to.subtract(from);
        double length = path.length();
        if (length < 0.1D) {
            return;
        }
        Vec3d step = path.multiply(1.0D / length);
        for (double travelled = SMOKE_STEP; travelled <= length; travelled += SMOKE_STEP) {
            Vec3d point = from.add(step.multiply(travelled));
            world.spawnParticles(ParticleTypes.CLOUD, point.x, point.y, point.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        world.spawnParticles(ParticleTypes.CLOUD, to.x, to.y, to.z, 2, 0.02D, 0.02D, 0.02D, 0.0D);
    }
}
