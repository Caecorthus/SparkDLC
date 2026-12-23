package dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.gun;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.entity.SphinxHaoFistEntity;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.item.gun.GunEyeRay;
import dev.caecorthus.sparkdlc.role.civilian.bear.ricochet.RangedSmokeCarve;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.civilian.seeker.remote.SeekerRemoteSessionService;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.killer.kidnapper.KidnapperControlComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoParticipation;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoPlayerComponent;
import dev.caecorthus.sparkdlc.role.jiahao.sphinxhao.SphinxHaoRules;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Server half of the 「“手”枪」 (owner spec 2026-11-17): load, dry click and the fist shot. The shot is a
 * server-authoritative hitscan along the shooter's aim (vanilla already applied the use packet's rotation): the Taser's
 * eye ray of {@link SphinxHaoRules#GUN_RANGE} cut at the first block, nearest eligible player against lag-compensated
 * volumes, then nearest wins against Raven Form crows, Magician puppets and the Seeker / Partygoer / drone seam
 * ({@link GunEyeRay#sphinxHaoFist}). A hit (a crow's owner included) is ONE non-forced {@code killPlayer} with
 * {@link SparkDlcDeathReasons#SPHINX_HAO_FIST}, so every shield, veto and trait interception applies; in health mode
 * it is a hit on the body part the ray strikes, and that kill runs only if the hit leaves the pool lethal
 * ({@link #strike}). The shooter then gets the KILL, WOUNDED or NO_KILL effects ({@link SphinxHaoGunRules#effects});
 * hao is paid only through
 * {@link SphinxHaoPlayerComponent#addHao}, and only to a Sphinx Hao (the role's own purse). No innocent-shot
 * punishment, no mood cost (not a Wathe gun). The gun works for whoever holds it (owner 2026-12-01: a standalone item
 * is never bound to a role): load, dry click and shot never read the shooter's role.
 * 「“手”枪」的服务端部分（所有者规格 2026-11-17）：装填、空响与拳头射击。射击是沿射手瞄准方向（原版已应用使用数据包的朝向）的
 * 服务端权威即时射线：与电击枪相同的眼睛射线，长 {@link SphinxHaoRules#GUN_RANGE}、在第一个方块处截断，对延迟补偿后的体积
 * 选取最近的合格玩家，然后与化鸦乌鸦、魔术师皮套及搜寻者 / 派对客 / 无人机接缝比较最近者（{@link GunEyeRay#sphinxHaoFist}）。命中（含乌鸦的主人）
 * 即一次以 {@link SparkDlcDeathReasons#SPHINX_HAO_FIST}
 * 进行的非强制 {@code killPlayer}，因此所有护盾、否决与词条拦截都生效；血量模式下它是对射线击中的身体部位的一击，只有这一击
 * 让血量池进入致死状态才执行该击杀（{@link #strike}）。随后射手获得击杀、负伤或未击杀效果
 * （{@link SphinxHaoGunRules#effects}）；豪度值只经 {@link SphinxHaoPlayerComponent#addHao} 支付，且只付给狮身豪（职业自己的
 * 钱包）。没有误杀惩罚，也不扣理智（不是 Wathe 枪械）。这把枪谁持有谁能用（所有者 2026-12-01：单独作为物品的东西永远不绑定
 * 角色）：装填、空响与射击从不读取射手的职业。
 */
public final class SphinxHaoGunService {
    static final String NO_AMMO_KEY = "message.sparkdlc.sphinx_hao_hand_gun.no_ammo";
    static final String MISS_KEY = "message.sparkdlc.sphinx_hao_hand_gun.miss";
    /** Replay record key: whether a player took the fist. / 回放记录键：是否有玩家挨了这一拳。 */
    static final String RECORD_HIT = "hit";
    private static final float FIRE_VOLUME = 1.0F;
    private static final float LOAD_PITCH = 1.2F;

    private SphinxHaoGunService() {
    }

    /**
     * Both sides: any playing, living, non-spectator holder, whatever the role (owner 2026-12-01). The server also
     * refuses a holder another authority holds (stun, Seeker remote view, Kidnapper control, active Wraith); the client
     * only predicts the playing-and-alive gate.
     * 双端：任何在局、存活、非旁观的持有者，不论职业（所有者 2026-12-01）。服务端还会拒绝被其他机制控制的持有者（眩晕、
     * 搜寻者远程视角、绑匪操控、激活的冤魂）；客户端只预测“在局且存活”这一门槛。
     */
    public static boolean mayUse(@Nullable PlayerEntity user) {
        if (user == null) {
            return false;
        }
        boolean held = user instanceof ServerPlayerEntity server && isHeld(server);
        return SphinxHaoGunRules.mayUse(GameFunctions.isPlayerPlayingAndAlive(user), user.isSpectator(), held);
    }

    private static boolean isHeld(ServerPlayerEntity player) {
        return ControlExpertStun.isStunned(player)
                || SeekerRemoteSessionService.isLocked(player)
                || WraithStateService.isActive(player)
                || KidnapperControlComponent.KEY.get(player).isControlled();
    }

    /**
     * One use of {@code gun} by {@code shooter}. False when refused (nothing happened, nothing was spent): the caller
     * answers PASS so vanilla stays silent.
     * {@code shooter} 对 {@code gun} 的一次使用。被拒绝时返回 false（无事发生、无消耗）：调用方返回 PASS，原版保持无声。
     */
    static boolean use(ServerPlayerEntity shooter, ServerWorld world, ItemStack gun) {
        boolean loaded = SphinxHaoHandGunItem.isLoaded(gun);
        ItemStack ammo = loaded ? ItemStack.EMPTY : SphinxHaoGunInventory.firstAmmo(shooter);
        SphinxHaoGunRules.Action action = SphinxHaoGunRules.decide(mayUse(shooter), loaded, !ammo.isEmpty());
        switch (action) {
            case FIRE -> {
                // Trait weapon gate (silence, Last Escape, ...): a blocked shot costs nothing.
                // 词条武器门槛（沉默、绝处逢生等）：被阻止的射击不产生任何代价。
                if (SparkTraitsApi.blocksWeaponAction(shooter, gun)) {
                    return false;
                }
                fire(shooter, world, gun);
            }
            case LOAD -> load(shooter, gun, ammo);
            case DRY -> dryClick(shooter);
            case REFUSED -> {
                return false;
            }
        }
        return true;
    }

    private static void load(ServerPlayerEntity shooter, ItemStack gun, ItemStack ammo) {
        ammo.decrement(SphinxHaoGunRules.ammoSpent(SphinxHaoGunRules.Action.LOAD, shooter.isCreative()));
        SphinxHaoHandGunItem.setLoaded(gun, SphinxHaoGunRules.loadedAfter(SphinxHaoGunRules.Action.LOAD, false));
        shooter.getItemCooldownManager().set(gun.getItem(), SphinxHaoRules.GUN_LOAD_COOLDOWN_TICKS);
        shooter.getInventory().markDirty();
        // Only the shooter hears the load, like the Potion Gunner's launcher. / 只有射手听得到装填，与药炮手的炮筒一致。
        shooter.playSoundToPlayer(SoundEvents.ITEM_CROSSBOW_LOADING_END.value(), SoundCategory.PLAYERS, 1.0F,
                LOAD_PITCH);
    }

    /** Empty and no ammo: a click only the shooter hears, plus a hint. / 空膛无子弹：仅射手可闻的空响与提示。 */
    private static void dryClick(ServerPlayerEntity shooter) {
        shooter.playSoundToPlayer(SoundEvents.BLOCK_DISPENSER_FAIL, SoundCategory.PLAYERS, 0.8F, 1.4F);
        shooter.sendMessage(Text.translatable(NO_AMMO_KEY).withColor(SphinxHaoRules.COLOR), true);
    }

    /**
     * The shot. The gun is unloaded and cools down first, so nothing later (a kill, a retaliation) can undo or repeat
     * it. The replay line is recorded before the kill, like Wathe's gun.
     * 一次射击。先退膛并进入冷却，之后的任何事（击杀、反噬）都无法撤销或重复它。回放记录与 Wathe 枪械一样在击杀之前写入。
     */
    private static void fire(ServerPlayerEntity shooter, ServerWorld world, ItemStack gun) {
        SphinxHaoHandGunItem.setLoaded(gun, SphinxHaoGunRules.loadedAfter(SphinxHaoGunRules.Action.FIRE, true));
        shooter.getItemCooldownManager().set(gun.getItem(), SphinxHaoRules.GUN_FIRE_COOLDOWN_TICKS);
        shooter.getInventory().markDirty();

        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        GunEyeRay hit = GunEyeRay.sphinxHaoFist(shooter, gun, candidate -> isEligible(shooter, candidate, game));
        Vec3d start = hit.start();
        Vec3d rayEnd = hit.end();
        ServerPlayerEntity target = hit.victim();
        Vec3d stop = hit.stop();

        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), SoundEvents.BLOCK_PISTON_EXTEND,
                SoundCategory.PLAYERS, FIRE_VOLUME, SphinxHaoGunRules.FIRE_PISTON_PITCH);
        world.playSound(null, shooter.getX(), shooter.getEyeY(), shooter.getZ(), SoundEvents.ITEM_CROSSBOW_SHOOT,
                SoundCategory.PLAYERS, FIRE_VOLUME, SphinxHaoGunRules.FIRE_CROSSBOW_PITCH);
        RangedSmokeCarve.ray(world, start, stop); // BEAR smoke: the fist's tunnel / BEAR 烟雾：拳头的通道
        world.spawnEntity(new SphinxHaoFistEntity(world, shooter, stop, hit.struck()));
        NbtCompound extra = new NbtCompound();
        extra.putBoolean(RECORD_HIT, target != null);
        GameRecordManager.recordItemUse(shooter, SphinxHaoRules.HAND_GUN_ID, target, extra);

        SphinxHaoGunRules.Outcome outcome = target == null
                ? SphinxHaoGunRules.Outcome.NO_KILL : strike(shooter, target, game, start, rayEnd, hit.outright());
        reward(shooter, outcome);
    }

    /**
     * The fist at {@code victim}, one attack in both modes (2026-12-03, mode parity): a hit of
     * {@link SphinxHaoGunRules#FIST_DAMAGE} on the part the ray {@code start → rayEnd} strikes (rewound for the shooter
     * as the pick was), through the armour over it, coming from the shooter's eyes, struck through {@code Attacks.strike}
     * with one non-forced kill; {@code outright} (the fist reached the victim through a crow) keeps it that kill. On the
     * pool the shields and immunities answer it first, the victim shows the hurt only when it lands, and the kill runs
     * only if it leaves the pool lethal. KILL only when the victim was alive before, is dead after, and no trait
     * intercepted the death; a wound the victim survives is {@link SphinxHaoGunRules.Outcome#WOUNDED} (owner 2026-11-30),
     * and the victim's later bleed-out of it pays the shooter the kill effects then, which the attack carries by itself
     * (owner ruling 5; the wounded effects were paid at the shot).
     * 射向 {@code victim} 的拳头，两种模式下都是一次攻击（2026-12-03，模式互通）：对射线 {@code start → rayEnd} 击中的部位（与选取
     * 目标时一样按射手回溯）造成 {@link SphinxHaoGunRules#FIST_DAMAGE} 的一击，经其上的护甲，来自射手的眼睛，经 {@code Attacks.strike}
     * 以一次非强制击杀出手；{@code outright}（拳头经由乌鸦命中受害者）使其保持该击杀。血量池上护盾与免疫先行作答，只有落下时受害者才
     * 有受击表现，只有血量池因此致死才执行击杀。只有受害者此前存活、之后死亡且词条未拦截死亡时才算击杀；受害者存活下来的伤势为
     * {@link SphinxHaoGunRules.Outcome#WOUNDED}（所有者 2026-11-30），受害者之后因它流血而死时在那时付给射手击杀效果，由攻击自行带过去
     * （所有者裁决 5；伤势效果已在开枪时付过）。
     */
    private static SphinxHaoGunRules.Outcome strike(ServerPlayerEntity shooter, ServerPlayerEntity victim,
                                                    GameWorldComponent game, Vec3d start, Vec3d rayEnd,
                                                    boolean outright) {
        boolean aliveBefore = GameFunctions.isPlayerPlayingAndAlive(victim);
        boolean[] struck = {false};
        AttackOutcome landed = Attacks.strike(BodyHit
                .of(victim, shooter.getServerWorld().getDamageSources().playerAttack(shooter), shooter,
                        SparkDlcDeathReasons.SPHINX_HAO_FIST)
                .onRay(shooter, start, rayEnd, SphinxHaoGunRules.FIST_DAMAGE)
                .outright(outright)
                // The kill effects at once are judged below, as ever; a later bleed-out pays them here.
                // 当场的击杀效果由下方判定，一如既往；之后的流血致死在这里支付。
                .whenVictimDies(() -> {
                    if (struck[0]) {
                        reward(shooter, SphinxHaoGunRules.Outcome.KILL);
                    }
                })
                .build(), () -> GameFunctions.killPlayer(victim, true, shooter, SparkDlcDeathReasons.SPHINX_HAO_FIST));
        struck[0] = true;
        return SphinxHaoGunRules.outcome(true, aliveBefore, game.isPlayerDead(victim.getUuid()),
                SparkTraitsApi.isLastStandDeathIntercepted(victim), landed == AttackOutcome.WOUNDED);
    }

    /**
     * The shooter's effects, only while it is still a living participant (a retaliation may have killed it). Speed,
     * Glowing and the miss line are the gun's and go to any shooter; hao is the Sphinx Hao's own resource (its shop
     * currency, like a role's bounty), so only a Sphinx Hao is paid it.
     * 射手的效果，仅在其仍是存活参与者时施加（反噬可能已杀死射手）。速度、发光与打空提示属于这把枪，任何射手都会获得；
     * 豪度值是狮身豪自己的资源（其商店货币，与职业赏金同类），因此只付给狮身豪。
     */
    private static void reward(ServerPlayerEntity shooter, SphinxHaoGunRules.Outcome outcome) {
        if (!GameFunctions.isPlayerPlayingAndAlive(shooter) || shooter.isSpectator()) {
            return;
        }
        SphinxHaoGunRules.ShooterEffects effects = SphinxHaoGunRules.effects(outcome);
        if (effects.hao() > 0 && SphinxHaoParticipation.isSphinxHao(shooter)) {
            SphinxHaoPlayerComponent.KEY.get(shooter).addHao(effects.hao());
        }
        // No particles: the Glowing outline is the owner's tell, not a Speed swirl. / 无粒子：所有者要的破绽是发光轮廓。
        if (effects.speedTicks() > 0) {
            shooter.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, effects.speedTicks(),
                    effects.speedAmplifier(), false, false, true));
        }
        if (effects.glowTicks() > 0) {
            shooter.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, effects.glowTicks(), 0,
                    false, false, true));
        }
        if (effects.missMessage()) {
            shooter.sendMessage(Text.translatable(MISS_KEY).withColor(SphinxHaoRules.COLOR), true);
        }
    }

    /**
     * Eligibility before geometry: never the shooter, only a living role holder (no spectator, creative or active
     * Wraith), honouring canAffectPlayer's structural veto, the Last Escape trait and Vendetta isolation.
     * 资格先于几何：永不选中射手本人，只选存活的职业持有者（非旁观、非创造、非激活冤魂），并遵守 canAffectPlayer 结构性否决、
     * 绝处逢生词条与复仇者隔离。
     */
    static boolean isEligible(ServerPlayerEntity shooter, ServerPlayerEntity candidate, GameWorldComponent game) {
        if (candidate == shooter || candidate.getUuid().equals(shooter.getUuid())) {
            return false;
        }
        return RoundParticipants.ROLE_HOLDER.test(candidate, game)
                && SparkFactionApi.canAffectPlayer(shooter, candidate, SparkDlcDeathReasons.SPHINX_HAO_FIST, game)
                && !SparkTraitsApi.isLastEscapeActive(candidate)
                && vendettaAllows(VendettaInteractionService.isActiveVendetta(shooter),
                VendettaInteractionService.isActiveVendetta(candidate),
                VendettaInteractionService.isExactPair(shooter, candidate));
    }

    /** Pure Vendetta isolation: a Vendetta pair only reaches each other. / 纯复仇者隔离：复仇配对只能互相影响。 */
    static boolean vendettaAllows(boolean shooterVendetta, boolean targetVendetta, boolean exactPair) {
        return !(shooterVendetta || targetVendetta) || exactPair;
    }
}
