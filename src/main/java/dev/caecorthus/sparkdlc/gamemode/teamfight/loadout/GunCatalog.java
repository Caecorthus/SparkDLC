package dev.caecorthus.sparkdlc.gamemode.teamfight.loadout;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Every gun an Operator may pick and every attachment each gun takes, as the server sees its gun packs
 * ({@code TeamFightLoadouts.catalog}): launchers (RPGs, grenade launchers) and explosive ammunition mods are already
 * left out, every attachment that is left is unlocked (owner 2026-12-05). Sent with the loadout screen, so the client
 * shows exactly what the server will accept; empty where TACZ is not installed.
 * 干员可以选择的全部枪械以及每把枪能装的全部配件，以服务端所见的枪包为准（{@code TeamFightLoadouts.catalog}）：发射器（RPG、
 * 榴弹发射器）与爆炸弹药改装已被剔除，剩下的配件全部解锁（所有者 2026-12-05）。随配装界面一并发送，客户端展示的正是服务端会接受的
 * 内容；未安装 TACZ 时为空。
 */
public record GunCatalog(List<AttachmentEntry> attachments, List<GunEntry> guns) {

    /** TACZ's tab type of the secondary guns. / 副武器在 TACZ 中的分类。 */
    public static final String PISTOL_TYPE = "pistol";

    private static final int MAX_ATTACHMENTS = 4096;
    private static final int MAX_GUNS = 2048;
    private static final int MAX_TYPE_LENGTH = 32;

    public static final GunCatalog EMPTY = new GunCatalog(List.of(), List.of());

    /** One attachment and the slot it goes in. / 一个配件及其所属槽位。 */
    public record AttachmentEntry(Identifier id, GunSlot slot) {
        public static final PacketCodec<ByteBuf, AttachmentEntry> PACKET_CODEC = PacketCodec.tuple(
                Identifier.PACKET_CODEC, AttachmentEntry::id,
                GunSlot.PACKET_CODEC, AttachmentEntry::slot,
                AttachmentEntry::new);
    }

    /**
     * One gun: TACZ's tab type ({@code pistol, sniper, rifle, shotgun, smg, mg, dmr}, or a pack's own), the bare
     * magazine size, the reserve rounds the mode grants, and the indices into {@link GunCatalog#attachments} of the
     * attachments it takes. A gun is a secondary exactly when its type is {@link #PISTOL_TYPE}.
     * 一把枪：TACZ 的分类（{@code pistol, sniper, rifle, shotgun, smg, mg, dmr}，或枪包自定义的分类）、裸枪弹匣容量、本模式给予的
     * 备弹数，以及它能装的配件在 {@link GunCatalog#attachments} 中的下标。类型为 {@link #PISTOL_TYPE} 的枪即副武器。
     */
    public record GunEntry(Identifier id, String type, int magazine, int reserve, List<Integer> attachments) {
        public static final PacketCodec<ByteBuf, GunEntry> PACKET_CODEC = PacketCodec.tuple(
                Identifier.PACKET_CODEC, GunEntry::id,
                PacketCodecs.string(MAX_TYPE_LENGTH), GunEntry::type,
                PacketCodecs.VAR_INT, GunEntry::magazine,
                PacketCodecs.VAR_INT, GunEntry::reserve,
                PacketCodecs.VAR_INT.collect(PacketCodecs.toList(MAX_ATTACHMENTS)), GunEntry::attachments,
                GunEntry::new);

        public boolean secondary() {
            return PISTOL_TYPE.equals(type);
        }
    }

    public static final PacketCodec<ByteBuf, GunCatalog> PACKET_CODEC = PacketCodec.tuple(
            AttachmentEntry.PACKET_CODEC.collect(PacketCodecs.toList(MAX_ATTACHMENTS)), GunCatalog::attachments,
            GunEntry.PACKET_CODEC.collect(PacketCodecs.toList(MAX_GUNS)), GunCatalog::guns,
            GunCatalog::new);

    public GunCatalog {
        attachments = List.copyOf(attachments);
        guns = List.copyOf(guns);
    }

    public @Nullable GunEntry gun(Identifier id) {
        for (GunEntry gun : guns) {
            if (gun.id().equals(id)) {
                return gun;
            }
        }
        return null;
    }

    /** Whether {@code gun} takes {@code attachment} in {@code slot}. / {@code gun} 的 {@code slot} 槽能否装 {@code attachment}。 */
    public boolean allows(GunEntry gun, GunSlot slot, Identifier attachment) {
        for (int index : gun.attachments()) {
            if (index >= 0 && index < attachments.size()) {
                AttachmentEntry entry = attachments.get(index);
                if (entry.slot() == slot && entry.id().equals(attachment)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The attachments {@code gun} takes in {@code slot}, in catalog order. / {@code gun} 的 {@code slot} 槽能装的配件，按目录顺序。 */
    public List<AttachmentEntry> attachmentsFor(GunEntry gun, GunSlot slot) {
        List<AttachmentEntry> fitting = new java.util.ArrayList<>();
        for (int index : gun.attachments()) {
            if (index >= 0 && index < attachments.size() && attachments.get(index).slot() == slot) {
                fitting.add(attachments.get(index));
            }
        }
        return fitting;
    }
}
