# SparkDLC Core Context: Factions, Rounds, Cooldowns and Shared Services

This glossary describes the runtime contract vocabulary used by code and tests.

- **Base faction**: the faction declared by a Wathe `Role` mapping. It does not
  include player state, temporary traits, or registered effective-faction
  resolvers.
- **Effective faction**: the player-aware faction after the base faction passes
  through all registered resolvers in registration order.
- **Custom faction**: a faction registered through `SparkFactionApi` rather than
  one of the native Wathe faction buckets.
- **Native Wathe faction**: a custom faction that is also a real constant of
  Wathe's `dev.doctor4t.wathe.api.Faction` enum. SparkFactionAPI appends the
  constant at the end of `Faction`'s static initializer from a
  `sparkdlc:native_wathe_factions` declaration in some mod's
  `fabric.mod.json`. The built-ins (`wathe:none/civilian/killer/neutral`) are
  not native custom factions.
- **Third faction**: a faction whose Wathe `Faction` constant is not one of the
  built-ins NONE, CIVILIAN, KILLER or NEUTRAL (`FactionCategory.THIRD_FACTION`).
  Today that is exactly the native Wathe factions. A non-native custom faction
  whose roles sit in a Wathe bucket (SparkWitch's Murderous Witch, NEUTRAL) takes
  that bucket's category and is not a third faction.
- **Third-faction draw**: SparkFactionAPI's per-round pass that deals at most one
  third faction's lineup (`ThirdFactionLineup`), right before Wathe's neutral
  pass. **Present members** are the roles of a third faction that players
  already hold when the draw runs (admin-forced roles and anything an earlier
  pass dealt).
- **Bound role**: a role that SparkFactionAPI did not register (for example a
  NoellesRoles role) attached by role id to a registered custom faction with
  `SparkFactionApi.bindRoleFaction`.
- **Neutral-aligned**: `SparkFactionApi.isNeutralAligned(Role)`; the role's
  Wathe faction is NEUTRAL, or is the constant of a native faction whose
  definition has `neutralAligned(true)`. It is the test for the "neutral perks"
  that native factions keep after `Role#isNeutral` became false for them.
- **Policy `null`**: abstention, not denial. Evaluation continues or falls back
  through the registered policy chain before capability or native fallback.
- **Registration order**: the order in which downstream integrations register
  resolvers or policies. It is observable public behavior.
- **Adapter**: a mixin, component hook, or networking hook that locates an
  external lifecycle seam and delegates decisions to an owning internal rule.
- **Downstream consumer**: a mod that compiles against classes in `api/`.
  Identifier references or optional metadata alone do not make a Java consumer.
- **Replay role timeline**: the per-player role history of one match, built from
  Wathe's opening `role_assigned` snapshot plus `sparkdlc:role_changed`
  events. A replay line shows the role held immediately before its event.
- **Role-change cause**: an identifier attached through
  `SparkReplayApi.withRoleChangeCause`; it selects the optional replay suffix key
  `replay.sparkdlc.role_changed.cause.<ns>.<path>[.by]`.
- **Match record payload**: the structured, non-display copy of one finished
  Wathe `MatchRecord` (`MatchRecordSnapshot`: event `seq`, `type`, `tick` since
  the match start, and Wathe's NBT `data`), pushed to clients at round end and
  read on the client through `client.record.SparkMatchRecordClient.latest()`.
- **Kill-start snapshot**: the victim's and killer's role, effective faction,
  psycho state, the killer's main-hand item and the feet-to-feet distance, read
  when `GameFunctions.killPlayer` starts and written onto that kill's Wathe
  `death` record. "Kill start" is before every HEAD injector and before Wathe
  clears psycho mode or any mod changes roles.
- **Achievement record events**: the namespaced match-record events
  `sparkdlc:psycho`, `sparkdlc:consume` and
  `sparkdlc:income` plus the extra `death` fields, written for
  SparkAssist's local achievements. They have no replay formatter, so the
  replay never shows them.
- **Match income**: the coins a player gained in one match through Wathe
  `PlayerShopComponent#addToBalance` on the server, i.e. the sum of the positive
  actual balance changes (after − before) of those calls. Starting money and
  other `setBalance` writes are not income.
- **Hidden equipment registration**: an item-identity registration through
  `compat/noellesroles/NoellesHiddenEquipmentRegistry`. The RETURN handler of
  `mixin/compat/noellesroles/HiddenEquipmentHelperMixin` adds registered items to NoellesRoles' existing held-item
  hiding path.
- **Limited inventory second row**: player-inventory main slots 27-35, shown
  directly above the hotbar in Wathe's `LimitedInventoryScreen`. Main slots
  9-26 stay hidden storage for add-ons. "In the limited inventory" means alive,
  survival, and Wathe `TrainWorldComponent#hasHud`, the same condition under
  which Wathe swaps in that screen.
- **Settlement exclusion**: a role registered through
  `round/settlement/SettlementExclusions` whose holders never count as a living
  player for round settlement in any mod (killer win checks, SparkTraits Last
  Stand and Final Moment thresholds, neutral "last one alive" wins). It is a
  classification read by each settlement point; it changes no win rule, event or
  alive state by itself. A **conditional settlement exclusion** is the same
  classification for a role whose holders are excluded only while the owner's
  per-player condition holds (SparkWitch's Charon without a running Soul
  Moment).
- **Forced cooldown**: a cooldown imposed on a player by another feature (penalty,
  aura, debuff) through `cooldown/api/ForcedCooldowns`, covering both
  registered role-skill stores (`RoleSkillCooldownStore`) and vanilla item
  cooldowns on carried items. A `CooldownSlot` is a read-only snapshot; writes
  re-read the live value. Absolute deadlines use `RoleSkillCooldownStore.remainingUntil(readyTick, now)`
  for the role and its forced store; the caller supplies the world clock.
- **Anti-fast-round safe time**: an opt-in window of N seconds, set with
  `/sparkdlc antifastround`, that opens at Wathe
  `GameEvents.ON_FINISH_INITIALIZE` and closes on time, at `ON_FINISH_FINALIZE`,
  or when an administrator disables the feature. It applies to players alive in
  a running round who are not creative or spectators: item use (right-click use,
  item-on-block, item-on-entity), payload-fired item uses, and the role-skill
  C2S payloads listed in `AntiFastRoundRules.BLOCKED_PAYLOADS` are refused, and
  their entity attacks are cancelled before default-phase listeners run, so hits
  deal no knockback. Bare-hand block use, bare-hand use of non-player entities, and the
  shop stay allowed. The N seconds count from the end of Wathe's ~3 s fade-in
  (the lock already holds during it). Notices use the action bar because Wathe
  hides chat in-game. Clients stay locked until the server's close sync arrives.
- **Map trait settings**: `MapSelectionSettings` applies overrides to a `TraitWorldComponent.selectionSnapshot`.
  `initializeArenaSelection` loads that copy into the arena (clearing transient round state). Live lobby edits
  use `applyLiveSelectionChanges` instead: only changed toggles sync and round state survives.
- **Shared lobby and published arenas**: `round/mapreset/slime/SlimeMaps` keeps voting and countdown in the
  overworld and locks its ready-area roster at full black. The lobby asks the game modes' `SlimeRuntimeAccess.registerStartHold`
  rules each tick with the frozen match copy's settings. During previews `DrawPreview.assignLobbyLocks` seats
  players still in the lobby before Wathe looks up forced players in the empty copy and clears its selector.
  `OpeningLocks` reserves those requests when boarding starts. Later locks are for the next round, even when the
  same role is requested again. The draw sees only the reserved roles and skills; a cancelled opening or an absent
  player keeps unused reservations unless replaced. All three modes plan traits and Conscience compensation before
  showing any faction. If the last non-Conscience killer leaves, a fresh boarding replaces the abandoned one.
  `OpeningPositions` separates overlapping players before
  the lobby hold and reserves distinct entries in the play area, using room spawns or the absolute spawn first,
  then nearby standing space. If either area cannot fit the roster, the start is cancelled before transfer.
  Roomless maps keep these positions; Wathe still assigns rooms on maps that have them. The copy stays
  INACTIVE until the opening releases: only then does `SlimeMaps.dispatch` transfer the roster, activate the copy
  and start the round in the same tick. A reconnect or late arrival is outside the locked roster. Finalization
  returns players to the same lobby; mid-round joins spectate. `SharedLobbyConfig` persists the public ready area
  separately from match geometry. `mapedit` supplies shared editing copies, automatically persisted drafts
  and explicit atomic publication; existing matches retain their original archive pins. `sparkdlc.command.map.edit`
  controls the command, editing sessions, task points and publication. Only an unset node falls back to the admin
  check. Shared lobby writes, voting switches, imports, repairs and source maintenance still require admin access.
  Templates use only `.sparkmap` v2 (2 MiB Zstd frames, dense index, container SHA-256 and entry CRC32).
  Anvil input is captured directly; old container readers and automatic migrations have been removed. Map positions are absolute.
  - **Random structures** (`mapedit.MapStructures`, `slime.MapStructureAssembly`): only a map carrying
    `MapConfiguration.sparkdlc_structures.slots` draws during PREPARING, once per fresh match copy. Each slot
    has a name, target minimum `x/y/z`, size `sx/sy/sz` and weighted `variants` (name, workshop minimum `x/y/z`,
    `weight` 0–10000). Targets are disjoint and inside the play area. Source volumes are outside it, in the same
    archived terrain; placing a task block or binding a door there uses the ordinary editing tools. The editor
    navigates by server-resolved indices and merges weights only. A confirmed preview replaces the reserved
    destinations in the editing copy, never the workshop. Store each room's landings in its source variants and
    give it an explicit per-draw capacity. Only drawn points translate to match coordinates. Wathe receives the
    resolved room list before boarding. Ordinary maps have no pools and keep absolute arena spawns.
  - **Random tick speed**: vanilla `/gamerule` reads the overworld, but each copy ticks with its own rules.
    `NativeSlimeWorld` applies `MapConfiguration.sparkdlc_rules.random_tick_speed` on match activation and during
    editor simulation. Zero disables random ticks; clearing the field restores the template's original speed.
    Paused editing always uses zero in memory only. Publishing never replaces the original speed with a preview.
  - **Restoring the last vote**: `SlimeMaps.resume` takes up Wathe's saved selection at server start. Imported maps
    register later, so the first `SlimeMapImports` scan calls `SlimeMaps.restoreSelection` again after catalog
    recovery, only if no map was selected in the meantime. Normal playability and voting gates still apply.
  - **A map that cannot host a round never holds the lobby.** A map is out of the vote while it has no template
    (`MapControl.PREPARING_REASON`), failed to capture, load or start (`FAILED_REASON`) or fails the editor's
    validation (`INCOMPLETE_REASON`, and it is closed like an unconfigured import): `SlimeMaps.voteBlock`, installed
    as `MapControl.playabilityGate`. When the selected map becomes one, `SlimeMaps.reopenVote` opens a vote without
    it as soon as the lobby is idle, a participant is online and another map is votable; until then it stays the
    nominal selection so a retry or a publish resumes by itself. A round start that throws takes everyone back to
    the lobby reset; the second in a row fails the map. Players get one plain line; causes go to the log and to
    online holders of the admin node only.
  - **Manual starts**: `StartCommandMapResetMixin` scopes both spellings of `/wathe start` to Wathe's synchronous
    command execution. `SlimeMaps` keeps the explicit mode on the accepted request through map preparation and
    boarding. A second start command during preparation or boarding fails without changing that request. Auto-start
    and the horn still use the map's mode over the lobby's over the requested one. Round length rules are unchanged.
  - **Rounds initialise only in match copies.** `SlimeMaps.interceptInitialize` lets Wathe's `initializeGame` run
    for the copy being dispatched and nowhere else: a STARTING status in the lobby without a pending start, in a
    legacy map dimension or in an editing copy is put back to INACTIVE. A start without enough ready players is
    refused in `interceptStart` with Wathe's own notice, because Wathe's own count includes players in tool mode.
    At SERVER_STOPPING a running round is finalized (`GameFunctions.finalizeGame`) before its copy is disposed, and
    no vote is opened.
  - **Map props are scenery during a round** (`round/interaction/MapInteractionLock`, 2026-12-14). A playing player
    (not creative, not spectator, a running round, never an editing copy) cannot use blocks that hold items or open a
    screen, flower pots, berry plants, item frames, armor stands, merchants, allays, inventory vehicles or a mount's
    inventory, and cannot strike decorations; lecterns and every block of the game's own namespaces stay usable. A
    locked block only loses its own use: `mixin.round.interaction.MapInteractionLockMixin` answers the block state's
    two use entry points on both sides (`SKIP_DEFAULT_BLOCK_INTERACTION` / `PASS`), so the held item still runs, as
    the decorated-pot seams of the role items need; never a `UseBlockCallback` FAIL, which ends the whole
    right-click. A click on a Wathe ornament is judged by the block behind it. Entities go through the Fabric use and
    attack callbacks; `HorseInventoryLockMixin` closes `ServerPlayerEntity.openHorseInventory` (camels included).
  - **What counts as an edit of an editing copy** (2026-12-14). `SlimeMapEdits.markWorldChanged` is what makes a
    copy unsaved, and autosave, the recovery copy on leave and disposal all depend on it. A block write counts only
    inside an editor's ledger scope (`MapEditChangeLedger.attributes`) or while the copy runs its environment: the
    world moving by itself is no edit. Everything an editor does without such a write must mark by itself:
    accepted uses, container clicks, entity use and attack, typed commands (every command but the few of
    `mapedit.MapNeutralCommands`; marked without a ledger scope, so "Discard my changes" never undoes a `/fill`),
    the vanilla edit packets (`ServerPlayNetworkHandlerMapEditMixin`: signs, command and structure blocks, jigsaws,
    beacons, the crafter, screen buttons) and a feature's own confirm packet (`round.mapreset.api.MapEditScreenEdits`:
    vending machine, neon pillar, minigame quest). A new editor-facing packet that changes a copy calls it too.
  - **Legacy maps, once, at first capture** (`slime/LegacyMapMigration`): the capture waits for the source to be
    INACTIVE, runs Wathe's own `tryResetTrain` paste on it when a reset template is configured (chunks held by a
    ticket, 60 s wall clock, three attempts, then captured as it stands with a warning), and derives the absolute
    match spawn of a map without rooms from the legacy spawn or ready area moved by `playAreaOffset`. The captured
    configuration then passes `MapEditValidation` or the map is closed as needing configuration
    (`/sparkdlc slimeMap status` names the problems). A template captured before this existed is migrated in memory
    when its match copy is created and validated when it is prepared.
  - **Nobody stays in a legacy map dimension**: a join inside one is routed to the lobby two ticks later
    (`SlimeMaps.joined`), a converted source is emptied every tick and unloaded once after its first capture.
  - **`sparkdlc/lobby.nbt`** is adopted once from the overworld's existing ready area and spawn when the file has
    never existed (`SharedLobbyConfig.adoptLegacyLobby`): a ready area somebody set, or Wathe's untouched defaults
    when the overworld is itself a registered map. Otherwise (invalid area, or untouched defaults in an overworld
    that is no map) the lobby starts "not configured", so the default train geometry starts no round on a fresh server.
  - **Mixin order that is behaviour**: `sabotage.TrainResetSabotageMixin` (`@WrapMethod tryResetTrain`) must stay
    AFTER `round.mapreset.GameFunctionsMapResetMixin` in `sparkdlc.mixins.json`. The later wrapper is the outer one,
    so the sabotage scan sees the `false` ("done") the map-reset wrapper returns for a managed world without the
    block copy running. Swapped, the scan would sit inside and never run for match copies.
  - The auto-start hold of the lobby is synced (`LobbyMapResetComponent#isAutoStartHeld`) because clients tick their
    own copy of Wathe's countdown. Wathe's join-time inventory wipe no longer runs; what followed it registers with
    `round.mapreset.api.SlimeRuntimeAccess.onJoinInventoryWipe` (the headset slot does).
- **Fog Zone**: `LinkedMapScenes` tracks loaded `noellesroles:fog_zone` blocks outside editor copies. `SceneClimate`
  combines them with imported markers so that adjoining zones share their timers. In a world without imported
  metadata the same `SceneZones` rules run during active rounds only.
- **Fall damage**: `SlimeMaps` captures `MapRules.fallDamageDisabled` at boarding. The map overrides the lobby;
  absent rules leave normal damage in place. `LivingEntityRoundFallDamageMixin` checks only players in an active
  match copy, before landing sounds and before direct fall damage is converted to body damage. On activation
  the environment snapshot carries the effective rule to the local sound hook; late joins receive the same rule.
- **Map environment**: a map's scenery, visibility, fog, ambience and wind/snow presentation, carried by its
  saved draft and published version. Each match keeps the environment of the version it opened. Night fog follows
  the map's day clock. Repeated terrain uses camera-relative chunk offsets for the same fog range as the map.
- **Environment preview**: an administrator's local presentation of an editing copy's map environment,
  with its own playback clock and speed. Preview leaves round status and world simulation unchanged.
- **Scenery source clip**: a selected volume of original terrain in the current map, with a stable identity and
  a place in the repeating sequence. Displaying a clip leaves its source terrain in place.
- **Scenery display center**: the world reference point and horizontal heading around which the clip sequence is shown.
  Forward offset follows that heading; loop length comes from the clip lengths and gaps.
- **Source inspection**: an editor's visit to a clip's original terrain, with scenery presentation suspended locally
  and the previous observation position kept for returning.
- **Editing tools**: the authorized map workbench, compact HUD, picking and previews. Folding with F7
  preserves this mode; explicit tool shutdown completes after the draft save and session exit are acknowledged.
  The editor's lobby HUD previews the map draft's game mode or its inherited lobby value (`MapEditClientState.hudMode`).
  It leaves the live player threshold and the mode seen by everyone else alone.
- **Old rounds** (`round.mapcontrol.LegacyMapMode`, `/sparkdlc slimeMap legacy on|off`, saved in
  `MapControlComponent`): with the switch on, the shared lobby, the Slime arenas and the map editor are off and a
  round starts in the map's own dimension through the legacy reset below; Wathe's vote, start and teleport run
  untouched. Every `SlimeMaps` seam returns early under the flag. The switch is refused in both directions while a
  round is not INACTIVE, a map vote is open or the legacy reset runs, and towards the old rounds also while
  `SlimeMaps.busy` (an editing membership, a publication or reset of an editing copy, a capture being written, an
  import). Switched on at run time, `SlimeMaps.tick` takes the pipeline down at the end of that tick
  (`SlimeMaps.retire`: the SERVER_STOPPING and SERVER_STOPPED steps, then `SharedLobbyConfig.restoreOverworldLobby`
  puts the ready area back onto the overworld); switched off, `SlimeMaps.resume` starts it from nothing and selects
  the map of the last vote, as at SERVER_STARTED. The dimension of a map that has a published template is not
  loaded, so the old rounds' vote lists it as unavailable (`MapControl.OLD_ROUNDS_REASON`), and
  `/sparkdlc mapControl <map> on` skips the template validation there.
  The lobby rules (`round.mapreset.LobbyRules`) are out of force there: `SlimeMaps.retire` drops them, a world save
  does not adopt them, and `SharedLobbyConfig.load` reads them again from the lobby file when the pipeline starts.
- **Preserved legacy reset implementation**: the diff-copy code below runs only under the old rounds
  (`LobbyMapReset.interceptStart`, `tick`, and the narrowed Wathe copy in `GameFunctionsMapResetMixin`);
  the Slime bootstrap does not wire it into managed-arena starts. Its gradual reset restores a map's play area from its Wathe
  reset template (`resetTemplateArea` moved by `resetPasteOffset`) while
  players wait in the lobby. It starts when a game start that Wathe would
  accept (the auto-start countdown reaching zero, `/wathe start` or the train
  horn) finds the world not prepared: the start is deferred, and once the reset
  ends it is replayed with the same mode, effect and time. It ends where
  Wathe's `GameFunctions.tryResetTrain` ends but rewrites only what differs
  (`round.mapreset.MapResetJob`), at most 8 ms of server time per tick:
  it compares every template block with the play area (two all-air chunk
  sections are skipped whole), then rewrites each position whose block state
  differs and every template block entity: all of them cleared and set to
  barriers in reverse order, then all of them set to the template state with
  their block-entity data, full cubes first, block entities next, the rest
  last as in Wathe. It then sends the neighbor updates that reach or leave a
  rewritten position, copies scheduled ticks and discards bodies, items,
  firecrackers and notes. The writes carry `FORCE_STATE` on top of Wathe's
  `NOTIFY_LISTENERS`, so no shape update is sent: a position that already
  equals the template is never touched, hand-set states next to a rewritten
  block survive, and the play area ends equal to the template. Wathe's own
  copy rewrites every block of the template, air included, in four passes,
  which on a large map took minutes and flooded clients with block updates.
  A play area that already equals the template is a successful reset; only a
  template of nothing but barriers fails, as in Wathe. One reset runs at a
  time; other starts are refused while it runs.
- **Closed map**: a map of Wathe's registry disabled in the editor's map-voting settings or with
  `/sparkdlc mapControl <map> off` (node `sparkdlc.command.admin`, op level 2 by default). The command is the
  entry for the console, RCON and command blocks: `/sparkdlc mapControl` alone lists every map with its state,
  `on` / `off` go through the same server call as the editor's packet
  (`MapMaintenanceService.updateVoteAvailability`, then the editor map list is re-broadcast), and a refused `on`
  prints one line per validation reason. `/sparkdlc:mapControl` is its old spelling (a legacy alias).
  Disabled maps never enter a vote or roulette. Logical registration IDs and dimension IDs resolve to
  one closed state stored under the dimension; earlier logical-ID entries are still recognized and cleared on open.
  Opening validates the published template through `SlimeMapImports.validateOpen`; incomplete maps stay registered
  and editable while closed for voting.
- **Prepared map**: a world whose lobby map reset finished and whose reset
  template area and paste offset still equal the ones that reset copied. A
  start on a prepared world goes straight to Wathe, whose start-of-round copy
  is narrowed to one probe block; that copy consumes the state. Anything else
  is not prepared and gets Wathe's original full copy: a failed or aborted
  reset, a template area or paste offset changed since the reset, a narrowed
  copy that asked for a retry, or any `/wathe mapVariables set ...` run outside
  a reset.
- **Round-start empty hand**: `round/start/RoundStartHandGuard`. Wathe hides the round-start items only on the
  client (its client selects hotbar slot 8 when it sees the round running), so until that client's selected-slot
  packet arrived the server kept the lobby slot selected and broadcast whatever the round start had put there as the
  held item (T-0052, "漏刀"). At `ON_FINISH_INITIALIZE` the server selects slot 8 for every living round player and
  sends it to the client; for the 40-tick fade-out after the start, a stack that lands in that still-selected slot is
  moved to the leftmost free hotbar slot, then the visible second row (27–35) if the hotbar is full. A slot the
  player selects is left alone. If both rows are full the stack stays in place.
- **Final deaths**: `round/revive/FinalDeaths`, the round's set of players whose death nothing may undo (emptied when
  a round finishes initializing, at finalize and at server stop). A feature seals its final kill (`seal`, right
  before the kill; the Sack Ghost's realm execution); every way back for the dead asks `isSealed`: `RevivalOffers`
  offers nothing to a sealed player and treats their acceptance as a refusal, the Refugee queues no return and a
  sealed death converts into no Wraith. `lift` takes a seal back, only for a rule that rewinds the round itself and
  so undoes the death altogether (the Lone Walker Moment's rewind); no revival may call it. It names no role and is
  part of the core's contract (`layering.gradle`).
- **Round-end claims**: `round/end/RoundEndClaims`, two rule lists a role sequence registers into (the Priest's).
  `isOwned(world)`: a sequence owns this round's end, so Last Stand's Final Moment neither starts nor times out and
  neither a pending Last Stand nor a Final Moment Loose End vetoes the end (`LastStandFinalMomentService`,
  `TraitAssignmentAndWinMixin`). `vetoes(world, game, status)`: asked with the final result at the one place Wathe
  announces a winner; every rule is asked, any `true` keeps the round going. Names no role; part of the core's
  contract (`layering.gradle`).
- **Round clock holds**: `round/clock/RoundClockHolds`, a both-sides rule list; while a rule answers `true` Wathe's
  `GameTimeComponent` skips its natural tick (`mixin/sabotage/GameTimeComponentHaltMixin`, next to the engine
  sabotage's own halt). The registrant writes the clock itself. Part of the core's contract.
- **Revival offer**: `round/revive/RevivalOffers` (payloads in `RevivalOfferPackets`, screen in
  `client/round/RevivalOfferClient`). A role that wants to bring a dead round player back first asks them: a
  confirm screen ("你感受到一股低语..." / "You sense a whisper...") that names nobody. The client keeps the pending
  offer across screen changes, chimes only on first display and forgets it on answer, withdrawal or disconnect.
  One open offer per player;
  only that player answers, once, with the offer's token, within 15 s, while the round is ACTIVE and they are still
  a dead spectator in the same world. The role's callback runs once, `true` only for a valid acceptance, `false`
  for a refusal, timeout, disconnect, revival by other means, the round leaving ACTIVE or `cancel`; a round
  boundary or server stop closes the screen without a callback. Nothing is spent before the callback: the T-Virus
  dose and the Charon's Soul Moment purchase are taken only after the role re-checks its own state there (Wathe
  still counts STOPPING as playing, so a callback that acts on `false` checks the round itself; the T-Virus also
  re-checks that its user is still within reach of the body, the interaction range plus one block). `sparkdlc:revival_reply` is allowed in
  every locked-player profile.

## Stable Runtime Contracts

- Component id: `sparkdlc:round_end`.
- Persisted round-end keys: `WinningFaction` and `Winners`.
- Custom wins return Wathe `NEUTRAL`; winner UUID rows are supplied by the
  FactionAPI round-end state path. This holds for native Wathe factions too:
  `WinStatus` is never extended.
- `RoundEndRows.promoteCoWinners` keeps existing wins and puts the matching
  co-winners last, preserving order within both groups. Wathe takes the neutral
  title from the first winner. Roles supply eligibility; a rule that can revoke
  a win must not use this operation.
- Native Wathe faction declaration (since 0.1.6.0): `fabric.mod.json`
  `custom."sparkdlc:native_wathe_factions"` is a JSON object of
  `"namespace:path": "CONSTANT_NAME"`. Ids need an explicit namespace other than
  `wathe`; names match `[A-Z][A-Z0-9_]*` and are not existing constants; one id
  has one name and one name one id (the same pair from several mods merges).
  Anything else fails `Faction` class initialization (a startup crash, logged at
  ERROR). The constants are appended after the built-ins, sorted by the id string,
  with consecutive ordinals, so client and server agree whatever the mod order.
  The append runs at TAIL of `Faction.<clinit>` (`FactionEnumExtensionMixin`
  through `FactionEnumAccessor`'s `$VALUES` setter and `<init>` invoker) and
  never calls `Faction.fromRole`, a SparkFactionAPI registry, `valueOf`,
  `EnumMap` or `EnumSet`, so `values()`, `valueOf`, `EnumMap` and switch maps
  see the extended set. One INFO line lists the appended constants.
- `factionIdOf(Faction)` maps the built-ins to `wathe:*` and an appended
  constant to its declared id (empty for null or a constant SparkFactionAPI did
  not append). Wathe's `role_assigned` record uses `Faction.name()`, so native
  roles show `WITCH`-style names there.
- Wathe faction of a role: an SFA role registered with a NONE bucket reads as
  its faction's constant when that faction is native (`isNeutral` false,
  `isInnocent` and `canUseKiller` false), otherwise as NEUTRAL (`isNeutral`
  true), as before. An explicit CIVILIAN, KILLER or NEUTRAL bucket keeps Wathe's
  own answer; an explicit appended constant must be the faction's own. A bound
  role reads as its faction's constant when that faction is native
  (`isNeutral` false) and is otherwise untouched by Wathe. Every other role is
  unchanged.
- `bindRoleFaction(roleId, factionId)`: the faction must be a registered custom
  faction and the role must not be registered through SparkFactionAPI
  (`IllegalArgumentException`); rebinding to another faction throws
  `IllegalStateException`, the same pair again is a no-op; a bound id cannot be
  registered later. Resolved lazily by `Role#identifier()` on both sides, so
  Wathe registration order does not matter. Bound roles are listed after
  registered ones by the internal `FactionRoleCatalog.getRolesForFaction` once
  Wathe knows them.
- `resolveBaseFaction` never throws: registered faction, then bound faction,
  then a switch-free reverse lookup of `role.getFaction()`; a constant that
  SparkFactionAPI did not append resolves to `wathe:neutral`. No SparkFactionAPI
  class switches over `Faction`.
- Wathe's neutral pool defaults to `floor(players / 12)` slots. `GameWorldComponentNeutralDividendMixin`
  changes only the initial value and the NBT fallback; a saved positive `NeutralDividend` (even 6) or a map's
  `neutral_dividend` still overrides it.
- `FactionDefinition` flags (since 0.1.6.0, default false):
  `dealtInWatheNeutralPool` makes the two `role.getFaction()` reads in Wathe's
  `ScoreboardRoleSelectorComponent.assignNeutrals` (already-assigned neutral
  count, candidate filter) return NEUTRAL for that native faction's roles, so
  they are drawn with Wathe's neutral odds and take a neutral slot; nothing else
  sees it (`@WrapOperation`, require = allow = 2). Since the third-faction draw
  (2.0.0), inside the murder-mode assignment both reads stay NEUTRAL only while
  no other third faction is present after the draw (see the third-faction
  draw); with no third faction present, and outside that assignment, nothing
  changed. Registering it on a faction that is not declared native throws
  `IllegalArgumentException`.
  `neutralAligned` feeds `isNeutralAligned`; on a non-native faction it is
  logged as a warning and has no effect. Roles of a native faction without
  `dealtInWatheNeutralPool` are drawn by no Wathe pass and do not consume a
  neutral slot.
- Faction categories (2.0.0): `SparkFactionApi.factionCategory(Faction)` maps
  null/NONE to NONE, CIVILIAN, NEUTRAL and KILLER one to one, and every other
  constant to THIRD_FACTION (switch-free). `factionCategory(Role)` reads
  `role.getFaction()` (outside Wathe's neutral pass, so bound and registered
  native roles read their appended constant; never the neutral-pool view).
  `FactionCategory.id()` is `none`, `civilian`, `neutral`, `killer`,
  `third_faction`. `isThirdFaction(Identifier)` is true for a declared native id
  (registered or not); `thirdFactionIds()` lists the declared native ids in
  ordinal order (unmodifiable).
- Third-faction lineups: `registerThirdFactionLineup(factionId, lineup)` during
  common init, after `registerFaction`. The faction must be a registered,
  declared native faction whose definition has neither
  `dealtInWatheNeutralPool(true)` nor an `assignmentPolicy`
  (`IllegalArgumentException`: a third faction has exactly one natural draw
  path); a second lineup for the same faction throws `IllegalStateException`;
  nulls throw `NullPointerException`. Lineups are kept in declared (ordinal)
  order, not registration order.
- Third-faction draw (owner rules 2026-11-16): `FactionRoleAssignmentMixin` runs it in
  the AFTER_VIGILANTES handler, right after that SFA phase and right before
  Wathe's `assignNeutrals`, so forced roles (`assignForcedRoles` runs first and
  skips every check) and the killer/vigilante passes are already dealt.
  `N = players.size()`; below the minimum players nothing is drawn; the member
  cap is `floor(N / dividend)` and below 1 nothing is drawn. Present members are
  grouped by their faction constant: two or more present third factions → deal
  nothing more; exactly one → it is the round's faction and its lineup (if any)
  fills up to the cap, present members included; none → every lineup is probed
  with no present members, those answering non-empty are candidates and one is
  picked uniformly with `world.getRandom()` (50/50 for two); the probe answer is
  dealt. The dealt list skips null and `NO_ROLE`, is cut to
  `cap − present members` and to the unassigned seats (role null or `NO_ROLE`),
  and each role goes to a distinct seat of a world-random shuffle through
  `GameWorldComponent#addRole`. Every dealt role takes one slot whatever its own
  faction. A throwing lineup (`RuntimeException` or `LinkageError`) deals
  nothing; any other failure of the draw is logged and deals nothing more, so
  the round still starts. One DEBUG line logs N, cap, outcome, faction and the
  dealt count. Forced roles are never removed. With no lineup registered no
  role is added and no random number is drawn.
- Neutral-pool claims: the draw records the third factions present after it
  (present plus the drawn one when it dealt), and the handler before Wathe's
  `assignCivilians` clears them first (before the AFTER_NEUTRALS phase). While set, a
  `dealtInWatheNeutralPool` faction reads NEUTRAL in `assignNeutrals` only when
  no third faction is present or it is the only one present; otherwise both
  reads return its real constant, so its roles are not drawn and its present
  roles take no neutral slot. Not covered: two pool-dealt factions in a round
  with no other third faction present (none exists since SparkWitch moved Team
  Jiahao to a lineup on 2026-11-16), and native
  factions dealt by an SFA `FactionAssignmentPolicy` in AFTER_NEUTRALS or
  BEFORE_CIVILIANS (none today; a lineup faction cannot have one).
- Third-faction settings component id: `sparkdlc:third_faction_draw`
  (scoreboard, server-only: not synced). Persisted keys `Dividend` (default 10,
  at least 3) and `MinPlayers` (default 18, at least 0 = no minimum); a missing
  key reads as its default and a stored value below the floor is raised to it.
  Read once per round; a match copy whose map sets `third_faction_dividend`
  (`MapRules`, map editor) uses that instead (`RunningMapDividends`, which does the
  same for the ghosts; `SlimeMaps.applyRoleDividends` writes the map's killer,
  vigilante and neutral ones into the copy). Written by `SparkFactionApi.setThirdFactionDividend` /
  `setThirdFactionMinPlayers` (`IllegalArgumentException` below 3 / below 0) and
  by `/wathe gameSettings set roleDividend third_faction <dividend>`
  (`IntegerArgumentType.integer(3)`, like Wathe's vigilante/neutral options),
  which a `@Inject` at TAIL of Wathe's `GameSettingsCommand.register` grafts onto
  Wathe's registration-time `wathe:gameSettings` → `set` → `roleDividend` node
  (the same node object is then also reached as `/wathe gameSettings set roleDividend`), so Wathe's
  permission requirement on the root still applies; a missing node logs one WARN
  and adds nothing. Its feedback key is
  `commands.sparkdlc.thirdfaction.dividend.set` (with an English
  fallback). The minimum-players command belongs to SparkWitch
  (`/sparkdlc thirdFactionMinRequirement`), which writes through the API.
- NoellesRoles Scavenger hidden bodies (D3, client only, pinned to
  noellesroles-1.7.6-h1.5.6-spark, sha256 fcb0da69...): NoellesRoles' two
  `KILLER || NEUTRAL` faction gates, the only ones in that jar, read
  `NoellesNeutralPerkRules.neutralPerkFaction`, which returns NEUTRAL for an
  appended neutral-aligned native constant and any other faction unchanged, so
  witch and Jiahao roles still see and target hidden bodies. Targeting: a
  `@Pseudo` `@WrapOperation` (require = allow = 1) on the `Role#getFaction`
  read in `NoellesrolesClient.lambda$onInitializeClient$6` (the
  `CanTargetBody` listener, selected by name). Visibility: NoellesRoles'
  `ScavengerBodyHideMixin.hideScavengerBodies` is merged into Wathe's
  `PlayerBodyEntityRenderer` under a per-session unique name that no selector or
  injection point can reach, so the client config's
  `SparkDlcClientMixinPlugin` rewrites its two `getFaction()` calls to
  `NoellesNeutralPerkRules.neutralPerkFactionOf(Role)` in `postApply` of the
  empty anchor `NoellesScavengerBodyHideNeutralPerkMixin` (skipped without
  NoellesRoles), after every mixin has been applied. The handler is found by
  `@MixinMerged(mixin = ...)` and its original name. Any other shape (no or
  several handlers, a faction read that is not a KILLER/NEUTRAL comparison)
  throws at startup, like a stale `require = 1` selector. Hiding, `canHit`
  and every other NoellesRoles path are unchanged. The local
  `NoellesRolesPinnedSelectorTest` resolves both selectors against that jar.
- Version protocol channel, payload order, rejection behavior, policy ordering,
  and capability fallbacks are compatibility-sensitive.
- Hidden-equipment registration is idempotent and monotonic: registrations may
  add hidden items but never unhide an item selected by NoellesRoles. With
  NoellesRoles absent, registration remains inert and does not fail loading.
- Settlement exclusions are identifier-only, idempotent and monotonic, with no
  defaults: `registerRole` (null throws, returns whether the id was new),
  `containsRole`, `isExcludedRole`. The player lookup
  `isExcluded(GameWorldComponent, UUID)` reads the raw role through
  `GameWorldComponent#getRole(UUID)`, never `isRole`, so acting or disguise
  overlays cannot change it; it does not check liveness and returns false for
  null inputs or no role. Owners
  register during mod initialization; reads run on the server thread during a
  round. Callers built against an older SparkFactionAPI must treat a missing
  class as "not excluded" (the previous behavior).
- Conditional settlement exclusions (`registerConditionalRole(Identifier,
  Predicate<PlayerEntity>)`) are keyed by role id as well: the first condition
  for an id wins, nulls throw, there is no removal. Only
  `isExcluded(GameWorldComponent, UUID)` consults them, after the unconditional
  answer and only for a holder of exactly that raw role, so no other role's
  players ever reach a condition; `containsRole` and `isExcludedRole` stay
  unconditional-only. The player is resolved from the component's own world
  (`mixin/wathe/GameWorldComponentAccessor`) and only on a
  `ServerWorld`; a client world, an offline holder and a throwing condition
  (`RuntimeException` or `LinkageError`, logged once per role) all answer "not
  excluded". With no conditional role registered the query is exactly the old
  one.
- Forced cooldowns are monotonic and exact. `raise` writes only when the new
  remaining value exceeds the current one; `extend` adds to the remaining value
  (saturating, ready slots restart) and ignores non-positive amounts. Item
  writes bypass `ItemCooldownManager.set` duration modifiers by rewriting the
  vanilla entry in place and sending an exact `CooldownUpdateS2CPacket`.
  `slots` order is role-skill stores in registration order (only when
  `appliesTo` and `mayForce` hold), then distinct non-exempt carried items in
  main inventory, offhand, armor order, including ready items. Item nominal
  lookup is providers in registration order (first present wins), then Wathe
  `GameConstants.ITEM_COOLDOWNS`. Items whose registry
  id is `noellesroles:timed_bomb` are exempt by default; registered exemptions
  only add to that. Writes re-check `appliesTo`/`mayForce`, exemption, and
  possession; a throwing store, provider, or exemption is logged and isolated
  (exemptions fail closed). Player-taking entry points throw
  `IllegalStateException` off the server thread.
- `ForcedCooldowns.clearItemKeepingForced(player, item)` is the role-mechanic
  clear (refreshes, resets on kill). It runs a plain
  `ItemCooldownManager.remove`, so owner `remove` hooks still release their own
  timers. It then re-installs, exactly, the forced part of that item's cooldown
  that is not yet served, capped at what the item had left, and returns those
  ticks (0 = ready). Each item `raise`/`extend` that passes the exemption and
  possession checks records its forced part on the live vanilla entry, keyed
  weakly by entry identity, so a later plain `remove` (admin `clearCooldown`,
  Wathe reset) or `set` drops it. A raise is a floor that runs from its write
  (recorded even when a longer natural cooldown covers it); an extend is
  appended after the time already there and is served only after it.
  Natural, and cleared: the item's own use cooldown and owner timers mirrored
  onto it (SparkWitch Clock, Gift Watch, Ceremonial Sword, White Cane, fish).
  Role-skill stores are never read or written by it.
- `ForcedCooldowns.shortenItemKeepingForced(player, item, ticks)` (2026-12-05) is
  its partial form, for a mechanic that refunds part of a cooldown (the Serial
  Killer's target kill halves the knife and revolver): afterwards at most
  `ticks` remain, never below the forced part still pending, and it never
  lengthens. The item stays on cooldown, so the live entry is rewritten in place
  with an exact length (its forced record stays valid, cooldown modifiers do not
  apply, no `remove` hook runs); a result of 0 goes through
  `clearItemKeepingForced`. Returns the ticks now remaining.

- Replay event type: `sparkdlc:role_changed` with NBT keys `player`
  (UUID), `from`, `to` (role ids), optional `cause` (id) and `source` (UUID).
  Recorded only server-side, during an active Wathe match, outside
  `readFromNbt`, when the role id actually changes.
- Replay tooltip contributors run in registration order while Wathe generates
  the replay, before players are reset; a failing contributor is skipped.
- Replay screen payload: S2C `sparkdlc:replay_snapshot` carrying a
  `ReplaySnapshot` (header, roster with role steps, tooltip and badges,
  categorized lines, and, when a map vote opened the round, the drawn map with
  the players who had voted for it, named even when they are not in the
  roster). Player names inside lines carry a `ReplayTextTags`
  insertion instead of a hover; the client resolves tooltips by UUID. Sent only
  on request.
- Map vote names component id: `sparkdlc:map_vote_names` (scoreboard, saved,
  never synced). `Named`: whether a replay names who voted for the drawn map,
  on by default and when the key is missing; read when a replay is made
  (`ReplayMapVote.shown`), so the stored replay keeps what it showed. `Votes`:
  the administrators' log, every ballot of the latest 50 votes with the time
  each ended, written whatever the switch says (owner 2026-12-15: a vote is
  always named to administrators). `/sparkdlc mapVoteNames [on|off]` (admin
  node) shows or changes the switch, `/sparkdlc mapVoteNames log [<count>]`
  shows the latest votes.
- After a match, clients that registered the payload get a short chat summary
  with "open replay" and "show in chat" buttons; other clients keep the full
  chat replay.
- `/replay` opens the replay screen when the client registered
  `sparkdlc:replay_snapshot` and a snapshot exists, otherwise resends the
  chat replay; `/replay chat` always resends chat.
- Match record payload: S2C `sparkdlc:match_record`, sent from Wathe
  `RecordEvents.ON_RECORD_END` (inside `GameFunctions.finalizeGame`, before
  `AnnounceEndingPayload` and the INACTIVE status sync) to every online player
  whose client registered it. Events keep Wathe record order, skip
  `door_interaction`, and keep only the earliest 8192 that also fit a 900 KiB
  budget; `tick` is clamped to 0 or more. A failure is logged and never stops
  finalization. The client stores only the latest snapshot, clears it on
  disconnect, and opens nothing. `SparkMatchRecordClient.latest()` and the
  `MatchRecordSnapshot` accessors are read by SparkAssist (a direct call
  since the fusion).
- Extra `death` record fields (achievement record contract A1), added by
  wrapping the 5-argument `GameFunctions.killPlayer` (the 3- and 4-argument
  overloads delegate to it) and modifying the data argument of
  `GameRecordManager.recordDeath`'s `addEvent` call: `victim_role` (string,
  omitted without a role or for `wathe:no_role`), `victim_faction` (string),
  `victim_psycho` (bool); with a killer, `killer_role` (string, same omission),
  `killer_faction` (string), `killer_psycho` (bool), `killer_item` (string,
  `minecraft:air` when empty) and, in the same world only, `distance` (double,
  blocks). Optional `weapon_reason` (string, owner ruling 5, 2026-12-03): for a
  death that came later than its attack (a bleed-out on the body-health pool),
  the death reason of the hit that wounded (`attack.api.DeathCause.weapon()`,
  `record.DeathRecordEnricher.KEY_WEAPON_REASON`), written only when it differs
  from `death_reason`, which stays the raw reason (the body, the replay, the
  Prophecy group); absent for every death at once, so a classic round's record
  is unchanged. The achievement rules judge a death by it (`Rules.reason`, the
  非好人 kill counts, 一斧双雕 counting an axe hit whose wound later bled its
  target out); the lifetime death ways keep the raw reason, bleeding out being a
  way to die of its own. Effective faction is
  `SparkFactionApi.resolveEffectiveFaction`; psycho is `getPsychoTicks() > 0`. Snapshots live in a per-thread stack keyed
  by victim and popped in `finally`, so a kill cancelled at HEAD, in
  `KillPlayer.BEFORE` or by the psycho shield records nothing and leaves
  nothing behind, and a kill nested in another kill uses its own snapshot.
  Killer fields are written only when `recordDeath`'s killer is the captured
  killer.
- `sparkdlc:psycho` (actor, `active` bool) is recorded from Wathe
  `PsychoModeEvents.ON_PSYCHO_START/END` (server only, every psycho source).
  Per match, an END counts only after a counted START and a repeated START is a
  refresh, because Wathe's `stopPsycho` fires END unconditionally (game-start
  and lobby `reset()`, Noelle's Jester reset) and `startPsycho` refires START.
  Psycho ticks restored from player NBT (rejoin) fire no START, so that
  psycho's later END is ignored.
- `sparkdlc:consume` (actor = consumer, `item` id, `kind` `food` or
  `drink`) is recorded after `ItemStack#finishUsing` returns for a server
  player (every finished eat/drink use, including item overrides that skip
  `super`) when the stack was used or replaced, so a refusal that returns the
  untouched stack (SparkStrength's Coroner and base spirits) and a creative
  player whose stack is not used are not recorded. It is also recorded at
  Wathe `PoisonUtils.applyFoodPoison(target, stack)` when the target is not
  inside its own `finishUsing` (Noelle's Waiter feeding, SparkStrength
  capsules). A drink is a Wathe `CocktailItem` (and subclasses) or an item
  whose use action is DRINK; otherwise an item with a food component is food;
  anything else is not recorded. Not covered: a capsule-delivered Blue
  Belladonna (calls neither seam) and instant items without a food component
  or DRINK action (SparkWitch Fisher fish, SparkStrength Professor serum).
- `sparkdlc:income` (`actor` = player, `amount` int; contract A4) is
  written once per player with positive match income at the head of
  `GameRecordManager.endMatch`, while the match is still active and before
  `match_end`. `actor` is the online player, otherwise the UUID through
  `putUuid("actor", …)`. A `@WrapMethod` on `addToBalance` reads the personal
  balance around the call on the server during an active match; it composes
  with SparkStrength's killer-team purse wrapper (either order sees the same
  change) and includes SparkTraits' Snowball payout on the inner `setBalance`.
  A call nested in an open call for the same player is measured by the outer
  call only. Not income: starting money and every other `setBalance` write
  (the set-money command, transfers), purchases and deductions, Wathe's
  dev-environment auto-balance (a direct field write), and money credited
  somewhere other than the personal balance (SparkWitch's disguised Black
  Raven wallet, the SparkStrength killer-team purse). Totals are kept per match
  id and forgotten once `startMatch` has created the next match, so a round
  that never reached `endMatch` cannot leak into the next one.
- Every achievement-record hook logs and swallows its own failure; killing,
  eating, psycho mode and balance changes behave exactly as before.
- In the limited inventory, `PlayerInventory#getEmptySlot` returns hotbar 0-8,
  then second row 27-35, then hidden 9-26; capacity and stack merging stay
  vanilla. A default Wathe shop purchase (no custom buy handler) whose hotbar is
  full is placed with `setStack` in the first empty second-row slot. The static
  `ShopEntry.insertStackInFreeSlot` stays hotbar-only for empty slots (the
  psycho bat needs the hotbar), but first (owner 2026-12-14, "新获得的可堆叠的物品
  优先堆叠") tops up the shown stacks of the same item and components with the
  whole stack, all or nothing (`ShopEntryStackFirstMixin` at its HEAD,
  `LimitedInventoryDelivery.topUpShownStacks`; the Angler's catch asks the same
  before its reserved slot, Sphinx Hao's ammo room check is `hasRoomFor`).
  SparkDLC's own purchase deliveries (custom buy handlers, the vending
  machine, the tablet's medical shop, the Dream brew) go through
  `inventory/LimitedInventoryDelivery`: `insertInShownSlot` is that static
  first, then the same second-row fallback (`insertInSecondRow`, which the
  `onBuy` mixin also calls); stack top-ups and pre-checks of room read
  `shownSlots` (hotbar, then 27-35 while the limited inventory applies). While
  psycho ticks are positive, slot clicks on second-row slots are ignored. A shop
  purchase is
  refused (`shop.error.sparkdlc.held_stack`) while the buyer holds a stack on
  the cursor: `inventory/LimitedInventoryShopGuard`, a `ShopPurchase.BEFORE`
  listener in its own phase ahead of the default one. The purchase could take
  the slot that stack left, and a close would then return it to hidden 9-26
  (Wathe forbids dropping it).
- Anti-fast-round component id: `sparkdlc:anti_fast_round` (scoreboard).
  Persisted keys `Enabled` (default false) and `Seconds` (default 10, clamped to
  1-600). The safe-time window is runtime-only: synced to clients so they can
  predict the lock, never saved. A new skill payload is blocked only once it is
  classified as a row of `config/payload-policy/actions.tsv`, the one table of
  locked-player payload decisions of the whole mod;
  `tools/payload_policy.py generate` turns its columns into the one
  `net.policy.GeneratedPayloadPolicy`, whose SAFE_TIME set
  `AntiFastRoundRules.BLOCKED_PAYLOADS` aliases, and `check` fails on a stale generated file or an unlisted C2S id.
- Lobby map reset component id: `sparkdlc:map_reset` (scoreboard,
  optional on clients, runtime-only: nothing is saved). Its synced progress is
  `-1` (nothing to show), `0`-`99` (a reset runs; capped at 99 until the copy
  is done) or `100` (complete, held about 3 s, then `-1`). A failed or aborted
  reset goes straight to `-1`. Clients draw it as a lobby HUD line at the top
  of the screen, never during a round.
- Map control component id: `sparkdlc:map_control` (scoreboard, saved, never
  synced): the set of closed map ids, kept even when a datapack stops
  registering one (`on` still clears it). An `@Inject` before the second
  `List.size` of `MapVotingComponent.startVoting` (the vote-count array; the
  first counts players) moves closed maps from `availableMaps` to
  `unavailableMaps` with the reason `sparkdlc.map_closed`, so Wathe's empty-list
  cancel and single-map finalize see the filtered list. The reason has no `:`,
  which Wathe's vote screen would parse as a player-count reason; a client
  mixin on `MapVotingScreen.parseUnavailableReason` shows
  `gui.sparkdlc.map_voting.unavailable.closed`, and a client without it shows
  Wathe's generic "unavailable". A change applies from the next vote.
- The lobby map reset is triggered at `GameFunctions.startGame` HEAD, before
  Wathe stores the mode, effect or time. Wathe calls it only from the
  auto-start countdown reaching zero, `/wathe start` and the train horn. A
  start Wathe would accept (`INACTIVE`, no vote active, ready players at least
  the game mode's `minPlayerCount`) on a world that is not prepared and has a
  reset template area and paste offset is cancelled, begins the reset, and
  keeps its mode, effect and time. When the reset ends, successful or not, the
  start is replayed through Wathe's own `startGame` (not intercepted again),
  so the ready area is counted at that moment, players who boarded during the
  reset count, and Wathe's usual notices appear; after a failed reset Wathe
  does its full copy. A replay Wathe refuses leaves the world prepared, and the
  next accepted start goes straight to Wathe. Starts Wathe would refuse itself,
  and starts on a prepared world, reach Wathe unchanged.
- While a lobby map reset runs: any other `GameFunctions.startGame` call is
  refused at HEAD with the action-bar notice
  `message.sparkdlc.map_reset.start_blocked`; Wathe's auto-start
  countdown, which would otherwise restart from the full start time once it
  fired, waits at zero on both sides until the replayed start takes over, and
  still restarts when the ready area drops below the minimum; commands executed
  through `CommandManager.execute` (players, console, command blocks) whose
  literal chain contains `wathe` followed by `mapvote`, or `wathe mapVariables`
  directly followed by `set`, are refused, also behind `execute ... run`; the old
  spellings `wathe:mapvote` and `wathe:mapVariables set` are the same commands and
  are read as the same chain (`LobbyMapResetRules.canonicalWatheRoots`). Matching is
  exact and case-sensitive; `/wathe mapVariables help` stays available.
  Datapack functions skip `CommandManager.execute`, so
  `MapVotingComponent.startVoting` is also refused at HEAD (logged); a
  map-variables write from a function is caught afterwards by the prepared-map
  template check. The auto-start hold never applies while a vote is active,
  and clients hold on the synced progress alone, without their own
  ready-player count. A round that starts anyway fails the reset and drops the
  deferred start.
- For a prepared map, a `@WrapOperation` on every
  `MapVariablesWorldComponent#getResetTemplateArea()` read inside
  `GameFunctions.tryResetTrain` returns a zero-size box at the probe block:
  an interior air block whose six neighbors are air when the template has one,
  otherwise any air block, otherwise any non-barrier block without a block
  entity (a template with none is never prepared). Wathe's copy still checks
  loading, changes that one block (barrier, then its template state), discards
  bodies, items, firecrackers and notes, and returns `false` ("no retry"). The
  copy is narrowed instead of skipped so that injectors on `tryResetTrain`
  RETURN keep firing on a real success: SparkStrength's
  `TrainResetSabotageMixin` scans the play area for junction boxes and breakers
  only then. The signature is unchanged. Any return consumes the prepared
  state: after `false` a later Wathe copy in that world is a full copy unless
  a new lobby reset prepared it again, and a `true` ("retry") makes the retry
  Wathe's full copy, so a narrowed copy can never retry forever.
- The template and paste chunks, plus one chunk of margin, are held with
  FULL-level tickets (`sparkdlc_map_reset`, radius 0: loaded, not
  ticking) during the copy, and after it until 10 s after that world's next
  successful Wathe copy, 30 minutes without one, or the next reset. A failed
  or aborted reset releases them at once.
- A creative player can use dye, a glow ink sac or an ink sac on a waxed sign
  (standing, wall or hanging) as on an unwaxed one; the sign stays waxed and its
  text stays locked. Honeycomb and every non-creative player keep vanilla
  behavior, so players in a round (adventure mode) cannot recolor signs. A sign
  in the map's Wathe `interaction_blacklist` stays blocked for everyone.
- Caecorthus team badge: glyph `\uE784` (font `minecraft:default`, texture
  `sparkdlc:font/caecorthus_team.png`; E780 is Ratatouille, E781 Wathe,
  E782/E783 SparkWitch). Members are the UUIDs from the website's
  `GET https://express-dlc.tlspark.cn/api/team/minecraft`
  (`{"members": [{"uuid", "groups"}]}`), fetched by client and server at start
  and every 30 minutes; a failed or malformed fetch keeps the last list, cached
  in `config/sparkdlc/caecorthus_team.json`. The badge is appended once,
  white, to `PlayerEntity#getDisplayName` and Tab list names, in and out of
  rounds, before a trailing Ratatouille E780 (name, E784, E780). Wathe's
  crosshair name is re-matched after every disguise wrapper: the drawn name is
  looked up by account name and carries that player's badge, so a disguise shows
  the imitated player's badge and never the disguiser's. NoellesRoles builds with
  the Puppeteer get the same name-based badge on `PuppeteerClient.getName`.
  Obfuscated text and names matching no player are left as they are. Wathe's
  letter name strips both E780 and E784.

## Time stop

The time stop ("The World") is a shared service a role starts; it names no role. Ported from StarRailExpress
(`THIRD_PARTY_NOTICES.md`, "StarRailExpress time stop") and adapted to Wathe rounds.

- **Contract** `timestop.api.TimeStops`: `start(owner, ticks, title, spend)` runs the role's cost once as the session
  starts, before player callbacks or broadcasts can interrupt it. The three-argument form has no cost. Both refuse
  a request while a stop runs, outside an ACTIVE round, for a non-positive length, or when the owner is not a living
  participant in survival or adventure. Other queries:
  `isActive`, `isFrozen`, `revokeMovement`, `grantMovement`, `remainingTicks`, `registerMoverRule`, and for a freeze
  without a time stop `registerHoldRule` / `isHeld` / `holdStill`: a player a hold rule names is refused movement,
  drop / swap, STUN-class payloads and interactions by the same server seams as a frozen one (`isHeld` = frozen or
  held), while `isFrozen`, the world, the screen and voice are untouched (the Priest's acceleration); a mover of a
  running stop whom a hold rule names is held too. `canAffect(player)` is the both-sides "living participant, not
  spectator, not creative" read (`TimeStopRules.isAffected`) for a hold rule and its client half. Mover rules are
  asked once, at the start, for every other living participant; a role admits its own players there (the shared core
  never asks for a role).
- **Who.** Movers: the owner and the rule-admitted. Frozen: every other living participant (not spectator, not
  creative, `isPlayerPlayingAndAlive`). The dead, spectators and non-participants are untouched. `revokeMovement`
  takes a mover (the owner too) out of the movers for the rest of the stop and syncs it; the stop goes on.
  `grantMovement` is its inverse: it adds a player to the movers for the rest of the stop and syncs it, for a
  feature whose rule starts to hold for someone mid-stop.
- **Mover rules today** (owner 2026-12-09: "钟表匠、承太郎、女仆长咲夜、背水一战亡命徒、大魔女、救世主在时间停止期间可以移动";
  SparkDLC has no 钟表匠), for every stop whoever owns it, each registered by its own feature and judged by the raw
  role: the Maid Sakuya (`role.civilian.maidsakuya.MaidSakuyaTimeStopService`), Jotaro
  (`role.civilian.jotaro.JotaroFeatureService`), the Grand Witch (`role.witch.grandwitch.GrandWitchFeatureService`),
  the Savior (`role.civilian.savior.SaviorTimeStopService`) and the Final-Moment Loose End
  (`trait.civilian.laststand.LastStandFinalMomentService`, which also calls `grantMovement` for each Loose End when a
  Final Moment begins inside a running stop: the Final Moment is always top priority). Dio has no rule: he moves in
  his own stop as its owner and is frozen by anyone else's.
- **World.** The server `TickManager` is frozen (non-player entities, block entities, block ticks and the day cycle
  stand still; players keep ticking). Its earlier state is remembered and put back: an admin `/tick freeze` from
  before survives; one typed during the stop is lifted with it.
- **Round clock.** Cardinal Components ticks world components even on a frozen tick manager, so Wathe's
  `GameTimeComponent` would keep counting. Both sides hold it still one tick at a time (`time++` at the start of the
  tick, before the worlds tick) and the server syncs it once at the end, so the stop costs the round no time.
  StarRailExpress added the stop's length up front instead.
- **Frozen players, server.** Move packets are dropped before vanilla handles them (no correction teleport, no
  rubber-band), the floating counter is reset (no flying kick), drop / drop-all / hand swap are refused, item, block
  and entity use and attacks fail through `InteractionLockGuards` phase `sparkdlc:time_stop`, and every C2S payload
  in the stun column of the payload policy (`GeneratedPayloadPolicy.STUN`: gun shots, knife stabs, shop, role
  skills, the NoellesRoles ability) is dropped. At the start they stop using items, wake up and lose their velocity.
  Damage to them stays allowed.
- **Frozen players, client.** Movement, jump, sneak, sprint and the other key presses are released through
  `ClientKeyGate` (shared with the Engineer stun), mouse look and scroll are ignored (the look delta is discarded,
  so nothing jumps afterwards), and the held item is released every tick. Other frozen players are drawn still
  (no interpolation, no limb swing); a frozen viewer sees every other player still, as in StarRailExpress.
  The Priest's sequence holds its players through the same two client seams without a time stop
  (`PriestHeavenClient.locksLocalInput` in `ClientKeyGate`, `PriestHeavenMouseMixin`).
- **Voice.** Simple Voice Chat at top priority: a frozen player's microphone is dropped and nothing is played to a
  frozen listener (entity, locational and static sounds).
- **Presentation.** `sparkdlc:time_stop` and `sparkdlc:time_start` to every player (volume group `time_stop`,
  section Gear), the title as a `MomentTitle` to everyone at the start, and a grey screen filter for everyone
  (`time_stop.json` post effect: a grey ripple from the screen centre, then grey until the colour comes back over
  the last 1.4 s). Under an Iris shader pack the post pass is skipped and a plain grey overlay is drawn on the HUD.
- **Sync.** `sparkdlc:time_stop_sync` (S2C: active, movers, remaining and total ticks) at the start, on each revoke and
  grant, at the end and to a player who joins mid-stop.
- **Ends.** Length used up, the round no longer ACTIVE, the owner offline or no longer a living participant (death
  ends it), Wathe's round finalize and initialize, and server stop. Every end puts the tick manager back, syncs the
  clock, plays the resume sound and tells every client.
- Tests: `gametest.TimeStopGameTest` (the core, the five mover rules, `grantMovement`),
  `trait.civilian.laststand.LastStandFinalMomentShieldGameTest` (a Final Moment that begins inside a stop).

## Self-select opening: who may talk

The communication half of the self-select mode (`gamemode.selfselect.SelfSelectComms`, owner 2026-12-14; neither
shared core nor a role feature, like the mode itself). `SelfSelectService` calls `open(server, participants,
talkGroups, killerNumbers)` when the opening begins and `close(server)` when it ends or is abandoned; a stopping
server closes it too. The state is one immutable snapshot behind a volatile field, because Simple Voice Chat asks it from its own
thread. Seats that do not `talks()` are ignored when passed, so the killers can never get a line: the numbered
killers (`SelfSelectOpening.killerNumbers`) are kept apart, as a signal group that may only send emotes
(`signalGroupOf`; `talkGroupOf`, `voiceRecipients` and `mayHear` never read it). A participant who
leaves the server is forgotten here together with the opening (`SelfSelectService.left` → `forget(player)`): the
snapshot is replaced by one without them (participants, seat lookup, group membership and the killers' numbers in
one assignment; the other killers keep their numbers) and their rate-limit entries go, so if they log in again before the opening ends they are an outsider, neither silenced
nor inside a faction's chat or voice.

- **Public text.** No participant writes in public while it is open, the two talk groups included (their channel is
  the faction chat below): `SparkDLC.mayUseTextChat` asks `refusesPublicText` after the Decree Mage's 禁止发言, and
  the `/msg` and `/teammsg` mixins ask it last (`docs/roles/CONTEXT.md`, Decree Mage, `SPEECH`). Each refused attempt
  shows `message.sparkdlc.self_select.silent` in the action bar. A player who is no participant is never asked.
- **Boarding and selection.** Public silence and voice routing start with the board. By default the first 15 s
  of CHOOSING are boarding (8 s through separate faction entrances, 7 s on the common platform;
  `DrawPreview.FACTION_TICKS`). The server refuses faction text, emotes and picks until the sheet opens.
  `/sparkdlc openingAnimation off` skips only boarding from the next opening, in all three modes. The switch
  lives on the scoreboard (`MapControlComponent`); worlds without the key keep boarding. From sheet opening,
  picks last 20 s and faction text and emotes stay open through READING until the real start at 30 s.
- **Faction chat.** `onChat` (from `SelfSelectChatC2SPayload`) relays a line only from a member of a talk group and
  only to the online members of that group whose client can receive `SelfSelectChatS2CPayload`, the sender
  included. The line is cleaned first (`sanitize`: breaks and tabs to spaces, the characters vanilla chat refuses
  dropped, trimmed, at most `MAX_CHARS`), an empty one is dropped, a sender gets 3 lines per 20 ticks
  (`allowsLine`), and every relayed line is written to the server log, since it passes vanilla chat by.
- **Emotes** (owner 2026-12-14, the killers' only channel). Twelve fixed signals, `SelfSelectEmote` (wire number =
  `id()`, 0..11 in the owner's order; captions `screen.sparkdlc.self_select.emote.<key>`). Two payloads:
  `SelfSelectEmoteC2SPayload(emote, option)` (`sparkdlc:self_select_emote`, with a payload-policy row) and
  `SelfSelectEmoteS2CPayload(sender, name, number, emote, role)` (`sparkdlc:self_select_emote_line`).
  `SelfSelectService.emote` takes one only while the selection sheet is up (`showingSheet()`) and for an
  id of the vocabulary; the sender must be in a signal group (`SelfSelectComms.signalGroupOf`: the members of the
  KILLER, WITCH and JIAHAO seats, those who keep the dealt role included (a locked witch, a locked or tied killer);
  a viewer never, so neither a Conscience killer nor the Undercover). `option` names a role and only `LET_ME_PICK` may carry one ("请让我选<身份>！"): an index outside the
  sender's own offer drops the packet (a member without an offer, such as a locked or tied killer, can only send -1), on any other emote it is
  ignored; the role id, not the index, is relayed. `SelfSelectComms.onEmote` relays to the online members of the
  sender's signal group whose client knows the channel, the sender included, 2 emotes per 20 ticks per sender
  (`allows`, a record apart from the chat's), each written to the server log. A talk-group member's line carries
  UUID and name like a chat line; a killer's carries the number alone (`Mate.numberedId(number)`, empty name), so
  no client learns who a number is.
- **Voice: a server relay, no Simple Voice Chat group** (2026-12-14). Three rules in
  `voice.SparkDlcVoiceChatPlugin.registerSelfSelectVoiceRules`, appended after the time stop's at the highest
  priority; common code names no Simple Voice Chat type, the plugin only asks `SelfSelectComms`.
  (1) `isParticipant`: a participant's `MicrophonePacketEvent` is cancelled, a talk-group member's too. Simple Voice
  Chat stops dispatching a cancelled event, so it makes no proximity or group packet and no handler of a lower
  priority runs (this plugin's Morphling / Reporter relay, NoellesRoles' handlers, Wathe's walkie-talkie, the
  Blind's perception: all priority 0 or lower). The handlers of the same priority registered before it (Jester
  moment, Depression, play-dead mutes, time stop) only cancel; a voice they cancelled is not relayed.
  (2) `voiceRecipients(speaker)`: a member's packet is relayed on the voice thread as a static (non-positional)
  packet, built from the microphone packet so it keeps the speaker as sender, to each other member of the same group
  whose voice chat can take it; never to the speaker, never to anybody else. "Can take it" is the plugin's own
  check (`canReceiveVoice`: the connection exists, `isConnected()` and not `isDisabled()`), made on a connection
  looked up once per packet: Simple Voice Chat hands out a connection object for every online player it keeps a
  state for, also one whose voice chat never connected or is switched off.
  (3) `mayHear(speaker, listener)`, on every entity, locational and static sound packet on its way to one listener,
  whoever built it: a participant is played only the voices of their own talk group (one in no group hears
  nothing, not even an outsider beside them), and nobody else is played a participant's voice. It is what lets the
  relay of (2) through (a packet sent through the API passes these events too, without a sender connection; the
  speaker is read from the packet). Two players the opening does not concern are never decided on.
- **Who is talking** (owner 2026-12-14: "谁开麦谁的头像就显示") is learnt on the client, with no payload: the relayed
  static packet is built without a channel id of its own, and Simple Voice Chat 2.6 then uses the speaker's UUID as
  the channel id (`MicrophonePacketImpl.staticSoundPacketBuilder`), which is what `ClientReceiveSoundEvent.StaticSound
  .getId()` returns on the listener (one event per 20 ms frame, an empty frame at the end); the own microphone is
  `ClientSoundEvent`, fired per frame actually transmitted. `client.gamemode.selfselect.SelfSelectTalkReceiver`
  (reached through `ClientVoiceReceivers.registerSelfSelectTalkersOnClient`, appended last in
  `registerSelfSelectVoiceRules`) feeds `SelfSelectTalkers`. Never set a channel id on the relayed packet.
- **Simple Voice Chat's own HUD during the opening** (read in 1.21.1-2.6.4). The group heads and the microphone /
  speaker icons are drawn only from `voice.client.RenderEvents.onRenderHUD` (which calls
  `GroupChatManager.renderIcons`), fired by `mixin.GuiMixin` at the head of `InGameHud.renderStatusEffectOverlay`,
  inside the HUD pass that `GameRenderer.render` draws before the current `Screen`; there is no screen render hook.
  So nothing of it can be above the opening screen, whose background is opaque. A player who is in a Simple Voice
  Chat group when the round starts would still have the heads drawn under the screen (`getGroupID() != null` and
  `show_group_hud`; no screen check), but Wathe's STARTING reset takes every participant out of their group within
  a second anyway. Nothing was changed for it.
- **Why no group.** A temporary hidden group was tried and dropped: (a) while STARTING, Wathe's
  `GameWorldComponent.serverTick` calls `GameFunctions.resetPlayer` every 20 ticks for each non-creative player
  inside the play area, and that calls `TrainVoicePlugin.resetPlayer` = `setGroup(null)`, so a group lasts a second;
  (b) Simple Voice Chat sends every client the group of every player, hidden or not, which would tell a modded
  client who is in the Witch faction or Team Jiahao. The relay changes nobody's voice state, so `close` has nothing
  to undo, and what other clients can observe is nothing: the packets go only to the recipients.
- Wathe itself neither mutes nor reroutes while STARTING: its only microphone handler is the walkie-talkie relay,
  at priority 0, to receivers that are playing and alive (nobody is).
- Tests: `gamemode.selfselect.SelfSelectCommsGameTest` (the state, the relay's exact recipients for every speaker,
  the plugin's relay handler against a stand-in voice server (`voice.SelfSelectVoiceRelayProbe`: who is handed the
  packet for each connection state, one lookup per recipient), the listener rule over every pair, a participant who
  left under every rule, the text gates on Fabric's two events and vanilla's two direct deliveries, the faction
  chat's recipients, the cleaning and the rate limit, the emotes' recipients for every signal group with the
  numbered form, their own rate limit, and the vocabulary with its captions in both languages);
  `SelfSelectOpeningFlowGameTest` drops a participant's connection and logs them in again through the server's own
  paths, and sends emotes through `SelfSelectService.emote` in a running opening (the named role, the refused
  indices, the phases). No test talks to a real voice server: that the client reads the speaker from the relayed
  packet rests on the Simple Voice Chat code named above.

## Current Dependency Picture

- Wathe is the hard host dependency and exact mixin target.
- NoellesRoles is an optional compatibility target, never a hard dependency.
- SparkWitch is the direct public-API consumer, including replay role-change
  causes. It declares the native Wathe factions (`sparkdlc:witch`,
  `sparkdlc:jiahao`), binds `noellesroles:corrupt_cop` by id, and is the
  intended caller of `registerThirdFactionLineup` and of the third-faction
  minimum-players setter (its own command).
- Wathe `Faction` is extended in place; Wathe itself is not edited. Its only
  switch over `Faction` (`GameSettingsCommand.listRoles`) is cancelled at HEAD
  by `GameSettingsCommandMixin`. `GameSettingsCommandThirdFactionMixin` adds the
  `roleDividend third_faction` option at TAIL of `GameSettingsCommand.register`.
- SparkTraits may integrate through optional public seams; it contributes
  replay trait tooltips and trait badges through `replay/api`.
- `client/gui/card` (`InventoryCardLayout`, `InventoryCardPaint`,
  `InventoryInfoCard`) is the single shared owner
  inventory info card engine: SparkTraits uses it now and SparkWitch is moving
  to it. Each mod creates its own `InventoryInfoCard` (own caches, overflow
  lang key, second-row rule, HUD and decoration hooks) and its own
  `client/guidebook/ui/decor/GuidebookCardDecor`; instances are never shared between mods.
  The guidebook decoration is a compiled call (`GuidebookCardDecor` implements the card's
  `Decor` hook and calls `GuidebookDecorApi`; the card package imports no guidebook class).
- The in-round inventory screen (Wathe's `LimitedInventoryScreen`) keeps the stock Wathe and NoellesRoles look (owner
  2026-12-05: "背包改为原版 Wathe 和 NoellesRoles 的样子；血量部位仿照 Casualties: Unknown 黑底白框，装备栏就在旁边"; the
  2026-11-30 redesign into one brass layout of 商店 / 背包 / 技能 panels beside a skin-portrait 装备 block was taken back
  out). Wathe draws its strip, logo, shop row and `StoreItemWidget`s, NoellesRoles its `PlayerSelectWidget` grids, each
  with its own code. What the mod adds is display only (slot ids, clicks, packets and purchase indexes stay Wathe's):
  - The second row (slots 27-35) directly above the hotbar: `client/mixin/inventory/LimitedHandledScreenSecondRowMixin`
    lets Wathe draw, hit-test and click it, and `LimitedInventoryScreenSecondRowMixin` builds the two-row frame from
    slices of Wathe's strip texture, both rows in Wathe's own colours (owner 2026-12-07: "把背包的上面一行从蓝色改为相同的颜色";
    the blue recolour of the second row, generated in memory, was removed). Geometry:
    `client/inventory/LimitedInventorySecondRow`.
  - Wathe's shop row: `client/mixin/wathe/ShopPageMixin` (priority 900) puts the second-page entries of a split shop
    (the Bandit's, `client/gui/shop/ShopPages`, the page kept across reopening) behind a `ShopPageSwitchWidget`; then
    `ShopRowOverflowMixin` wraps a row wider than the screen into further rows stacking upward (it only moves the
    existing buttons, skips the hidden entries and lays the switch out as one more entry). `ShopCurrencyPriceMixin`
    labels the non-coin prices (mana, Time Stamps, traffic, hao; `client/text/ShopCurrencyTexts`) on a confirmed
    SparkDLC server, and `client/mixin/sabotage/EngineShopPriceTintMixin` turns an engine-discounted price tag green
    (`EngineShopDisplay.tintPrice` → `EngineEconomy.shownDiscounted`, which reads Wathe's listed price through the
    common accessor `mixin/wathe/ShopEntryAccessor`).
  - Every role's own head rows and buttons, added by that role's own mixin on `init` (at HEAD for the Coroner,
    Noisemaker, Professor, Reporter and Phantom; at RETURN, not TAIL, for the Magician, Witch Maiden and 夏目安安, and
    the Medium's 招魂 drawer, since Wathe's `init` returns early with an empty shop) and laid out the NoellesRoles way: a centred row at `(H-32)/2 + 80` under the
    hotbar, 36 px apart, ten heads a page with `PlayerPageSwitchWidget` arrows at its ends
    (`client/inventory/InventoryButtonLayout`, `client/gui/widget/PlayerPageLayout`), painted with
    `gui/widget/InventoryWidgetPaint`; the roles are in `docs/roles/CONTEXT.md`. The info card (`InventoryInfoCard`)
    keeps its geometry of before the redesign. `client/gui/style/ExpressUi`, the redesign's drawing kit, is now used
    only by the spectator health HUD (`client/health/spectator/SpectatorHealthHud`).
  - The 装备 panel (`client/inventory/armor`, D10 / BEAR WP4; it replaced the redesign's brass 装备 block, which had
    replaced the Wathe-bitmap 2x2 armour block and the separate headset cell): left of the inventory block, its right
    edge 4 px left of `sx` (`LimitedInventoryArmorLayout.panel`), centred on the 176x54 block of strip and second row,
    then kept between the second row's top (clear of Wathe's shop row) and `sy + 72` (1 px above the frames of the role
    head rows), below Wathe's top HUD band and the top-left HUD's flag row (`MIN_TOP`), and on screen. Inside, 2 px in:
    the column of the five slots at the right edge (head, chest, legs, feet, headset: the real `PlayerScreenHandler`
    slots 5..8 and 46), always all five for every player (22x94). Look (`LimitedInventoryArmorPanel`, no brass): a
    borderless translucent dark backdrop with its corners cut, each slot a dark square in a 1 px grey outline with the
    slot's own vanilla empty icon, the item drawn through Wathe's own `drawSlot`, vanilla's white slot highlight; a
    hovered slot becomes Wathe's `focusedSlot`, so the item tooltip and number-key swaps work on it. The body health
    figure (`client/health/BodyHealthHud`, root `CONTEXT.md` Body health) moves here while the screen is open (owner
    2026-12-07: "健康小人…在装备栏左边显示吧"): `BodyHealthHud.render` skips the HUD corner while the gate is open (the
    corner stays reserved, so the flag and task rows do not move), and the figure's 32x64 rectangle
    (`LimitedInventoryArmorLayout.Panel.figure`) sits 4 px left of the panel, its top 1 px below the slot column's so
    the head lines up with the helmet slot, with no backdrop of its own (owner 2026-12-07: "人物血量就不需要黑色底边了"). While
    `BodyHealthHudRules.visible` holds (re-read every frame) a second inactive `LimitedInventoryArmorPanel` over that
    rectangle draws the figure and is an obstacle the info card and the guidebook drawer route around; a Touchscreen
    tap on it stays inside (`Panel.covers`).
    Seams: `client/mixin/inventory/LimitedInventoryArmorSlotsMixin` on `LimitedHandledScreen` caches the gate at
    `init` TAIL (`LimitedInventoryArmorSlots.applies`: Wathe's player inventory on a confirmed SparkDLC server; every
    equipment seam reads it through `LimitedInventoryArmorSlots.Gate`, and `panelOf` recomputes the panel on each call)
    and adds the panel as a visible but inactive `ClickableWidget`, the obstacle the info card and the docked guidebook
    route around. It lets Wathe's `getSlotAt` find the five slots, counts a Touchscreen tap on the panel as
    inside, turns an eligible shift-click into one vanilla `SWAP` (or `PICKUP` clicks to and from the second row),
    refuses taking a worn piece onto an empty cursor while no shown slot is free, and puts a cursor piece back into its
    empty slot before a close would send it to the hidden main inventory; the server validates every click with the
    vanilla armour-slot rules and `HeadsetSlot.canInsert`. With the gate open and the figure shown
    (`BodyHealthHudRules.visible`), the same `render` TAIL lets the figure beside the slots answer the mouse
    (`BodyHealthHudRules.partAt` at `Panel.figure`'s origin): the part under it is outlined pale yellow
    (`BodyHealthHud.paintHovered`) and, with an empty cursor, shows its name, `HP current / max` and the
    `client/health/BodyPartStatusLines` right of the figure, following the mouse up and down
    (`BodyHealthHud.partTooltip`, `BodyHealthHudRules.tooltipMouseX`). With a medical stack on the cursor a left press on
    a figure part is a medical use (`client/health/medical/InventoryMedicalUse`, `MedicalPortraitOverlay`: a light blue
    progress ring in the one-pixel gap round the part; Medical items row of the root `CONTEXT.md`). The HUD corner is
    also left empty under the AXMC attachment sheet, which draws the inventory beneath itself
    (`LimitedInventoryArmorSlots.DrawsInventoryBelow`, `showsGatedInventory`).
    The Medium's 招魂 drawer starts 4 px right of the panel (`MediumHauntDrawer.minLeft`).
- `faction/api/KillRewardExemption` (2026-12-14): a rule naming deaths that pay their killer no direct kill reward,
  registered with `SparkFactionApi.registerKillRewardExemption` and read through
  `FactionEconomyRules.paysNoKillReward(victim, deathReason)` inside the kill. Three payers ask it: the custom-faction
  payment (`FactionKillRewardAdapter`), Wathe's own kill money (`mixin.faction.GameFunctionsKillRewardExemptionMixin`,
  the first `addToBalance` of `killPlayer`; its config entry stands after the Black Raven wallet mixin so it is the
  outer wrap) and the Depression fake-death half share. Teammate shares, the civilian-death pool and bounties are not
  asked. The only rule so far is the Potion Gunner's TR shell (`PotionGunnerRules.killPaysNoReward`, by
  `DeathCause.weapon()`).
- `round/settlement/SettlementExclusions`: SparkWitch registers
  `sparkdlc:black_raven`, `sparkdlc:stowaway`,
  `sparkdlc:schrodingers_cat` and `sparkdlc:koko` (2026-12-13, from
  `KokoWinService.register`) unconditionally and `sparkdlc:charon` as a
  conditional role (excluded while he owns no running Soul Moment with a
  soul); SparkTraits (direct call) and SparkStrength (reflection, fails closed)
  read `isExcluded(GameWorldComponent, UUID)` at their own settlement points
  and need no change for a conditional role. `sparkdlc:rival_blades` is also
  conditional: a witch or Team Jiahao pick counts for settlement, unlike an
  undecided, civilian or neutral Blade. A killer pick changes the actual role.
- SparkStrength and SparkAssist are not current Java API consumers.
  SparkStrength reaches `cooldown/api` (store registration,
  `clearItemKeepingForced`) only by reflection and falls back when it is
  missing. SparkAssist reads the match record through
  `client.record.SparkMatchRecordClient` and the faction ids through
  `faction.api.SparkFactionApi` and `FactionRoundEndComponent` by direct calls
  since the fusion (the achievement record events and `death` fields are
  still read by name).
