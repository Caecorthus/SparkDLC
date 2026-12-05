package dev.caecorthus.sparkdlc.health;

import dev.caecorthus.sparkdlc.mixin.health.LivingEntityHurtSoundInvoker;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.math.random.Random;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The vanilla hurt of a hit that lands on the body-health pool without going through {@code LivingEntity.damage}
 * (every hit's default, {@link BodyHit.Builder#withoutHurtShown}), shown as {@code damage} shows a hit, in its order (owner 2026-12-03: every
 * damage in health mode, a broken leg's strain too, has vanilla's hurt sound and effect):
 * <ol>
 *     <li>the hurt packet ({@code ServerWorld.sendEntityDamage}) to the victim and every player tracking it: the red
 *     flash and the limb swing everywhere, and on the victim's own client the camera shake and its own hurt sound;</li>
 *     <li>the direction of that camera shake ({@code tiltScreen}), towards where the hit came from (its
 *     {@link BodyHit#origin()}, otherwise its source's position, otherwise none, which vanilla also sends), and only
 *     for a source vanilla knocks back with: a source in {@code minecraft:no_knockback} (generic, magic, fall, the
 *     explosions, so every condition) sends no direction, as in vanilla;</li>
 *     <li>the hurt sound for every player around but the victim, who already heard it, played as vanilla's
 *     {@code playHurtSound} plays it (the player's {@code getHurtSound}, so the Pig trait's still replaces it, at its
 *     {@code getSoundVolume} and vanilla's pitch), except that the pitch is drawn from the world's random: the victim's
 *     own random is what protections roll with (the Rys-T's ricochet) and a presentation must not move it; left out
 *     for a blow whose sound vanilla already played ({@link BodyHit.Builder#showingHurtHeardAlready}).</li>
 * </ol>
 * The packet and the sound use the generic damage source, as every weapon's hurt packet did before this class, so the
 * victim's client shows what it showed before; the hit's own source decides only the direction. Nothing on the server
 * changes: no hurt cooldown, no invulnerability frames, no knockback, no attacker recorded. At most one of these
 * hurts is shown for a victim in one server tick, the first (vanilla's own hurt cooldown is longer, 10 ticks, and
 * would show no second either): hits that land together (bleed ticks of several parts, the strain of a leg and a
 * foot) are seen and heard once. A hurt vanilla's own {@code damage} shows in the
 * same tick is not known here.
 *
 * 不经过 {@code LivingEntity.damage} 而落到部位血量池上的受击的原版受击表现（每一击的默认表现，
 * {@link BodyHit.Builder#withoutHurtShown}），按
 * {@code damage} 表现一次受击的方式与顺序进行（所有者 2026-12-03：血量模式下的每一种伤害，包括骨折的腿的劳损，都要有原版的受击音效与
 * 效果）：
 * <ol>
 *     <li>受击数据包（{@code ServerWorld.sendEntityDamage}）发给受害者与每名追踪它的玩家：各处都有红闪与肢体摆动，受害者自己的客户端
 *     还有镜头晃动与自身的受击音；</li>
 *     <li>这次镜头晃动的方向（{@code tiltScreen}），朝向这一击的来处（其 {@link BodyHit#origin()}，否则其来源的位置，再否则没有方向，
 *     原版同样会发送），且只针对原版会造成击退的来源：属于 {@code minecraft:no_knockback} 的来源（generic、magic、摔落、爆炸，因此包括
 *     所有伤病状态）不发送方向，与原版一致；</li>
 *     <li>受击音发给周围除受害者之外的每名玩家，受害者已经听到过；按原版 {@code playHurtSound} 的方式播放（玩家的
 *     {@code getHurtSound}，因此猪特质的音效照样替换它；音量取 {@code getSoundVolume}，音调按原版公式），只是音调取自世界的随机数：
 *     受害者自己的随机数是保护据以掷骰的（Rys-T 的跳弹），表现不得改变它；原版已经播放过受击音的打击不再播放
 *     （{@link BodyHit.Builder#showingHurtHeardAlready}）。</li>
 * </ol>
 * 数据包与音效使用通用伤害来源，与本类出现之前各武器的受击数据包相同，因此受害者的客户端表现与以前一致；这一击自身的来源只决定方向。
 * 服务端什么都不改变：没有受击冷却、没有无敌帧、没有击退、不记录攻击者。同一服务器刻内对同一受害者至多表现一次这样的受击，即第一次
 * （原版自身的受击冷却更长，10 刻，同样不会表现第二次）：一起落下的受击（多个部位的出血跳伤、一条腿与一只脚的劳损）只看到、听到
 * 一次。同一刻内由原版自身的 {@code damage} 表现的受击在这里无从得知。
 */
final class BodyHurt {
    /** The server tick each victim last showed a hurt in; server thread only. / 每名受害者上次表现受击的服务器刻；仅限服务端线程。 */
    private static final Map<ServerPlayerEntity, Integer> LAST_SHOWN = new WeakHashMap<>();

    private BodyHurt() {
    }

    static void show(BodyHit hit) {
        ServerPlayerEntity victim = hit.victim();
        ServerWorld world = victim.getServerWorld();
        int tick = world.getServer().getTicks();
        Integer last = LAST_SHOWN.put(victim, tick);
        if (last != null && last == tick) {
            return;
        }
        DamageSource shown = world.getDamageSources().generic();
        world.sendEntityDamage(victim, shown);
        if (!hit.source().isIn(DamageTypeTags.NO_KNOCKBACK)) {
            Vec3d from = hit.origin() != null ? hit.origin() : hit.source().getPosition();
            victim.tiltScreen(from == null ? 0.0 : from.x - victim.getX(), from == null ? 0.0 : from.z - victim.getZ());
        }
        if (hit.hurtSound()) {
            LivingEntityHurtSoundInvoker voice = (LivingEntityHurtSoundInvoker) victim;
            SoundEvent sound = voice.sparkdlc$getHurtSound(shown);
            if (sound != null) {
                // Vanilla's getSoundPitch on the world's random (class comment). / 以世界的随机数计算原版的
                // getSoundPitch（见类注释）。
                Random random = world.getRandom();
                float pitch = (random.nextFloat() - random.nextFloat()) * 0.2F + (victim.isBaby() ? 1.5F : 1.0F);
                victim.playSound(sound, voice.sparkdlc$getSoundVolume(), pitch);
            }
        }
    }
}
