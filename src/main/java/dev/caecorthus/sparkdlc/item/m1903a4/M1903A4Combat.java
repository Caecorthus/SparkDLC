package dev.caecorthus.sparkdlc.item.m1903a4;

import dev.caecorthus.sparkdlc.entity.RealityAnchorHits;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.SparkDlcSounds;
import dev.caecorthus.sparkdlc.item.gun.GunBodyShot;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertTaserTargeting;
import dev.caecorthus.sparkdlc.role.civilian.engineer.EngineerStunnedPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.device.SeekerDeviceEntity;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.blackraven.crow.hit.BlackRavenCrowHits;
import dev.caecorthus.sparkdlc.role.killer.dominator.DominatorForcedShotGuns;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPlaybackEntity;
import dev.caecorthus.sparkdlc.role.killer.magician.MagicianPuppetHits;
import dev.caecorthus.sparkdlc.role.neutral.taotie.TaotieHeadDaze;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.util.OffMatchUse;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.hitscan.HitscanLagRules;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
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
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Predicate;

/**
 * M1903A4 fire gate and server hitscan, following the Sphinx Hao "手"枪. The shot is server-authoritative along the
 * shooter's server rotation, which {@link M1903A4FireService} first turns to the press-time aim the fire payload
 * carries (owner 2026-12-05; a payload without aim leaves the rotation vanilla applied from the latest movement
 * packet, which can trail the client's press by about a tick): the eye ray of {@link #RANGE} cut at the first
 * collider block, nearest eligible player against lag-compensated volumes, then nearest wins against Raven Form
 * crows, Magician puppets and the Seeker / Partygoer / drone seam ({@link #resolve}). A player hit (a crow's owner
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
 * （{@link #resolve}）。命中玩家（含乌鸦的主人）即一次以 Wathe {@code GUN} 死因进行的非强制 {@code killPlayer}，因此所有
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
        Vec3d start = shooter.getEyePos();
        Vec3d rayEnd = rayEnd(shooter, start, range);
        // Players the shooter may not affect are filtered before the nearest pick, so they are transparent; the shooter
        // aimed at its delayed client view, so the server tests rewound volumes.
        // 射手无法影响的玩家在选取最近者之前就被过滤，因此对射线透明；射手瞄准的是客户端的延迟画面，因此服务端检测回溯后的体积。
        ServerPlayerEntity picked = ControlExpertTaserTargeting.findTarget(shooter, range, world.getPlayers(),
                candidate -> isEligible(shooter, candidate, game)
                        && (onlyTargets == null || onlyTargets.test(candidate)),
                candidate -> PlayerHitboxHistory.hitVolumes(shooter, candidate, M1903A4Rules.HIT_MARGIN));
        Hit hit = onlyTargets == null ? resolve(shooter, gun, picked, start, rayEnd, range)
                : resolveOnlyTargets(shooter, picked, start, rayEnd);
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
     * What the round met and where it stopped. {@code victim} is the player to kill (a crow's owner included), null for
     * a miss or an absorbed round; {@code outright} is true when the victim was reached through a Raven Form crow,
     * whose owner the round kills outright, as the knife does (a stand-in keeps its outcome on the pool).
     * 子弹碰到了什么、停在哪里。{@code victim} 为要击杀的玩家（含乌鸦的主人），未命中或被吸收时为 null；受害者是经由化鸦乌鸦
     * 命中时 {@code outright} 为 true，这一发直接击杀其主人，与小刀一致（替身在血量池上保持其结果）。
     */
    record Hit(@Nullable ServerPlayerEntity victim, Vec3d stop, boolean outright) {
        Hit(@Nullable ServerPlayerEntity victim, Vec3d stop) {
            this(victim, stop, false);
        }
    }

    private static Hit resolveOnlyTargets(ServerPlayerEntity shooter, @Nullable ServerPlayerEntity picked,
                                          Vec3d start, Vec3d rayEnd) {
        Vec3d stop = picked == null ? rayEnd : impactPoint(shooter, picked, start, rayEnd);
        Vec3d device = SeekerDeviceHits.breakOnLine(shooter, start, rayEnd,
                picked == null ? Double.POSITIVE_INFINITY : start.squaredDistanceTo(stop), SeekerBreakSource.M1903A4);
        return device != null ? new Hit(null, device) : new Hit(picked, stop);
    }

    /**
     * Nearest wins along the one rewound eye ray, in the Sphinx Hao fist's (and Hunter centre ray's) order: a Raven
     * Form crow nearer than the picked player, every puppet and every breakable device is hit and its owner becomes the
     * victim; else a nearer Magician puppet ends (no kill, the Magician is paid); else the Seeker seam, which
     * asks Partygoers and Bomber drones too: a nearer breakable Seeker device breaks, a Partygoer dies or a Bomber drone
     * breaks, and null comes back. Read-only queries first, then exactly one write.
     * 沿唯一一条回溯眼睛射线的最近者命中，顺序与狮身豪拳头（及猎人猎枪中心射线）一致：比所选玩家、所有皮套与所有可打坏设备都更近
     * 的化鸦乌鸦被命中，其主人成为受害者；否则更近的魔术师皮套被结束（未击杀，魔术师获得报酬）；否则进入搜寻者接缝，
     * 它同时询问派对客与轰炸者无人机：更近且可打坏的搜寻者设备被打坏、派对客死亡或轰炸者无人机被击毁，并返回 null。先做只读查询，
     * 然后恰好一次写入。
     */
    private static Hit resolve(ServerPlayerEntity shooter, ItemStack rifle, @Nullable ServerPlayerEntity picked,
                               Vec3d start, Vec3d rayEnd, double range) {
        BlackRavenCrowHits.ShotgunHit crow = BlackRavenCrowHits.onM1903A4Fired(shooter, picked, start, rayEnd,
                M1903A4Rules.HIT_MARGIN);
        if (crow != null) {
            return new Hit(crow.owner(), along(start, rayEnd, Math.sqrt(crow.entryDistanceSquared())), true);
        }
        MagicianPlaybackEntity puppet = MagicianPuppetHits.m1903a4PuppetOnRay(shooter, picked, start, rayEnd);
        if (puppet != null) {
            Vec3d stop = entryPoint(start, rayEnd, List.of(puppet.getBoundingBox()), puppet.getBoundingBox().getCenter());
            MagicianPuppetHits.endM1903A4Puppet(shooter, rifle, puppet);
            return new Hit(null, stop);
        }
        SeekerDeviceEntity device = SeekerDeviceHits.m1903a4Absorber(shooter, picked, range);
        Vec3d deviceStop = device == null ? null
                : entryPoint(start, rayEnd, List.of(device.getBoundingBox()), device.getBoundingBox().getCenter());
        // Once per shot, full range: the seam also asks Partygoers and Bomber drones (cut at the first block); null
        // means a device, a Partygoer or a drone took the round.
        // 每发一次、满射程：该接缝同时询问派对客与轰炸者无人机（在第一个方块处截断）；返回 null 表示设备、派对客或无人机
        // 吃下了子弹。
        ServerPlayerEntity target = SeekerDeviceHits.onM1903A4Fired(shooter, picked, range);
        if (target != null) {
            return new Hit(target, impactPoint(shooter, target, start, rayEnd));
        }
        // A broken device stops the round at its box; a Partygoer or drone has no position here, so the ray's end.
        // 被打坏的设备让子弹停在其箱体处；派对客或无人机在此没有位置信息，因此停在射线终点。
        boolean deviceTook = device != null && device.isRemoved();
        return new Hit(null, deviceTook ? deviceStop : rayEnd);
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

    /** The eye ray's end: the first collider block, else the full range. / 眼睛射线终点：第一个碰撞方块，否则为满射程。 */
    private static Vec3d rayEnd(PlayerEntity shooter, Vec3d start, double range) {
        Vec3d end = start.add(shooter.getRotationVec(1.0F).multiply(range));
        BlockHitResult block = shooter.getWorld().raycast(new RaycastContext(
                start, end, RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, shooter));
        return block.getType() == HitResult.Type.MISS ? end : block.getPos();
    }

    private static Vec3d along(Vec3d start, Vec3d end, double distance) {
        Vec3d ray = end.subtract(start);
        double length = ray.length();
        return length > 0.0 ? start.add(ray.multiply(Math.min(distance, length) / length)) : start;
    }

    /** Where {@code start -> end} enters {@code volumes}, else {@code fallback}. / 射线进入体积之处，否则为备用点。 */
    private static Vec3d entryPoint(Vec3d start, Vec3d end, List<Box> volumes, Vec3d fallback) {
        double squared = HitscanLagRules.entryDistanceSquared(start, end, volumes);
        return squared >= 0.0 ? along(start, end, Math.sqrt(squared)) : fallback;
    }

    /**
     * Where the ray entered the victim's rewound volumes (what the shooter saw), else the victim's chest.
     * 射线进入受害者回溯体积之处（射手所见），否则为受害者胸口。
     */
    private static Vec3d impactPoint(ServerPlayerEntity shooter, ServerPlayerEntity victim, Vec3d start, Vec3d end) {
        return entryPoint(start, end, PlayerHitboxHistory.hitVolumes(shooter, victim, M1903A4Rules.HIT_MARGIN),
                victim.getBoundingBox().getCenter());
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
