/*
 * Derived from StarRailExpress SackGhostEffects (receive, tick, render, renderEffect, push, realmHit) at commit 0b90bbf
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.client.role.killer.sackghost.fx;

import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostComponent;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffect;
import dev.caecorthus.sparkdlc.role.killer.sackghost.SackGhostEffectS2CPayload;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.ParticlesMode;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The Sack Ghost's world effects on the client: receives every {@link SackGhostEffectS2CPayload} (one of the twelve
 * {@code SackGhostEffect}s with its origin, duration and parameters; a duration of 0 cancels a running effect), keeps
 * the living ones and draws them after the world's entities as translucent geometry ({@link SackGhostInk}). Nothing
 * here creates an entity, sends a packet or decides anything about the game: a missed or dropped effect changes no
 * outcome. Limits and distances are in {@link SackGhostFxRules}; the particle setting lowers detail and reach, never
 * removes an effect's main shape. Effects age on {@link SackGhostFxClock}, so they stand still with the round.
 * Dropped as a whole when the world changes, on disconnect, when no round runs and while the local player is not
 * playing alive (as in StarRailExpress, a dead or spectating viewer sees none). Client thread only.
 * 布袋鬼世界特效的客户端：接收每个 {@link SackGhostEffectS2CPayload}（十二种 {@code SackGhostEffect} 之一，带原点、持续时间与参数；
 * 持续时间为 0 表示取消进行中的特效），保存存活的特效，并在世界实体之后把它们画成半透明几何体（{@link SackGhostInk}）。这里不创建
 * 实体、不发包、也不对游戏做任何判定：漏掉或丢弃一个特效不会改变任何结果。上限与距离见 {@link SackGhostFxRules}；粒子设置只降低细节
 * 与可见距离，绝不取消特效主体。特效按 {@link SackGhostFxClock} 计龄，因此随对局一同停走。世界切换、断线、没有对局在进行以及本地
 * 玩家未在存活参与时整体丢弃（与 StarRailExpress 相同，死亡或旁观的观看者看不到）。仅限客户端线程。
 */
public final class SackGhostWorldEffects {
    private static final float GOLDEN_ANGLE = 2.39996F;
    private static final List<Live> EFFECTS = new ArrayList<>();
    private static @Nullable ClientWorld world;

    /** One living effect. Entity ids are -1 when the effect has none. / 一个存活的特效。没有对应实体时 id 为 -1。 */
    private static final class Live {
        final SackGhostEffect kind;
        final Vec3d origin;
        final int duration;
        final int owner;
        final int target;
        final float radius;
        final boolean marked;
        final @Nullable Entity sourceEntity;
        final @Nullable Entity targetEntity;
        /** The caster as it stood when the effect arrived (the afterimage). / 特效到达时施放者的样子（残影）。 */
        final SackGhostSkinFigure.Pose echo;
        int age;

        Live(SackGhostEffect kind, Vec3d origin, int duration, int owner, int target, float radius, boolean marked,
             @Nullable Entity sourceEntity, @Nullable Entity targetEntity) {
            this.kind = kind;
            this.origin = origin;
            this.duration = duration;
            this.owner = owner;
            this.target = target;
            this.radius = radius;
            this.marked = marked;
            this.sourceEntity = sourceEntity;
            this.targetEntity = targetEntity;
            this.echo = SackGhostSkinFigure.snapshot(sourceEntity instanceof PlayerEntity player ? player : null);
        }
    }

    private SackGhostWorldEffects() {
    }

    /** Called on the client thread for every effect packet. / 每个特效数据包在客户端线程调用一次。 */
    public static void accept(SackGhostEffectS2CPayload payload) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld level = client.world;
        if (level == null) {
            return;
        }
        if (world != level) {
            clear();
            world = level;
        }
        if (client.player == null || !client.player.isAlive() || !SackGhostFxClock.playable()) {
            return;
        }
        SackGhostEffect kind = payload.effect();
        float[] params = payload.params();
        int owner = SackGhostFxRules.entityId(params, SackGhostFxRules.ownerIndex(kind));
        int target = SackGhostFxRules.entityId(params, SackGhostFxRules.targetIndex(kind));
        // Cancel before any distance check: a cancel must reach an effect whose victim has left the view range.
        // 先取消再判断距离：取消包必须能作用于受害者已离开视距的特效。
        if (payload.cancels()) {
            EFFECTS.removeIf(live -> SackGhostFxRules.cancels(kind, owner, target, live.kind, live.owner, live.target));
            return;
        }
        EFFECTS.removeIf(live -> SackGhostFxRules.replaces(kind, owner, target, live.kind, live.owner, live.target));
        Vec3d origin = payload.origin();
        if (!SackGhostFxRules.withinReceiveRange(client.gameRenderer.getCamera().getPos().squaredDistanceTo(origin))) {
            return;
        }
        Entity source = level.getEntityById(owner);
        Entity victim = level.getEntityById(target);
        if (dead(source) || dead(victim)) {
            return;
        }
        if (EFFECTS.size() >= SackGhostFxRules.MAX_EFFECTS) {
            EFFECTS.removeFirst();
        }
        boolean marked = SackGhostFxRules.marked(kind, params);
        EFFECTS.add(new Live(kind, origin, SackGhostFxRules.duration(kind, payload.duration()), owner, target,
                SackGhostFxRules.radius(kind, params), marked, source, victim));
        // The vanilla hurt animation on the victim as others see it: red flash and flinch, no damage. The local victim
        // gets the edge bands instead and no camera tilt.
        // 他人眼中受害者身上的原版受伤动画：变红并抖动，不造成伤害。本地受害者改为显示边缘色带，镜头不倾斜。
        if (kind == SackGhostEffect.REALM_HIT && victim instanceof LivingEntity living && victim != client.player) {
            float direction = source == null ? 0.0F : (float) (Math.atan2(source.getZ() - victim.getZ(),
                    source.getX() - victim.getX()) * MathHelper.DEGREES_PER_RADIAN - 90.0D);
            living.animateDamage(direction);
        }
    }

    /**
     * The private "you cast it" pulse (0..1.15) of the player with entity id {@code playerId}: the strongest of the
     * living effects it owns, each for its first twelve ticks.
     * 实体 id 为 {@code playerId} 的玩家的私有“施放确认”脉冲（0..1.15）：其拥有的存活特效中最强的一个，各自只在最初十二刻有效。
     */
    static float castPulse(int playerId, float partial) {
        float pulse = 0.0F;
        for (Live live : EFFECTS) {
            if (live.owner == playerId) {
                pulse = Math.max(pulse, SackGhostFxRules.feedbackPulse(live.age + partial)
                        * (live.marked ? SackGhostFxRules.MARKED_FEEDBACK : 1.0F));
            }
        }
        return pulse;
    }

    /** The "you were hit" pulse of that player, from the realm hits on it. / 该玩家的“被命中”脉冲，来自落在其身上的里世界命中。 */
    static float hurtPulse(int playerId, float partial) {
        float pulse = 0.0F;
        for (Live live : EFFECTS) {
            if (live.kind == SackGhostEffect.REALM_HIT && live.target == playerId) {
                pulse = Math.max(pulse, SackGhostFxRules.feedbackPulse(live.age + partial)
                        * (live.marked ? SackGhostFxRules.MARKED_FEEDBACK : 1.0F));
            }
        }
        return pulse;
    }

    static void tick(MinecraftClient client) {
        if (world != client.world) {
            clear();
            world = client.world;
        }
        ClientWorld level = world;
        if (level == null || !SackGhostFxClock.viewerPlays()) {
            clear();
            return;
        }
        // Dropping an effect whose entity died or is gone does not wait for the clock; no life is spent while paused.
        // 实体死亡或消失时丢弃特效不依赖时钟；暂停期间不消耗任何寿命。
        EFFECTS.removeIf(live -> dead(live.sourceEntity) || dead(live.targetEntity)
                || dead(level.getEntityById(live.owner)) || dead(level.getEntityById(live.target))
                || SackGhostFxRules.orphaned(live.age, live.owner >= 0 && level.getEntityById(live.owner) == null
                || SackGhostFxRules.followsTarget(live.kind) && level.getEntityById(live.target) == null));
        if (!SackGhostFxClock.running()) {
            return;
        }
        EFFECTS.removeIf(live -> SackGhostFxRules.expired(++live.age, live.duration));
    }

    /** Drops every effect (world change, disconnect, round end). / 丢弃所有特效（世界切换、断线、对局结束）。 */
    static void clear() {
        EFFECTS.clear();
        world = null;
    }

    private static boolean dead(@Nullable Entity entity) {
        return entity != null && (entity.isRemoved() || entity instanceof LivingEntity living && !living.isAlive()
                || entity instanceof PlayerEntity player && !GameFunctions.isPlayerAliveAndSurvival(player));
    }

    /** The particle setting as a detail level: 2 all, 1 decreased, 0 minimal. / 粒子设置对应的细节等级：2 全部，1 减少，0 最少。 */
    static int detail() {
        ParticlesMode mode = MinecraftClient.getInstance().options.getParticles().getValue();
        return mode == ParticlesMode.ALL ? 2 : mode == ParticlesMode.DECREASED ? 1 : 0;
    }

    private static Vec3d position(Entity entity, float partial) {
        return new Vec3d(MathHelper.lerp(partial, entity.prevX, entity.getX()),
                MathHelper.lerp(partial, entity.prevY, entity.getY()),
                MathHelper.lerp(partial, entity.prevZ, entity.getZ()));
    }

    /** {@code WorldRenderEvents.AFTER_ENTITIES}: into the world's own entity buffers. / 写入世界自身的实体缓冲。 */
    static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld level = world;
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (level == null || level != client.world || EFFECTS.isEmpty() || matrices == null || consumers == null
                || !SackGhostFxClock.playable()) {
            return;
        }
        int detail = detail();
        int budget = SackGhostFxRules.renderBudget(detail);
        float partial = SackGhostFxClock.partial(context.tickCounter().getTickDelta(false));
        Vec3d camera = context.camera().getPos();
        // Newest first, so long attachments cannot use up a small budget and swallow a hit that has just landed.
        // 最新的优先：长时间附着的特效不会占满较小的预算而吞掉刚发生的命中。
        for (int index = EFFECTS.size() - 1; index >= 0 && budget > 0; index--) {
            Live live = EFFECTS.get(index);
            boolean onTarget = SackGhostFxRules.followsTarget(live.kind);
            Entity attached = level.getEntityById(onTarget ? live.target : live.owner);
            Vec3d center = (onTarget || SackGhostFxRules.followsOwner(live.kind)) && attached != null
                    ? position(attached, partial) : live.origin;
            double distance = camera.squaredDistanceTo(center);
            int range = SackGhostFxRules.cullRange(live.kind, detail);
            if (distance > (double) range * range || context.frustum() != null
                    && !context.frustum().isVisible(new Box(center, center).expand(live.radius + 3.0D))) {
                continue;
            }
            budget--;
            float age = live.age + partial;
            matrices.push();
            matrices.translate(center.x - camera.x, center.y - camera.y, center.z - camera.z);
            renderEffect(level, live, attached, matrices, consumers, age,
                    SackGhostFxRules.progress(age, live.duration), SackGhostFxRules.fade(age, live.duration),
                    SackGhostFxRules.detailAt(detail, distance), partial);
            matrices.pop();
        }
    }

    private static void renderEffect(ClientWorld level, Live live, @Nullable Entity attached, MatrixStack matrices,
                                     VertexConsumerProvider consumers, float age, float progress, float fade,
                                     int detail, float partial) {
        float time = SackGhostFxClock.time(partial);
        float yaw = attached instanceof LivingEntity living
                ? MathHelper.lerpAngleDegrees(partial, living.prevBodyYaw, living.bodyYaw) : live.echo.yaw();
        switch (live.kind) {
            case PUSH -> push(live, matrices, consumers, age, progress, fade, detail);
            case REALM_HIT -> realmHit(live, attached, matrices, consumers, age, progress, fade, detail);
            case VEIL -> {
                // A ground ring and up to four giant hands slowly circling it. / 地面环与至多四只缓慢环绕的巨手。
                SackGhostInk.ring(matrices, consumers, live.radius, 0.04F, 0.15F, fade * 0.5F, detail);
                for (int i = 0; i < detail * 2; i++) {
                    float angle = i * MathHelper.TAU / (detail * 2) + age * 0.015F;
                    matrices.push();
                    matrices.translate(MathHelper.cos(angle) * live.radius, -0.4F, MathHelper.sin(angle) * live.radius);
                    SackGhostInk.hand(matrices, consumers, time, 0.9F, fade * 0.65F, 1.1F);
                    matrices.pop();
                }
            }
            case ECHO_DEPART -> {
                // The caster's skin left behind, half transparent and trembling, with the ghost's shadow in it.
                // 留在原地的施放者皮肤，半透明并轻微颤动，其中叠着厉鬼的影子。
                matrices.translate(MathHelper.sin(time * 0.2F) * 0.018F, 0.0F, 0.0F);
                SackGhostSkinFigure.render(live.echo, matrices, consumers, 0xB000B0, fade * 0.5F, 0.0F);
                if (detail > 0) {
                    matrices.translate(0.06F, 0.0F, 0.03F);
                    SackGhostInk.ghost(matrices, consumers, 0x700070, time, yaw, 0.0F, 1.0F, fade * 0.18F, 0.0F, 0.0F);
                }
            }
            case ECHO_RETURN -> {
                SackGhostInk.ring(matrices, consumers, live.radius * progress, 0.15F, (1.0F - progress) * 1.3F, fade,
                        detail);
                SackGhostSkinFigure.render(live.echo, matrices, consumers, 0xF000F0, fade * (1.0F - progress), 0.0F);
                if (detail > 0) {
                    SackGhostInk.shards(matrices, consumers, age, progress, fade, detail);
                }
            }
            case WAIL -> {
                // The ghost screams with its head thrown back; the waves stay centred on the caster as it moves.
                // 厉鬼仰头张口尖啸；音浪中心随施放者移动。
                matrices.push();
                matrices.translate(0.0F, 0.15F, 0.0F);
                SackGhostInk.ghost(matrices, consumers, 0xB000B0, time, yaw, -32.0F, 1.15F, fade * 0.8F, 1.0F, 0.3F);
                matrices.pop();
                int waves = detail == 0 ? 1 : detail + 2;
                for (int i = 0; i < waves; i++) {
                    float phase = (age / 24.0F + i / (float) waves) % 1.0F;
                    SackGhostInk.ring(matrices, consumers, Math.max(0.3F, phase * live.radius), 0.5F + phase * 0.35F,
                            0.35F + phase * 0.5F, fade * (1.0F - phase) * 0.55F, detail);
                }
            }
            case PARASITE -> {
                float pressure = parasitePressure(live, attached, age);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-yaw));
                matrices.translate(0.0F, 0.1F + pressure * 0.12F, -0.45F + pressure * 0.2F);
                SackGhostInk.ghost(matrices, consumers, 0x800080, time, 0.0F, 20.0F, 0.7F + pressure * 0.15F,
                        fade * (0.18F + pressure * 0.8F), 0.3F, 0.45F + pressure * 0.5F);
                if (detail > 0) {
                    SackGhostInk.ring(matrices, consumers, 0.4F - pressure * 0.15F, 0.9F, 0.08F,
                            fade * pressure * 0.5F, detail);
                }
            }
            case SEIZE -> {
                Entity owner = level.getEntityById(live.owner);
                Vec3d delta = owner == null || attached == null ? new Vec3d(0.0D, 0.0D, -1.0D)
                        : position(owner, partial).subtract(position(attached, partial));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotation((float) Math.atan2(delta.x, delta.z)));
                matrices.translate(0.0F, 1.0F, 0.1F);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-75.0F));
                SackGhostInk.hand(matrices, consumers, time, Math.min(1.0F, progress * 4.0F), fade, 2.7F);
                // A shadow band from the seized victim towards the caster; the pull itself is the server's alone.
                // 从被抓目标伸向施放者的阴影牵引带；位移本身完全由服务端负责。
                if (detail > 0) {
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(75.0F));
                    float length = (float) Math.min(15.0D, delta.length());
                    SackGhostInk.band(matrices, consumers, -0.09F, 0.0F, 0.0F, 0.09F, 0.0F, length, fade * 0.4F);
                }
            }
            case EFFIGY -> {
                if (live.target >= 0) {
                    Entity target = level.getEntityById(live.target);
                    Vec3d delta = target == null ? Vec3d.ZERO : position(target, partial).subtract(live.origin);
                    float reach = Math.min(1.0F, progress * 3.0F);
                    matrices.translate(delta.x * reach, Math.sin(progress * Math.PI) * 0.6D, delta.z * reach);
                    yaw = (float) (-Math.atan2(delta.x, delta.z) * MathHelper.DEGREES_PER_RADIAN);
                }
                SackGhostInk.ghost(matrices, consumers, 0xA000A0, time, yaw, -15.0F, 1.0F, fade, 0.8F, 1.0F);
                if (detail > 0) {
                    SackGhostInk.shards(matrices, consumers, age, progress, fade, detail);
                }
            }
            case ESCAPE -> {
                if (age < 25.0F) {
                    SackGhostInk.ring(matrices, consumers, age * 0.13F, 0.05F, 0.4F, fade * (1.0F - age / 25.0F),
                            detail);
                }
                if (detail > 0) {
                    SackGhostInk.shards(matrices, consumers, time, (age % 24.0F) / 24.0F, fade * 0.4F, detail);
                }
            }
            case REALM_DEPART, REALM_RETURN -> {
                // Leaving, the mist rises off the body; returning, it sinks back into it.
                // 离体时雾从本体升起；回归时沉回本体。
                float rise = live.kind == SackGhostEffect.REALM_RETURN ? 1.0F - progress : progress;
                SackGhostInk.ring(matrices, consumers, 0.4F + 2.3F * progress, 0.04F, 0.25F, fade * 0.65F, detail);
                matrices.translate(0.0F, rise * 0.5F, 0.0F);
                SackGhostInk.cloud(matrices, consumers, time, 0.85F + rise * 0.25F, fade * 0.8F, detail);
            }
        }
    }

    /**
     * How far the Parasite has grown. StarRailExpress reads the victim's mood on every client; here a client knows
     * only its own mood and, as the Sack Ghost, the synced target line, so: the local victim's own mood, else the Sack
     * Ghost's {@code targetMood} of that victim, else (every other viewer) the share of the Parasite's time that has
     * passed.
     * 寄生体的成长度。StarRailExpress 在每个客户端都读取受害者的心情值；这里客户端只知道自己的心情值，以及作为布袋鬼时同步的目标行，
     * 因此：本地受害者用自己的心情值，否则用布袋鬼对该受害者的 {@code targetMood}，再否则（其他所有观看者）用寄生已经过的时间比例。
     */
    private static float parasitePressure(Live live, @Nullable Entity attached, float age) {
        PlayerEntity viewer = MinecraftClient.getInstance().player;
        if (viewer != null && attached instanceof PlayerEntity victim) {
            if (victim == viewer) {
                return SackGhostFxRules.parasitePressure(PlayerMoodComponent.KEY.get(viewer).getMood());
            }
            SackGhostComponent.TargetMood mood = SackGhostComponent.KEY.get(viewer).targetMood(victim.getId());
            if (mood != null && mood.hasRealMood()) {
                return SackGhostFxRules.parasitePressure(mood.san() / 100.0F);
            }
        }
        return SackGhostFxRules.parasitePressureByTime(age, live.duration);
    }

    /**
     * The Push: a giant face on the ground, a wind wall sweeping outward, streaks and puffs of mist riding it. Even
     * the lowest detail keeps the outline. The knockback is the server's; nothing is simulated here.
     * 推走：地面上的巨大鬼面、向外扫过的风壁，以及随之推进的条纹与雾团。最低细节也保留轮廓。击退由服务端负责，这里不做任何模拟。
     */
    private static void push(Live live, MatrixStack matrices, VertexConsumerProvider consumers, float age,
                             float progress, float fade, int detail) {
        float radius = Math.max(0.4F, live.radius * (1.0F - (1.0F - progress) * (1.0F - progress)));
        SackGhostInk.groundFace(matrices, consumers, Math.min(3.8F, live.radius * 0.65F),
                fade * (1.0F - progress * 0.65F));
        SackGhostInk.ring(matrices, consumers, radius, 0.08F, 0.3F + (1.0F - progress) * 0.95F, fade * 0.85F, detail);
        if (detail > 0) {
            SackGhostInk.ring(matrices, consumers, radius * 0.84F, 0.13F, 0.28F, fade * 0.4F, detail);
        }
        int count = 12 + detail * 8;
        for (int i = 0; i < count; i++) {
            float angle = i * MathHelper.TAU / count;
            float c = MathHelper.cos(angle);
            float s = MathHelper.sin(angle);
            float front = radius * (0.88F + i % 4 * 0.04F);
            float tail = Math.max(0.15F, front - 1.15F);
            float width = 0.07F + (1.0F - progress) * 0.06F;
            // Asked for anew each time: a puff in between may have switched the provider's current buffer.
            // 每次重新获取：中间绘制的雾团可能已切换了提供者的当前缓冲。
            VertexConsumer out = consumers.getBuffer(SackGhostInk.LAYER);
            SackGhostInk.quad(out, matrices.peek(), c * tail - s * width, 0.07F, s * tail + c * width,
                    c * front - s * width, 0.07F, s * front + c * width, c * front + s * width, 0.07F,
                    s * front - c * width, c * tail + s * width, 0.07F, s * tail - c * width, 0x651C31, fade * 0.75F);
            SackGhostInk.puff(matrices, consumers, c * front, 0.35F + MathHelper.sin(age * 0.16F + i) * 0.12F,
                    s * front, 0.43F + progress * 0.25F, 0.5F + (1.0F - progress) * 0.24F, angle + age * 0.035F,
                    fade * 0.72F, i % 3 == 0 ? 0x28101A : 0x0B0810);
            if (detail > 0) {
                SackGhostInk.puff(matrices, consumers, c * tail, 0.18F + progress * 0.35F, s * tail, 0.34F, 0.28F,
                        -angle, fade * 0.4F, 0x1B1220);
            }
        }
    }

    /**
     * A realm hit, seen by everyone near: a burst of black and red mist at the victim's chest, three claw slashes
     * facing the camera (a black cut with a red core, brighter when the hit marks) and splinters flying off.
     * 里世界命中，附近所有人可见：受害者胸口爆开的黑红雾团、三道朝向镜头的爪痕（黑色切口带红芯，造成标记时更亮）以及向外飞散的碎片。
     */
    private static void realmHit(Live live, @Nullable Entity target, MatrixStack matrices,
                                 VertexConsumerProvider consumers, float age, float progress, float fade, int detail) {
        float strength = live.marked ? 1.2F : 1.0F;
        float impact = Math.min(1.0F, (age + 1.0F) / 2.0F) * Math.min(1.0F, (live.duration - age) / 5.0F);
        matrices.push();
        matrices.translate(0.0F, target == null ? 1.0F : target.getHeight() * 0.57F, 0.0F);
        int clouds = 6 + detail * 4;
        for (int i = 0; i < clouds; i++) {
            float angle = i * GOLDEN_ANGLE;
            float radius = (0.16F + progress * 0.85F) * strength;
            SackGhostInk.puff(matrices, consumers, MathHelper.cos(angle) * radius,
                    MathHelper.sin(angle * 1.7F) * radius * 0.55F, MathHelper.sin(angle) * radius,
                    (0.32F + progress * 0.12F) * strength, 0.4F, angle + age * 0.035F,
                    impact * (1.0F - progress) * 0.85F, i % 3 == 0 ? 0x64192E : 0x09060D);
        }
        matrices.multiply(MinecraftClient.getInstance().gameRenderer.getCamera().getRotation());
        VertexConsumer out = consumers.getBuffer(SackGhostInk.LAYER);
        MatrixStack.Entry entry = matrices.peek();
        float swipe = Math.min(1.0F, (age + 1.0F) / 3.0F);
        for (int i = -1; i <= 1; i++) {
            float x = i * 0.22F;
            float y = i * 0.07F;
            float half = 0.38F * strength * swipe;
            float endX = x + half * 0.7F;
            float endY = y - half;
            float startX = x - half * 0.7F;
            float startY = y + half;
            SackGhostInk.quad(out, entry, startX - 0.065F, startY, 0.05F, startX + 0.065F, startY, 0.05F,
                    endX + 0.02F, endY, 0.05F, endX - 0.02F, endY, 0.05F, 0x08050C, impact);
            SackGhostInk.quad(out, entry, startX - 0.026F, startY - 0.025F, 0.06F, startX + 0.026F, startY - 0.025F,
                    0.06F, endX + 0.006F, endY, 0.06F, endX - 0.006F, endY, 0.06F, live.marked ? 0xDA3D51 : 0xAF2943,
                    impact * 0.95F);
        }
        int pieces = 6 + detail * 4 + (live.marked ? 4 : 0);
        for (int i = 0; i < pieces; i++) {
            float angle = i * GOLDEN_ANGLE + i % 2 * 0.4F;
            float radius = (0.22F + progress * (0.8F + i % 3 * 0.12F)) * strength;
            float x = MathHelper.cos(angle) * radius;
            float y = MathHelper.sin(angle) * radius;
            float size = (1.0F - progress) * (0.09F + i % 3 * 0.025F);
            SackGhostInk.quad(out, entry, x - size, y, 0.02F, x + size * 0.4F, y + size, 0.02F, x + size,
                    y - size * 1.8F, 0.02F, x - size, y, 0.02F, i % 3 == 0 ? 0x9D2943 : 0x211327,
                    fade * (1.0F - progress));
        }
        matrices.pop();
    }
}
