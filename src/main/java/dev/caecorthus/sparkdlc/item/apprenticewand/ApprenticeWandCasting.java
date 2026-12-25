/*
 * Derived from StarRailExpress MagicApprenticeRoleData at commit
 * 9912b45c7dd76bc62b0a7f3bda3f95d993d2e484 (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.item.apprenticewand;

import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.item.InnocentKillPunishment;
import dev.caecorthus.sparkdlc.item.firepoker.FirePokerFallAttributionService;
import dev.caecorthus.sparkdlc.item.m1903a4.M1903A4Rules;
import dev.caecorthus.sparkdlc.role.civilian.seeker.SeekerBreakSource;
import dev.caecorthus.sparkdlc.role.civilian.seeker.hit.SeekerDeviceHits;
import dev.caecorthus.sparkdlc.role.civilian.vendetta.VendettaInteractionService;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.gun.ShriekGunTargeting;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.util.RoundParticipants;
import dev.caecorthus.sparkdlc.util.hitscan.PlayerHitboxHistory;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.damage.DamageTypes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Server half of one Apprentice Wand cast: the mana check, the selected spell, and only for a cast that happened the
 * mana spend and the 12 s cooldown. Reads the wand stack and the caster's round state, never the caster's role
 * (items are never bound to a role). The ray spells (Fireball, Frostball, Poison) are cast even when they miss; the
 * Knockback gust and the two fields are not cast, and cost nothing, when there is nobody / nowhere to cast them at.
 * Ray targets are picked like the M1903A4's (lag-compensated volumes, eligibility before geometry, so an ineligible
 * player never shields the one behind). Spells adapted from StarRailExpress's {@code MagicApprenticeRoleData}
 * (GPL-3.0-only, see THIRD_PARTY_NOTICES.md).
 * 见习法杖一次施法的服务端部分：魔力检查、选中法术，只有真正施放出去才扣魔力并进入 12 秒冷却。读取法杖物品与施法者的对局状态，
 * 从不读取施法者的职业（物品永远不绑定角色）。射线法术（火球术、冰球术、毒术）未命中也算施放；击退气流与两种领域在没有可作用的
 * 人 / 位置时不施放、不花费。射线目标的选取与 M1903A4 一致（延迟补偿体积，资格先于几何，因此不合格的玩家永远不会替身后的人挡下）。
 * 法术改编自 StarRailExpress 的 {@code MagicApprenticeRoleData}（GPL-3.0-only，见 THIRD_PARTY_NOTICES.md）。
 */
public final class ApprenticeWandCasting {
    /**
     * Who may cast, regenerate and switch: alive, connected, playing, survival or adventure, in an ACTIVE round, not an
     * active Wraith. No role gate. / 谁能施法、回复与切换：存活、在线、在局、生存或冒险模式、ACTIVE 对局、非激活冤魂。不检查职业。
     */
    public static final RoundParticipants.Profile CASTER = RoundParticipants.LIVING_SURVIVOR.then(
            RoundParticipants.Gate.STATUS_ACTIVE, RoundParticipants.Gate.NOT_ACTIVE_WRAITH);

    private static final DustParticleEffect POISON_PARTICLE =
            new DustParticleEffect(new Vector3f(0.04F, 0.36F, 0.16F), 1.0F);
    private static final double PARTICLE_STEP = 0.6D;

    private ApprenticeWandCasting() {
    }

    /** The gates of a cast besides the charge, on the server. / 除蓄力外的施法门槛（服务端）。 */
    static boolean mayCast(ServerPlayerEntity caster, ItemStack wand) {
        return CASTER.test(caster)
                && !SparkTraitsApi.blocksWeaponAction(caster, wand)
                && !caster.getItemCooldownManager().isCoolingDown(wand.getItem())
                && ApprenticeWands.openingTicksRemaining(wand, caster.getWorld().getTime()) == 0;
    }

    /**
     * Casts the wand's selected spell. Not enough mana: an action-bar line, nothing spent. A cast that happened spends
     * the spell's mana and sets the cooldown.
     * 施放法杖选中的法术。魔力不够：动作栏提示，不花费任何东西。真正施放后扣除法术魔力并设置冷却。
     */
    static void cast(ServerPlayerEntity caster, ItemStack wand) {
        ApprenticeWandState state = ApprenticeWands.state(wand);
        WandSpell spell = state.selectedSpell();
        if (!state.canAfford(spell)) {
            caster.sendMessage(Text.translatable("message.sparkdlc.apprentice_wand.not_enough_mana", spell.manaCost())
                    .formatted(Formatting.RED), true);
            return;
        }
        ServerWorld world = caster.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        boolean cast = switch (spell) {
            case FIREBALL -> castFireball(world, game, caster);
            case FROSTBALL -> castFrostball(world, game, caster);
            case POISON -> castPoison(world, game, caster);
            case KNOCKBACK -> castGust(world, game, caster, wand);
            case FIRE_FIELD -> castField(world, game, caster, true);
            case ICE_FIELD -> castField(world, game, caster, false);
        };
        if (!cast) {
            return;
        }
        ApprenticeWands.setState(wand, ApprenticeWands.state(wand).spend(spell));
        caster.getItemCooldownManager().set(wand.getItem(), ApprenticeWandRules.COOLDOWN_TICKS);
    }

    // ---- ray spells / 射线法术 ----

    private static boolean castFireball(ServerWorld world, GameWorldComponent game, ServerPlayerEntity caster) {
        Ray ray = ray(world, game, caster, WandSpell.FIREBALL, true);
        play(world, caster, SoundEvents.ENTITY_BLAZE_SHOOT, 1.0F);
        line(world, ParticleTypes.FLAME, ray.start, ray.stop);
        record(caster, WandSpell.FIREBALL, ray.target);
        if (ray.target != null) {
            strikeFireball(world, caster, ray.target, ray.start, ray.end);
        }
        return true;
    }

    /**
     * The Fireball's blow, an attack through {@code Attacks.strike} (2026-12-03, mode parity). OUTRIGHT in both damage
     * modes (owner 2026-12-08: "命中玩家会使玩家死亡"); its pool damage is the owner's to set later (then drop
     * {@code outright()} and give {@code onRay} that value). The source names the caster as attacker with no direct
     * source, so it is never read as a hand-held blow (the Death Ray's precedent). A caster of the civilian side who
     * kills a player of the civilian side with it dies of {@code wathe:shot_innocent} ({@link InnocentKillPunishment},
     * StarRailExpress's 小脑).
     * 火球术的一击，经 {@code Attacks.strike} 的一次攻击（2026-12-03，模式互通）。两种伤害模式下都是<b>直接击杀</b>（所有者
     * 2026-12-08：“命中玩家会使玩家死亡”）；其血量池伤害有待所有者给出（届时去掉 {@code outright()} 并把数值交给 {@code onRay}）。
     * 伤害来源以施法者为攻击者、没有直接来源，因此绝不会被当作手持武器的一击（沿用死亡射线先例）。平民一方的施法者用它杀死
     * 平民一方的玩家时，死于 {@code wathe:shot_innocent}（{@link InnocentKillPunishment}，即 StarRailExpress 的小脑）。
     */
    private static void strikeFireball(ServerWorld world, ServerPlayerEntity caster, ServerPlayerEntity target,
                                       Vec3d start, Vec3d end) {
        Identifier reason = SparkDlcDeathReasons.APPRENTICE_FIREBALL;
        Attacks.strike(BodyHit
                .of(target, world.getDamageSources().create(DamageTypes.PLAYER_ATTACK, null, caster), caster, reason)
                .onRay(caster, start, end, 0.0F)
                .outright()
                .whenVictimDies(InnocentKillPunishment.before(caster, target))
                .build(), () -> GameFunctions.killPlayer(target, true, caster, reason));
    }

    private static boolean castFrostball(ServerWorld world, GameWorldComponent game, ServerPlayerEntity caster) {
        Ray ray = ray(world, game, caster, WandSpell.FROSTBALL, true);
        play(world, caster, SoundEvents.ENTITY_BLAZE_SHOOT, 1.6F);
        line(world, ParticleTypes.SNOWFLAKE, ray.start, ray.stop);
        record(caster, WandSpell.FROSTBALL, ray.target);
        if (ray.target != null) {
            // The caster is the source, so the Wraith safety net can tell who cast it. / 施法者作为来源，冤魂兜底规则据此判断。
            ray.target.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, ApprenticeWandRules.FROST_TICKS,
                    ApprenticeWandRules.FROST_SLOWNESS_AMPLIFIER, false, true, true), caster);
            ray.target.addStatusEffect(new StatusEffectInstance(StatusEffects.MINING_FATIGUE,
                    ApprenticeWandRules.FROST_TICKS, ApprenticeWandRules.FROST_FATIGUE_AMPLIFIER, false, true, true),
                    caster);
        }
        return true;
    }

    private static boolean castPoison(ServerWorld world, GameWorldComponent game, ServerPlayerEntity caster) {
        // Poison goes through walls (owner 2026-12-08). / 毒术穿墙（所有者 2026-12-08）。
        Ray ray = ray(world, game, caster, WandSpell.POISON, false);
        play(world, caster, SoundEvents.ENTITY_WITCH_THROW, 1.0F);
        line(world, POISON_PARTICLE, ray.start, ray.stop);
        record(caster, WandSpell.POISON, ray.target);
        if (ray.target != null) {
            // Wathe poison: lethal when it runs out, credited to the caster; the replay line is
            // replay.poisoned.sparkdlc.apprentice_poison(.by). / Wathe 中毒：耗尽时致死，记在施法者名下。
            PlayerPoisonComponent.KEY.get(ray.target).setPoisonTicks(ApprenticeWandRules.POISON_TICKS,
                    caster.getUuid(), ApprenticeWandSpellRules.POISON_SOURCE);
            ApprenticeWandFriendlyFire.poisoned(caster, ray.target);
        }
        return true;
    }

    /** A ray's start, its end (cut at a wall when asked), the picked player and where it stopped. / 射线起止、命中者与停止点。 */
    private record Ray(Vec3d start, Vec3d end, @Nullable ServerPlayerEntity target, Vec3d stop) {
    }

    private static Ray ray(ServerWorld world, GameWorldComponent game, ServerPlayerEntity caster, WandSpell spell,
                           boolean cutAtWalls) {
        Vec3d start = caster.getEyePos();
        Vec3d end = cutAtWalls ? blockCut(world, caster, start, spell.range()).end
                : start.add(caster.getRotationVec(1.0F).multiply(spell.range()));
        Identifier actionId = ApprenticeWandSpellRules.actionId(spell);
        ShriekGunTargeting.Hit<ServerPlayerEntity> hit = ShriekGunTargeting.firstHit(caster, start, end,
                world.getPlayers(), candidate -> isTarget(caster, candidate, game, actionId),
                candidate -> PlayerHitboxHistory.hitVolumes(caster, candidate, ApprenticeWandSpellRules.HIT_MARGIN));
        // A nearer Seeker device takes the spell. / 更近的搜寻者设备挡下法术。
        Vec3d device = SeekerDeviceHits.breakOnLine(caster, start, end,
                hit == null ? Double.POSITIVE_INFINITY : hit.distanceSquared(), SeekerBreakSource.APPRENTICE_WAND);
        if (device != null) {
            return new Ray(start, end, null, device);
        }
        if (hit == null) {
            return new Ray(start, end, null, end);
        }
        return new Ray(start, end, hit.target(), along(start, end, Math.sqrt(hit.distanceSquared())));
    }

    /**
     * Eligibility before geometry, like the M1903A4: never the caster, only a living role holder (no spectator,
     * creative or active Wraith), honouring the faction core's veto for this spell's action, the Last Escape trait and
     * Vendetta isolation.
     * 资格先于几何，与 M1903A4 一致：永不选中施法者，只选存活的职业持有者（非旁观、非创造、非激活冤魂），并遵守阵营核心对该法术
     * 行为的否决、绝处逢生词条与复仇者隔离。
     */
    static boolean isTarget(ServerPlayerEntity caster, ServerPlayerEntity candidate, GameWorldComponent game,
                            Identifier actionId) {
        if (candidate == caster || candidate.getUuid().equals(caster.getUuid())) {
            return false;
        }
        return RoundParticipants.ROLE_HOLDER.test(candidate, game)
                && SparkFactionApi.canAffectPlayer(caster, candidate, actionId, game)
                && !SparkTraitsApi.isLastEscapeActive(candidate)
                && M1903A4Rules.vendettaAllows(VendettaInteractionService.isActiveVendetta(caster),
                VendettaInteractionService.isActiveVendetta(candidate),
                VendettaInteractionService.isExactPair(caster, candidate));
    }

    // ---- knockback gust / 击退气流 ----

    /**
     * Every eligible player within the gust's range, inside its cone and in clear sight of the caster's eyes is pushed
     * straight away from the caster so they travel about {@link ApprenticeWandRules#GUST_PUSH_BLOCKS} blocks, and the
     * push is recorded for the train-fall attribution (so a push off the train is the caster's kill). Nobody in it: no
     * cast.
     * 气流射程内、扇形内且与施法者眼睛之间没有遮挡的每个合格玩家都被沿远离施法者的方向推出约
     * {@link ApprenticeWandRules#GUST_PUSH_BLOCKS} 格，并为坠车归属记录这次推动（推下车即算施法者的击杀）。范围内没有人：不施放。
     */
    private static boolean castGust(ServerWorld world, GameWorldComponent game, ServerPlayerEntity caster,
                                    ItemStack wand) {
        Vec3d eyes = caster.getEyePos();
        Vec3d look = caster.getRotationVec(1.0F).normalize();
        Identifier actionId = ApprenticeWandSpellRules.actionId(WandSpell.KNOCKBACK);
        List<ServerPlayerEntity> pushed = new ArrayList<>();
        for (ServerPlayerEntity target : List.copyOf(world.getPlayers())) {
            if (!isTarget(caster, target, game, actionId)) {
                continue;
            }
            Vec3d centre = target.getBoundingBox().getCenter();
            Vec3d offset = centre.subtract(eyes);
            if (!ApprenticeWandSpellRules.inGustCone(offset.x, offset.y, offset.z, look.x, look.y, look.z)
                    || !inSight(world, caster, eyes, centre) && !inSight(world, caster, eyes, target.getEyePos())) {
                continue;
            }
            pushed.add(target);
        }
        if (pushed.isEmpty()) {
            caster.sendMessage(Text.translatable("message.sparkdlc.apprentice_wand.nobody_in_range")
                    .formatted(Formatting.RED), true);
            return false;
        }
        double speed = ApprenticeWandSpellRules.gustHorizontalSpeed(ApprenticeWandRules.GUST_PUSH_BLOCKS,
                ApprenticeWandSpellRules.GUST_LIFT);
        for (ServerPlayerEntity target : pushed) {
            Vec3d away = new Vec3d(target.getX() - caster.getX(), 0.0D, target.getZ() - caster.getZ());
            if (away.lengthSquared() < 1.0E-4D) {
                away = new Vec3d(look.x, 0.0D, look.z);
            }
            away = away.lengthSquared() < 1.0E-4D ? Vec3d.ZERO : away.normalize();
            target.setVelocity(away.x * speed, ApprenticeWandSpellRules.GUST_LIFT, away.z * speed);
            target.velocityModified = true;
            FirePokerFallAttributionService.recordPush(caster, target, wand.getItem());
            record(caster, WandSpell.KNOCKBACK, target);
        }
        play(world, caster, SoundEvents.ENTITY_BREEZE_SHOOT, 1.0F);
        line(world, ParticleTypes.CLOUD, eyes, eyes.add(look.multiply(WandSpell.KNOCKBACK.range() * 0.5D)));
        return true;
    }

    private static boolean inSight(ServerWorld world, ServerPlayerEntity caster, Vec3d from, Vec3d to) {
        return world.raycast(new RaycastContext(from, to, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, caster)).getType() == HitResult.Type.MISS;
    }

    // ---- fields / 领域 ----

    /**
     * Opens a Fire or Ice field. Its base is the feet of the first player on the caster's 12-block wall-cut ray, else
     * the top of the block the ray hits (a wall or ceiling: the floor under the point in front of it), else nothing is
     * cast.
     * 开启火焰域或冰雪域。底面中心为施法者 12 格、被墙截断的射线上第一个玩家的脚下，否则为射线击中方块的顶面（墙或天花板：其前方
     * 那一点下方的地面），否则不施放。
     */
    private static boolean castField(ServerWorld world, GameWorldComponent game, ServerPlayerEntity caster,
                                     boolean fire) {
        WandSpell spell = fire ? WandSpell.FIRE_FIELD : WandSpell.ICE_FIELD;
        Vec3d start = caster.getEyePos();
        Cut cut = blockCut(world, caster, start, spell.range());
        ShriekGunTargeting.Hit<ServerPlayerEntity> hit = ShriekGunTargeting.firstHit(caster, start, cut.end,
                world.getPlayers(), candidate -> RoundParticipants.ROLE_HOLDER.test(candidate, game),
                candidate -> PlayerHitboxHistory.hitVolumes(caster, candidate, ApprenticeWandSpellRules.HIT_MARGIN));
        Vec3d base;
        if (hit != null) {
            base = hit.target().getPos();
        } else if (cut.block != null) {
            base = surface(world, caster, cut.block);
        } else {
            caster.sendMessage(Text.translatable("message.sparkdlc.apprentice_wand.no_target")
                    .formatted(Formatting.RED), true);
            return false;
        }
        ApprenticeWandFields.open(world, caster, fire, base);
        play(world, caster, fire ? SoundEvents.ITEM_FIRECHARGE_USE : SoundEvents.BLOCK_POWDER_SNOW_PLACE, 1.0F);
        line(world, fire ? ParticleTypes.FLAME : ParticleTypes.SNOWFLAKE, start, base.add(0.0D, 0.5D, 0.0D));
        record(caster, spell, null);
        return true;
    }

    private static Vec3d surface(ServerWorld world, ServerPlayerEntity caster, BlockHitResult block) {
        Vec3d point = block.getPos();
        if (block.getSide() == Direction.UP) {
            return point;
        }
        Vec3d front = point.add(Vec3d.of(block.getSide().getVector()).multiply(0.3D));
        BlockHitResult floor = world.raycast(new RaycastContext(front,
                front.subtract(0.0D, ApprenticeWandRules.FIELD_HEIGHT + 1.0D, 0.0D),
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, caster));
        return floor.getType() == HitResult.Type.MISS ? front : floor.getPos();
    }

    // ---- shared / 共用 ----

    private record Cut(Vec3d end, @Nullable BlockHitResult block) {
    }

    /** The eye ray of {@code range}, cut at the first collider block. / 长 {@code range}、在第一个碰撞方块处截断的眼睛射线。 */
    private static Cut blockCut(ServerWorld world, ServerPlayerEntity caster, Vec3d start, double range) {
        Vec3d end = start.add(caster.getRotationVec(1.0F).multiply(range));
        BlockHitResult block = world.raycast(new RaycastContext(start, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, caster));
        return block.getType() == HitResult.Type.MISS ? new Cut(end, null) : new Cut(block.getPos(), block);
    }

    private static Vec3d along(Vec3d start, Vec3d end, double distance) {
        Vec3d ray = end.subtract(start);
        double length = ray.length();
        return length > 0.0D ? start.add(ray.multiply(Math.min(distance, length) / length)) : start;
    }

    private static void line(ServerWorld world, ParticleEffect particle, Vec3d from, Vec3d to) {
        Vec3d path = to.subtract(from);
        double length = path.length();
        if (length < 0.1D) {
            return;
        }
        Vec3d step = path.multiply(1.0D / length);
        for (double travelled = 0.8D; travelled <= length; travelled += PARTICLE_STEP) {
            Vec3d point = from.add(step.multiply(travelled));
            world.spawnParticles(particle, point.x, point.y, point.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        }
    }

    private static void play(ServerWorld world, ServerPlayerEntity caster, SoundEvent sound, float pitch) {
        world.playSound(null, caster.getX(), caster.getEyeY(), caster.getZ(), sound, SoundCategory.PLAYERS, 0.8F,
                pitch);
    }

    /** One replay record per cast (per pushed player for the gust). / 每次施法一条回放记录（气流按被推的玩家各一条）。 */
    private static void record(ServerPlayerEntity caster, WandSpell spell, @Nullable ServerPlayerEntity target) {
        NbtCompound extra = new NbtCompound();
        extra.putString(ApprenticeWandReplay.RECORD_SPELL, spell.key());
        extra.putBoolean(ApprenticeWandReplay.RECORD_HIT, target != null);
        GameRecordManager.recordItemUse(caster, SparkDlcItems.APPRENTICE_WAND_ID, target, extra);
    }
}
