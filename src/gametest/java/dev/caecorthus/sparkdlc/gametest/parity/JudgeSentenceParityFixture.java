package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeKillAttribution;
import dev.caecorthus.sparkdlc.role.civilian.judge.JudgeWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

/**
 * The Judge's sentence (attacker side): the attacker is under a 600-tick kill ban (and reveal) in a Judge round of the
 * two players, through the component's saved form (the {@code RevealExpiry} / {@code BanExpiry} keys of the 2026-12-07
 * rework; the old single {@code SentenceExpiry} is covered by {@code JudgeSentenceGameTest}); its knife attack is
 * voided in both modes and the ban stands. {@link #close} puts back the Judge state it found.
 * 法官的判决（攻击方）：通过组件的存档形式（2026-12-07 重做后的 {@code RevealExpiry} / {@code BanExpiry} 键；旧的单一
 * {@code SentenceExpiry} 由 {@code JudgeSentenceGameTest} 覆盖），在由这两名玩家组成的法官回合中让攻击者处于 600 刻的禁杀（及透视）；
 * 其小刀攻击在两种模式下都被判无效，禁杀仍在。{@link #close} 恢复它看到的法官状态。
 */
public final class JudgeSentenceParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerPlayerEntity attacker;
    private @Nullable ServerWorld world;
    private @Nullable NbtCompound before;

    @Override
    public Identifier protection() {
        return JudgeKillAttribution.SENTENCE_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the sentence binds the attacker");
        this.attacker = attacker;
        world = victim.getServerWorld();
        JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(world);
        if (before == null) {
            before = new NbtCompound();
            judge.writeToNbt(before, world.getRegistryManager());
        }
        NbtCompound tag = new NbtCompound();
        tag.putUuid("Match", UUID.nameUUIDFromBytes("sparkdlc-gametest-parity-judge".getBytes(StandardCharsets.UTF_8)));
        NbtList players = new NbtList();
        NbtCompound sentenced = new NbtCompound();
        sentenced.putUuid("Player", attacker.getUuid());
        sentenced.putLong("RevealExpiry", world.getTime() + 600L);
        sentenced.putLong("BanExpiry", world.getTime() + 600L);
        players.add(sentenced);
        NbtCompound other = new NbtCompound();
        other.putUuid("Player", victim.getUuid());
        other.putLong("RevealExpiry", 0L);
        other.putLong("BanExpiry", 0L);
        players.add(other);
        tag.put("Players", players);
        judge.readFromNbt(tag, world.getRegistryManager());
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return attacker != null && JudgeWorldComponent.KEY.get(victim.getServerWorld()).isSentenced(attacker.getUuid());
    }

    @Override
    public void close() {
        if (world != null && before != null) {
            JudgeWorldComponent judge = JudgeWorldComponent.KEY.get(world);
            judge.readFromNbt(before, world.getRegistryManager());
            judge.sync();
        }
        before = null;
    }
}
