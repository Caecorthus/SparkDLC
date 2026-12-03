package dev.caecorthus.sparkdlc.mixin.health;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Vanilla's protected {@code LivingEntity.playHurtSound(DamageSource)}, the hurt sound {@code LivingEntity.damage}
 * plays for a hit it shows. On a server player it goes to every player around but the victim, whose own client plays
 * it from the hurt packet; it asks {@code getHurtSound}, so whatever replaces a player's hurt sound (the Pig trait)
 * still does. Called by {@code health.BodyHurt} for a hit that lands on the body-health pool without going through
 * {@code damage}.
 * 原版受保护的 {@code LivingEntity.playHurtSound(DamageSource)}：{@code LivingEntity.damage} 为其表现的受击播放的受击音。对服务端
 * 玩家而言，它发给周围除受害者之外的每名玩家，受害者自己的客户端则由受击数据包播放；它询问 {@code getHurtSound}，因此替换玩家受击音的
 * 东西（猪特质）照样生效。由 {@code health.BodyHurt} 为不经过 {@code damage} 而落到部位血量池上的受击调用。
 */
@Mixin(LivingEntity.class)
public interface LivingEntityHurtSoundInvoker {
    @Invoker("playHurtSound")
    void sparkdlc$playHurtSound(DamageSource source);
}
