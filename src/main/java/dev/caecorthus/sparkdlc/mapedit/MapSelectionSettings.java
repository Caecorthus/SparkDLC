package dev.caecorthus.sparkdlc.mapedit;

import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/** Per-ID overrides travel with the map. An absent entry inherits the lobby default. */
public final class MapSelectionSettings {
    private static final String KEY = "sparkdlc_selection";
    private static final int MAX_PER_KIND = 1024;

    public enum Kind {
        ROLE("roles", "role", "GameSettings", "DisabledRoles"),
        TRAIT("traits", "trait", "TraitSettings", "DisabledTraits");

        final String key, legacyKind, component, disabled;
        Kind(String key, String legacyKind, String component, String disabled) {
            this.key = key;
            this.legacyKind = legacyKind;
            this.component = component;
            this.disabled = disabled;
        }
    }

    public enum Choice { INHERIT, ENABLED, DISABLED }

    public record TraitOption(Identifier id, String nameTranslationKey, int color) { }

    // The trait feature owns its registry, persisted keys and live sync.
    public record Traits(Supplier<List<TraitOption>> options, Function<ServerWorld, NbtCompound> snapshot,
                         BiConsumer<ServerWorld, NbtCompound> initialize,
                         BiConsumer<ServerWorld, Map<Identifier, Boolean>> update) { }

    private static Traits traits;
    private static BiFunction<String, String, String> canonical = (id, kind) -> id;

    public static void register(Traits access, BiFunction<String, String, String> canonicalId) {
        traits = access;
        canonical = canonicalId;
    }

    public static List<TraitOption> traits() { return traits.options().get(); }

    /** Wraith is enabled for conversion, never for the initial draw. */
    public static boolean configurable(dev.doctor4t.wathe.api.Role role) {
        return !WatheRoles.SPECIAL_ROLES.contains(role) || role.identifier().equals(Identifier.of("sparkdlc", "wraith"));
    }
    public static NbtCompound traitSnapshot(ServerWorld world) { return traits.snapshot().apply(world); }

    public static void initializeTraits(ServerWorld lobby, ServerWorld arena, NbtCompound mapConfig) {
        NbtCompound snapshot = traitSnapshot(lobby);
        applyToComponent(mapConfig, Kind.TRAIT, snapshot);
        traits.initialize().accept(arena, snapshot);
    }

    /** Only public selection settings belong in the lobby file, never rosters or round state. */
    public static NbtCompound lobbyDefaults(ServerWorld world, NbtCompound patch) {
        NbtCompound result = new NbtCompound();
        var game = GameWorldComponent.KEY.get(world);
        for (var role : WatheRoles.ROLES) {
            if (!configurable(role)) continue;
            Choice choice = choice(patch, Kind.ROLE, role.identifier());
            if (choice == Choice.INHERIT) choice = game.isRoleEnabled(role) ? Choice.ENABLED : Choice.DISABLED;
            set(result, Kind.ROLE, role.identifier(), choice);
        }
        Set<String> disabled = new LinkedHashSet<>();
        for (NbtElement value : traitSnapshot(world).getList(Kind.TRAIT.disabled, NbtElement.STRING_TYPE)) {
            disabled.add(value.asString());
        }
        for (TraitOption trait : traits()) {
            Choice choice = choice(patch, Kind.TRAIT, trait.id());
            if (choice == Choice.INHERIT) choice = disabled.contains(trait.id().toString()) ? Choice.DISABLED : Choice.ENABLED;
            set(result, Kind.TRAIT, trait.id(), choice);
        }
        return result;
    }

    public static void applyLobby(ServerWorld world, NbtCompound patch) {
        if (!patch.contains(MapEditConfig.KEY_MAP_CONFIGURATION)) return;
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        for (var role : WatheRoles.ROLES) {
            if (!configurable(role)) continue;
            Choice choice = choice(patch, Kind.ROLE, role.identifier());
            if (choice == Choice.INHERIT) continue;
            boolean enabled = choice == Choice.ENABLED;
            if (game.isRoleEnabled(role) != enabled) game.setRoleEnabled(role, enabled);
        }
        Map<Identifier, Boolean> changes = new java.util.LinkedHashMap<>();
        for (TraitOption trait : traits()) {
            Choice value = choice(patch, Kind.TRAIT, trait.id());
            if (value != Choice.INHERIT) changes.put(trait.id(), value == Choice.ENABLED);
        }
        if (!changes.isEmpty()) traits.update().accept(world, changes);
    }

    private MapSelectionSettings() { }

    private static NbtCompound settings(NbtCompound root) {
        return root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).getCompound(KEY);
    }

    public static Choice choice(NbtCompound root, Kind kind, Identifier id) {
        NbtCompound entries = settings(root).getCompound(kind.key);
        if (!entries.contains(id.toString(), NbtElement.BYTE_TYPE)) return Choice.INHERIT;
        return entries.getBoolean(id.toString()) ? Choice.ENABLED : Choice.DISABLED;
    }

    public static void set(NbtCompound root, Kind kind, Identifier id, Choice choice) {
        NbtCompound config = MapEditConfig.configuration(root);
        if (!config.contains(KEY, NbtElement.COMPOUND_TYPE)) config.put(KEY, new NbtCompound());
        NbtCompound settings = config.getCompound(KEY);
        if (!settings.contains(kind.key, NbtElement.COMPOUND_TYPE)) settings.put(kind.key, new NbtCompound());
        NbtCompound entries = settings.getCompound(kind.key);
        if (choice == Choice.INHERIT) entries.remove(id.toString());
        else entries.putBoolean(id.toString(), choice == Choice.ENABLED);
    }

    /** Import disabled IDs from a legacy archive exactly once; an explicit empty group is intentional. */
    public static void adoptLegacy(NbtCompound metadata, NbtCompound document) {
        if (document.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).contains(KEY, NbtElement.COMPOUND_TYPE)) return;
        for (Kind kind : Kind.values()) {
            for (NbtElement value : metadata.getCompound(kind.component).getList(kind.disabled, NbtElement.STRING_TYPE)) {
                Identifier id = Identifier.tryParse(canonical.apply(value.asString(), kind.legacyKind));
                if (id != null) set(document, kind, id, Choice.DISABLED);
            }
        }
    }

    public static NbtCompound lobbyPatch(NbtCompound base, NbtCompound mine) {
        NbtCompound patch = new NbtCompound();
        mergeFields(base, patch, mine);
        return patch;
    }

    /** Keep legacy lists consistent without turning inherited lobby bans into map overrides. */
    public static void exportOverrides(NbtCompound metadata) {
        adoptLegacy(metadata, metadata);
        if (!metadata.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION).contains(KEY)) return;
        for (Kind kind : Kind.values()) {
            NbtCompound component = metadata.getCompound(kind.component);
            component.put(kind.disabled, new NbtList());
            applyToComponent(metadata, kind, component);
            metadata.put(kind.component, component);
        }
    }

    /** Merge touched IDs only, so editors changing different rows can collaborate. */
    public static NbtCompound mergeFields(NbtCompound base, NbtCompound target, NbtCompound mine) {
        for (Kind kind : Kind.values()) {
            Set<String> ids = new LinkedHashSet<>(settings(base).getCompound(kind.key).getKeys());
            ids.addAll(settings(mine).getCompound(kind.key).getKeys());
            for (String raw : ids) {
                Identifier id = Identifier.tryParse(raw);
                if (id != null && id.toString().equals(raw) && choice(base, kind, id) != choice(mine, kind, id)) {
                    set(target, kind, id, choice(mine, kind, id));
                }
            }
        }
        return target;
    }

    public static boolean valid(NbtCompound root) {
        NbtCompound config = root.getCompound(MapEditConfig.KEY_MAP_CONFIGURATION);
        if (!config.contains(KEY)) return true;
        if (!config.contains(KEY, NbtElement.COMPOUND_TYPE)) return false;
        NbtCompound settings = config.getCompound(KEY);
        for (Kind kind : Kind.values()) {
            if (!settings.contains(kind.key)) continue;
            if (!settings.contains(kind.key, NbtElement.COMPOUND_TYPE)) return false;
            NbtCompound values = settings.getCompound(kind.key);
            if (values.getSize() > MAX_PER_KIND) return false;
            for (String key : values.getKeys()) {
                Identifier id = Identifier.tryParse(key);
                if (id == null || key.length() > 256 || !id.toString().equals(key) || !values.contains(key, NbtElement.BYTE_TYPE)
                        || (values.getByte(key) != 0 && values.getByte(key) != 1)) return false;
            }
        }
        return true;
    }

    /** Maps override the disabled set while leaving all unrelated lobby settings untouched. */
    public static void applyToComponent(NbtCompound document, Kind kind, NbtCompound component) {
        NbtCompound overrides = settings(document).getCompound(kind.key);
        if (overrides.isEmpty()) return;
        Set<String> disabled = new LinkedHashSet<>();
        for (NbtElement value : component.getList(kind.disabled, NbtElement.STRING_TYPE)) disabled.add(value.asString());
        for (String key : overrides.getKeys()) {
            if (!overrides.contains(key, NbtElement.BYTE_TYPE)) continue;
            if (overrides.getByte(key) == 1) disabled.remove(key);
            else if (overrides.getByte(key) == 0) disabled.add(key);
        }
        NbtList result = new NbtList();
        for (String id : disabled) result.add(NbtString.of(id));
        component.put(kind.disabled, result);
    }
}
