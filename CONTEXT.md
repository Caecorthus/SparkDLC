# SparkDLC context map

SparkDLC is one Fabric mod for Minecraft 1.21.1 (mod id and only namespace `sparkdlc`) built on Spark-era Wathe and
NoellesRoles. It was created on 2026-11-19 by fusing five add-ons (SparkFactionAPI, SparkStrength, SparkTraits,
SparkWitch, SparkAssist) and then unified into one mod inside; their histories are merged in, so `git log --follow`
and `git blame` reach back into each legacy repository. `tools/unify/README.md` records every step of the
unification and the scripts that did it.

## Where things are

Common code is in `src/main/java`, client code in `src/client/java` (every client class sits under `client`), game
tests and the start-up / client audits in `src/gametest`. Packages under `dev.caecorthus.sparkdlc`:

| Area | Packages | Notes |
| --- | --- | --- |
| Start-up and registries | root package: `SparkDLC`, `SparkDlcItems`, `SparkDlcBlocks`, `SparkDlcBlockEntities`, `SparkDlcEntities`, `SparkDlcSounds`, `SparkDlcDataComponents`, `SparkDlcParticles`, `SparkDlcRoles`, `SparkDlcFactions`, `SparkDlcDeathReasons`, `SparkDlcItemGroups`, `SparkDlcComponents`; `client.SparkDLCClient` | One class per entrypoint kind, one registry class per kind. |
| Shared core | `faction` (except `faction.witch`), `round`, `cooldown` (except `cooldown.provider`), `command.admin`, with `mixin.faction`, `mixin.round`, `mixin.cooldown`, `client.round`, `client.mixin.faction` | Factions and native Wathe factions, round end and win rules, settlement, anti-fast-round, lobby map reset, cooldown services. Contract: `faction.api`, `cooldown.api`, `round.settlement.SettlementExclusions`, `round.end.RoundEndRows`, `round.revive.RevivalOffers`. Notes: `docs/core/CONTEXT.md`. |
| Roles | `role.<category>.<role>` (categories `civilian`, `killer`, `neutral`, `jiahao`, `witch`, `special`), `faction.witch`, `skill` (contract `skill.api`), `cooldown.provider`, `item`, `entity`, `block`, `sabotage`, `tablet`, `headset`, `economy`, `viewpoint`, and their `client.*` / `mixin.*` halves | Every role, new or reworked from Wathe / NoellesRoles, with its items, components, payloads, services and client presentation; the active skill framework; sabotage; the tablet. Notes: `docs/roles/CONTEXT.md`. |
| Traits | `trait` (contract `trait.api`), `client.trait`, `mixin.trait`, `client.mixin.trait` | Passive traits: planning, assignment, sync, effects, presentation. |
| Body health | `health`, `health.hitbox`, `client.health`, `client.hud.topleft`, `client.mixin.health`; `command.HealthModeCommand` | The seven body-part health pools of a player (`sparkdlc:body_health`, synced to its owner) and the server-wide switch `sparkdlc:health_mode` (`/sparkdlc:healthMode`, off by default). Storage, display and hit location only: nothing deals damage to a part yet, and kills still go through Wathe unchanged. `health.hitbox` holds the body-part hitboxes: seven boxes with the proportions of the drawn player model that turn with the body and follow its stance (standing, sneaking, seated, crawling, sleeping, the big-headed Childish build, the Pig on all fours), in the body's own frame (`BodyHitboxRules`, pure). They never decide whether a player is hit (each weapon's targeting on the vanilla box still does); `BodyHitboxes.resolve(shooter, target, start, end)` answers which part a hit landed on, lag-compensated like `util.hitscan` through `BodyPoseHistory` (a one-second ring buffer of poses, which also tracks the body yaw the clients draw, `BodyYawRules`). No weapon calls it yet. With F3+B the client draws the part boxes of every player, the one under the crosshair in white (`client.health.BodyHitboxDebugRenderer`). The client draws a standing, front-view figure in the top-left corner (one hollow frame per part, coloured from green to red by the health left, black at zero) and moves Wathe's mood flag (the mood shown as a signed percentage, -100% to 100% of the player's own range, instead of a bar) and the task list into the column right of it; `client.hud.topleft.TopLeftHudLayout` is the one owner of those positions. `./gradlew runHudSnapshot` (dev only, `src/gametest/.../hudsnapshot`) boots a client, fakes a running round and saves real screenshots of that corner to `build/run/hudSnapshot/snapshots`. Neither shared core nor a role feature: the core does not name it and it names no role. |
| Game modes | `gamemode` (`gamemode.dualselect`), `client.gamemode`, `mixin.gamemode` | Wathe game modes the mod adds. Dual select (`sparkdlc:dual_role_murder`, PR #7): a classic murder round whose players first pick between their dealt role and one other role of the same group. When Wathe's STARTING fade is black, a preview runs Wathe's role draw with its hand-out steps skipped (`DualSelectDraw`, the preview guard in the trait plan) and the start is held for 10 s (`GameFunctionsDualSelectHoldMixin`); the real start then runs once and deals the picked roles right after Wathe's forced roles (`MurderGameModeDualSelectMixin`), so kits, traits, history, the welcome, shops and letters only ever see the final role. Who may pick and what they may take: `DualSelectOffers` (ordinary seats only; police, base, third-faction, grouped, paired roles and admin-locked players keep their deal). Neither shared core nor a role feature. |
| Task navigation | `navigation`, `client.navigation`, `mixin.navigation` | Per-round B toggle with owner-only repeating short particle waves, a top RPG target-bearing compass and actual-model target outlines. Loaded-map geometry and task points are shared on the server; per-player requests honour movement, the map's jump rule and door access. A route uses only fixed facts of the map and what the player owns or sees: a door counts by its lock (a vanilla door's kind; a Wathe door's kind, train or room, and its key name) against the player's own keys, Spare Key points, Key Fish and role door abilities, never by whether it is open, jammed or blasted, and a door the Undercover's tomahawk took keeps its lock (`RemovedDoorsWorldComponent`). `NavigationDoorAccess` calls the door listeners' own rules (`CorruptCopRules`, `CorruptCopFeatureService`, `InsiderDoorRules`, `SpareKeyRules`, `FisherKeyFishDoors`) and reads NoellesRoles' private neutral-master-key role set through `mixin.compat.noellesroles.NoellesNeutralMasterKeyRolesAccessor`. Bed occupancy and plate contents count only within 8 blocks of the player, and live changes farther away wake nobody's navigation. Valid routes survive door swings and changes elsewhere; block and chunk events outside the play area (grown by 2 blocks horizontally, 3 vertically) are ignored, and a running search is never cancelled by an unrelated change: its finished route is checked once (changes recorded on it, door access) before it is shown. Nearer same-task points are assessed in the background with stable distance savings. Work shares one global time budget and eight search contexts, with at most two optional background queries; missing terrain waits for normal loading. Existing food/drink supplies silently remove those tasks from navigation. A failure stops that player's navigation and never escapes into the game event that triggered it. Neither shared core nor a role feature: the core does not name it, and it calls the role door rules directly. |
| Speaking-player HUD | `voice.hud`, `client.hud.voice`, `client.voice` (`SpeakerVoiceReceiver`, `SpeakerAudibility*`), `client.mixin.voice` | A left-side list of the speakers a living player of an active round hears and may identify (`option.sparkdlc.voice_speaker_hud`). The server observes the final per-recipient Simple Voice Chat routing at the lowest priority and sends each listener only apparent identities (disguises applied) it may name: within 85% of the voice range, and for proximity or locational relays (walkie-talkies, Noisemaker) only a speaker seen in the light or a tablet-linked contact; never a psycho-mode, invisible or dead speaker. The client joins that list with audio it actually played (OpenAL gain, Sound Physics Remastered's direct filter when installed) and draws only relationship colours the viewer already sees. |
| Client helpers | `guidebook`, `achievement`, `record`, `ponder`, `config`, `input`, `sound`, `client.settings`, `client.guidebook`, `client.achievement`, `client.ponder`, `client.hud.rolecard` (with `client.mixin.hud.rolecard`) | Guidebook, achievements and match records, the one settings screen (`config/sparkdlc.json`), Ponder scenes, event sound volumes. Their common-side classes are pure data and rules, reached from client code only. Notes: `docs/client-helpers/CONTEXT.md`. |
| Replay | `replay` (contract `replay.api`) | Round replay and its formatters. |
| Networking | `net` (`SparkDlcPackets` + feature registrars), `net.version` (handshake), `net.policy` (`GeneratedPayloadPolicy`), `client.net` | One packet hub, one version handshake; the payload policy is generated from `config/payload-policy/actions.tsv` by `tools/payload_policy.py`. |
| Commands | `command` (`SparkDlcCommands`, `SparkDlcPermissions`) | Every command is registered from `SparkDlcCommands`. |
| Glue to other mods | `compat.noellesroles`, `client.compat.iris`, `mixin.wathe`, `mixin.minecraft`, `mixin.compat`, `voice` | Real compatibility code toward Wathe, NoellesRoles and optional mods. Resources only for Dynamic Surroundings: `src/client/resources/assets/sparkdlc/dsconfigs/tags/item/effects/is_{sword,axe,tool}.json` add items of the mod, Wathe and NoellesRoles to its client tags `dsurround:effects/is_*`, which choose its equip and swing sounds (it reads `assets/<id of a loaded mod>/dsconfigs/tags/...` and merges every file; the file name must be the tag's). |
| Old names | `legacy`, `client.legacy`, `mixin.legacy`, `client.mixin.legacy`; `tools/unify/legacy-ids.tsv` | The only place that knows the names of the five former mods (see below). |

## Contracts of the one mod

- **One namespace, `sparkdlc`.** Every registry id, packet id, component key, role / faction / trait / skill id,
  shop-entry id, command, permission node, lang key, asset and data path and config file name of the mod is under
  `sparkdlc`. The lang files and `sounds.json` are single files under `assets/sparkdlc`. The five former mod ids are
  no namespaces; they stay in `fabric.mod.json` under `provides` (listed in `SparkDlcModule`), so a third-party mod
  asking `isModLoaded("sparkwitch")` still finds SparkDLC. No text shown to a player names a former mod.
- **Old names keep working, in one place.** The compatibility layer maps every name the five mods published to its
  `sparkdlc` name: registry ids (items, blocks, entities, sounds, effects, data components; also through
  `RegistryKey` look-ups), saved component data and private data names, Wathe role lists, attribute modifier ids,
  commands, typed ids and permission nodes (old command roots still run but are hidden from Tab completion), config
  files, achievement statistics, key bindings, debug system properties, and the client settings, which now live in
  one file `config/sparkdlc.json` (older files are carried over once and kept as backups). Each old name is a row of
  `tools/unify/legacy-ids.tsv`. Resource packs and data packs written for the old namespaces are not translated.
  The private names inside saved worlds (NBT keys, item custom-data markers, scoreboard teams, an entity tag) are
  `sparkdlc` names since 2026-11-20; their old names are read through `legacy.LegacyDataNames`. Names that still
  carry an old mod name on purpose (the HTTP `User-Agent` of the team sync, the public classes `SparkFactionApi` and
  `SparkTraitsApi`) are listed in `tools/unify/README.md`.
- **One entry, and its order is behaviour.** `SparkDLC#onInitialize` and `SparkDLCClient#onInitializeClient` are the
  whole start-up, written as an ordered list of named steps. Common side: faction and round services, role-kit
  content, the packet hub, role-kit gameplay, the version handshake, traits, the mod's own role content, roles and
  skills and their gameplay, body health, commands, the creative tab, the registry aliases for old ids, task navigation,
  the speaking-player HUD. Client side: carry-over of old client names, settings / guidebook / achievements, the
  faction and replay client, packets, then role kits, traits and the mod's own roles in the same order as on the common
  side, then task navigation and the speaking-player HUD last. This is the order the five mods used to load in (task
  navigation and the speaking-player HUD came later and are appended), and it must not
  be reordered casually: listeners on one event run in registration order and many are first-wins, the faction policy
  lists are evaluated in registration order, the Role Skill 2 key keeps the first
  handler per role, and voice chat handlers of equal priority run in registration order. `runGameTest
  -PstartupOrderDump=<dir>` (and `runClientAudit` likewise) writes what the start-up registered, in order, so two
  builds can be diffed; the game test `SparkDlcStartupTest` pins the component ids and listener orders.
- **Mixin order is behaviour.** The two configs (`sparkdlc.mixins.json`, `sparkdlc.client.mixins.json`) still list
  their entries in the order the former nine configs had; at equal priority that order is the application order
  (for `@WrapOperation` / `@WrapMethod` the first applied is innermost). Renaming or moving a mixin keeps its entry
  where it is; merging two mixins needs a proof that nothing between their former positions observes the change
  (`tools/unify/README.md`, "One of each" and "No twins").
- **Code calls code, and nothing inside is optional.** Features call each other with compiled calls, directly or
  through a contract package (`faction.api`, `trait.api`, `skill.api`, `cooldown.api`, `replay.api`); there is no
  fallback for a part of the mod being absent. The shared core names no role feature; roles hook it through its
  listener and rule lists. `gradle/verify/layering.gradle` enforces this (`AGENTS.md`, Cross-feature check).
- **Shared resource files.** `assets/minecraft/font/default.json`,
  `data/sparkdlc/tags/item/{bloodthirsty_weapons,throwables,thrust_weapons}.json` and
  `data/wathe/tags/item/guns.json` are single files that several features add entries to.
- **Dependencies.** Wathe and NoellesRoles jars are in `libs/`, pinned by sha256 in `gradle.properties` and checked
  by `verifyUpstreamJars`.

## Verification entry points

See `AGENTS.md` (Verification). The checks are tasks of `gradle/verify/*.gradle`, one script per kind of check and
each task named for what it checks (`verifyMixinConfigs`, `verifyUpstreamMixinSelectors`, `verifyLayering`,
`verifyBlackRavenSeams`, …); `./gradlew verifyAll` runs them all. Notes in the area `CONTEXT.md` files that name a
check refer to these tasks.

## Bringing in new legacy commits

Should a legacy repository still receive commits, `tools/fusion/README.md` explains how to rewrite and merge them
(the history rewrite is deterministic, so it is an ordinary `git merge`). Code from before the unification also has
to be translated to the current layout and names: `tools/unify/` holds the tables (`file-moves.tsv`,
`legacy-ids.tsv`, the rename tables) and `rename_classes.py translate`.
