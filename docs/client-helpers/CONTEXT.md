# SparkDLC Client Helpers Context: Guidebook, Achievements, Settings and Ponder

SparkAssist is a client-only assist mod for Spark Wathe sessions. This glossary
keeps architecture discussion tied to assist behavior instead of sibling role or
talent logic.

## Language

**Client-side assist**:
A local quality-of-life behavior that changes only the player's client experience.
_Avoid_: role feature, talent behavior, server rule

**SparkAssist client settings**:
The persisted local JSON settings for assist choices.
_Avoid_: server config, game settings

**SparkDLC settings screen**:
The one screen, opened from vanilla Accessibility, the pause-menu gear or the Music & Sounds shortcut, that shows every
SparkDLC client setting: SparkAssist's own, SparkWitch's scope settings through `client.scope.ScopeSettingsEditor`, and
Wathe's snow settings. Laid out like Sodium's options (page tabs, grouped rows, a description panel); values apply at
once, and each config file is written once per committed change. Server and admin settings never appear here.
_Avoid_: config menu, mod menu, options screen (vanilla's)

**Boarding sequence**:
`client.hud.rolecard.BoardingHud` follows the destination's private preview and server clock for 15 s during
STARTING (`DrawPreview.FACTION_TICKS`). Neither shot runs in the lobby fade or repeats at the real deal.

- **First 8 s** (`DrawPreview.ENTRANCE_TICKS`): `PlatformScene` loads one of five separate 16×16×32 structures
  from `structure/boarding/`. `PlatformRoute` takes civilians through the QR gate, killers through a maintenance
  passage, witches through a portal to a disused staircase, Team Jiahao through a staff door with ID, and neutrals
  through a vent. `TicketGate` uses two 16×16 textures (`turnstile.png`, `reader.png`). `BoardingPass` rolls the
  phone inward about its long axis (left with the right hand, mirrored with the left), then lowers the screen
  onto the reader. Ceiling and table lanterns use the active, lit `wathe:trimmed_lantern` facing down and up.
  The scan lights the indicator and opens the wings.
  The QR only contains `SPARKDLC:07`.
- **Last 7 s**: everyone sees the train arrive at the same `sparkdlc:platform` (24×15×48; x=1..11, y=2..10 is
  the moving train). `PlatformMarkings` uses local coordinates. `PlatformLight` bakes lamp falloff and occlusion
  per mesh, independent of live gamma. The `boarding_headlights` shader works in carriage coordinates, casting
  both headlights down the track as the train moves. The platform is empty on every route. Only `DuctKick`
  renders the local player's leg at the vent in the first shot. The phone uses the local arm, skin and name.
  All factions share the navy strip with white text; only the faction name takes the faction colour.

`BoardingAudio` switches the entrance ambience to its action cue, then plays the arrival and phone together.
The scene recordings have no shoe sounds. Vanilla step events follow the camera stride and floor material;
only their boarding aliases and the scene cues use `ROUND_MUSIC`. Playback is local and stops on exit or disconnect.

Classic murder and dual select with no alternative for anyone receive only the player's own effective faction
(`DualRoleSelectionComponent.localBoardingFaction`), then start at 15 s without a selection screen. If anyone
has a dual choice, the route uses the dealt base faction (traits wait for the final roles), then the sheet gets
7 s to choose and 3 s locked (25 s total). Self select uses the seat or the viewer's role with their shown
planned traits. Murderous Witch takes the neutral route.

**Round-start role card**:
A client-only paper ticket (`client.hud.rolecard`) that tells a player their own role once per Wathe welcome: a
stub in the role colour with a punched hole, the role name after its gem, the effective faction as a chip (the faction
the trait-adjusted welcome goal speaks for), and the one-line description `role.desc.<path>` (else
`role.desc.<namespace>.<path>`; a role without one gets no card, which today means Wathe's own base roles). Painted
with the guidebook's paper and ink (`ExpressPaint`, `ExpressPalette`), wrapped by the info card's CJK line breaker
(`InventoryInfoCard.wrapParagraph`). `client.mixin.hud.rolecard` observes `RoundTextRenderer.startWelcome`, so the
card follows Wathe's timing and also introduces a role announced later the same way (a player who becomes a Wraith):
it rises above the hotbar as the welcome's goal line appears (220 ticks in), stays 10 s and sinks back
(`RoleCardRules`). It widens 248 / 288 / 328 px until the text fits five lines (seven at most). The name is 2x
(a scaled matrix) where it fits, and normal size on a phone or a GLES translation layer
(`client.render.MobileGlProfile`, shared with the BEAR smoke's `auto`): on 2026-11-27 a phone drew every unscaled
line of the card and left the 2x name blank, with no error. Drawn only on a
confirmed SparkDLC server, in a running round past its fade, for a living player, outside Loose Ends and Discovery,
with F1 off; the `roleCard` setting (General, "Role card") turns it off. It reads the synced role when it rises,
predicts nothing and sends nothing.
_Avoid_: role popup, intro screen (it takes no input)

**Bottom-right HUD portal**:
The one layout of the bottom-right corner (`client.hud.corner.CornerHudStack`), in two zones stacked from the bottom
edge up: the skill zone (active skills, cooldowns, role status) and above it the equipment zone (readouts of the item in
hand: the AXMC ammo line, the magnifier's case, the Apprentice Wand's block) (owner, 2026-12-10: equipment on top,
skills below). A corner feature
registers an element (`register(id, zone, order, element)`) during client start-up; once per frame, at
`InGameHud.render` TAIL, the portal hands each element a slot, skill zone first and lower `order` nearer the bottom, and
the element asks the slot for a row (`row(height[, ceilingBottom])`) only when it has something to show. The skill lines
that predate the portal still draw themselves from three seams of the same pass and only report their top
(`reportSkill`); the portal stacks every registered row above the highest report of this frame or the last (the frame
rolls over at `render` HEAD), and reserves the rows NoellesRoles draws itself by role
(`SaintHudLayoutRules.noellesRolesReservedHeight`). A new corner line registers an element; it never computes its
height from other features' lines.
_Avoid_: shared corner line, corner slot reservation (the per-role guesses the portal replaces)

**Self-select opening screen**:
The full-screen, pure black screen of a self-select round's opening (`client.gamemode.selfselect`, 45 s total:
15 s boarding, then 20 s to choose and 10 s to read per the owner, 2026-12-14). `SelfSelectClient` puts
`SelfSelectScreen` up after boarding while the synced board (`gamemode.selfselect.SelfSelectComponent`) has
a view for the local player, and takes it down when the opening ends. Everyone stays inside through picking
and reading, so unlike dual select it comes back over whatever
replaces it (a container the server opens is closed through the player). Two kinds of screen are left alone:
the vanilla ones that must not be fought (`DeathScreen`, `DownloadingTerrainScreen`, `ConfirmScreen` — the server's
resource pack prompt, a link —, `DisconnectedScreen` and `MessageScreen`), and the game menu with the screens the
player went to from it. Esc first dismisses the emote picker or leaves the chat field. From browsing it opens
the game menu. The opening returns the moment the player leaves the menu. `SelfSelectMenuPath` keeps that exemption to the menu: the path starts
with the menu Esc opened, and a screen joins it only when it is on screen right after a screen of the path handled
a click or a key (Fabric's per-screen after-input events), so the options, what is under them and another mod's
settings are reached whatever their classes are. A screen that comes over the menu any other way (a sign editor or
a book the server opens) is covered, a container always is, and the path is forgotten when the player is out of it
(no screen, the opening itself, a screen that was covered); a protected screen over the menu keeps the path, since
a prompt returns to the menu it came over. Everything shown is the local `View` and the phase, read each frame, so
a pick, the faction's picks, the draw and a re-deal are followed without reopening. `SelfSelectInputGuard` keeps an
input on the frame the player saw: one that arrives after a sync changed the deal (rows, the row read, picks open or
closed, the group, the boxes) but before the next frame is swallowed, and a pick (the button, Enter) is sent only for
the row the last frame drew the button enabled for, so a button drawn "已选" does not fire because the server's
record moved a moment before the click. Syncs that change neither (a faction member's picks) swallow nothing.

The design is a night train ticket on black. The fixed departure clock has two digits and a lamp per second in
groups of five; the lamps fill from the left as the phase runs out, one per second passed, and a full bar is
time up (owner, 2026-12-14). The lights are amber while choosing, mint while reading and coral in the last five seconds of
each phase. The clock stays centred and uses only the synced `chooseTicksLeft()` or `ticksLeft()`. The ticket at
the left names the seat in its faction colour or the viewer's own role. The train badge, mode and phase read
left to right above the role list on the right. In tight spaces the mode drops out first. A faction member
without an offer keeps the faction ticket and sees a lock beside “你的身份已定” during choosing. The button still
depends on `View.picks()`.

- The offer caption stays above the list. Scrolling, dragging and hit testing round to the same whole row.
  The stops run along the list's left side, facing the matching colour bar on the guide's right edge. The
  tinted row with a white name is the open guide. Its stop is filled, the others hollow. Clicking a row,
  Up/Down and Tab/Shift-Tab browse the list, skipping headings. The button points left toward the open guide,
  names the role when it fits and sends `SelfSelectChoiceC2SPayload`. A short button shows its full action on
  hover. The hint and the final result have a coloured edge and extra space between the two statements.
  Enter picks only outside a talking faction. The hint and button follow the last visible row, with extra space on short
  lists. The tallest hint sets the space for all pick states so an acknowledgement or teammate's pick cannot
  move the button.
- The mint check and the name above the button follow the server's `View.choice` even when browsing another row.
  A gold person counts other members who want that role. A visible teammate asking for the same special role
  changes the hint to explain the draw. The last role (`SelfSelectRules.offer`) has a dashed separator, an
  infinity mark and, where it fits, “不限”. Everyone who asks for that role gets it.
- Viewers read their own role, then one row per trait. The Undercover also sees the killers' offer
  (`View.killerOptions`) as a muted reference list with disconnected dashes. When space permits, the banner
  repeats “只看” beside a killer guide's title, even after its list heading scrolls away. Section
  captions in a multi-section list scroll with their own entries. After the draw, pickers read their final role
  first, then the starting role if different, then the traits. The fixed result above the list compares the
  original pick (`options[choice]`) with `role`, showing both names on a miss. No pick means a random draw only
  for a picker.
- The illustrated ticket head and the promotion notice stay in place while the article scrolls. Below 300 px of
  window height the head uses 24 instead of 32 px. The smaller sky and shorter train leave room for the title.
  While choosing, the Witch preview follows the option being read. Every offer except the Grand Witch starts as
  the Bewitched (including the plain Accomplice), following `SelfSelectOpening.startsAsBewitched`. After the draw
  the notice uses the actual `startsAs` and `role`. The article uses `GuidebookResources.catalog` (authored or
  generated by `GuidebookRuntimeCatalog`), `GuidebookArticles.blocks` and `GuidebookContentRenderer.layout` at the
  guide's text size, in Chinese. `ReaderPainter.body` paints the blocks on ivory. The four-pixel scroll fades
  belong to this screen. The full guide keeps its original frame. Demo and source buttons are absent so they
  cannot open another screen over the opening.
- The three `Seat.signals()` groups keep a left column through both phases, including members who keep the deal.
  Only viewers use two columns. Each roster row shows a member and their request or final role. The local row is
  mint on teal, while a hovered teammate gets a dark blue background. On scrolling rosters the heading shows
  the visible range and team size. Killers share the person icon used for the pick counts, with numbers aligned
  before “你” where it fits. Their faction ticket keeps their own number visible when the roster scrolls.
  Their read-only emote log has a single full-width button with a B key, smile and opening or closing arrow.
  Enter still picks while browsing an offer.
  A locked member has no offer with which to resolve `Mate.choice` and sees only whether a mate has picked until
  `Mate.role` arrives. An emote can still name a role because the packet supplies its id.
- Witch faction and Team Jiahao (`Seat.talks()`) also have text and voice. The list retains initial keyboard
  control. Enter or a click in the bottom-left field focuses chat. While typing, Enter sends
  `SelfSelectChatC2SPayload`, Left/Right move the caret, B types a letter and Esc returns to browsing.
  `SelfSelectChatLog` strips control characters and formatting codes from `SelfSelectChatS2CPayload` on arrival.
  Each plain-text message starts beside the sender. The first line reserves the name's width, continuations get
  the full width. Chat, hints, results and promotion notices share the same plain-text wrapper. It keeps closing
  punctuation with the preceding glyph and opening punctuation with the next where they fit. The chat heading
  and messages grow upwards from the bottom of the log. Spare space goes to message breaks and then line spacing.
  `SelfSelectHeads` draws a 16 px strip directly above the input while anyone speaks. Your own microphone comes
  first, then the others in roster order. Heads use the tab skin or the default skin, with mint bars, names when
  they fit and a count for overflow. Mint on teal identifies the local speaker. Five speakers fit in 87 px
  without names, each with an 8 px face and bars beside it. Tighter groups put the bars below each face.
  The log gives up 18 px only between the first voice and the last going quiet.
  The 300 ms hold bridges short gaps. A change in the speaker count within that interval moves no controls.
  The opaque screen covers the ordinary voice HUD (see `docs/core/CONTEXT.md`).
- Click the 16 px smile or press B to open `SelfSelectEmotePicker` above the footer in place of the conversation.
  Arrows move across or down the 4×3 grid, Tab and Shift-Tab step through it, and B or Esc closes it. Each 16 px
  sprite has a one-line label at every GUI size. The measured `short.*` label gives way to `compact.*` on
  narrow keys. The focused face has a mint outline and its complete caption below the divider. The tray can use
  the conversation heading's space and always clears the roster. Opening a microphone only shortens the caption
  area. Long captions reflow and scale to fit. Click or Enter sends. Holding Enter cannot also pick a role.
  `SelfSelectTabs.emoteOption` names the open option for “请让我选” even when another role is picked. It returns
  -1 for every other emote, a stale index or a guide outside the offer. The launcher and tray dim at the limit.
- Only the server echo puts an emote on screen. `SelfSelectChatLog.merge` orders the wrapped messages by chat
  number, emote sequence and part. A scrolled log anchors on all three values. The first part reserves ten pixels
  for the sprite and two for spacing. Emote continuations hang under the caption, reserving at least half the
  column for text. They can start up to one icon earlier to keep a complete role together.
  Both the preview and the echoed caption use yellow (#FFF34F). The role argument in “请让我选%s！” uses the
  same colour as the identity list. `SelfSelectChatLog.Caption` records the translated argument's UTF-16 range
  and colour before wrapping. Each part keeps its own intersection with that range, excluding the sender and
  adjacent punctuation. Ordinary messages stay ivory even when their words match an emote.
  The one-second `SelfSelectEmoteArt.drawPop` animation appears between the roster and the conversation or tray,
  with a sender tag where space allows. When the gap is too small, it temporarily occupies the rule and range
  beside the roster heading. Bursts share that space and never take clicks. The log, draft and focus belong to the
  seat and its members and clear on group change or close. A changed deal closes the picker.

`SelfSelectLayout` owns the drawing and hit boxes. The roster scroll indicator is on the far left and the list's
drag track on the far right. The article's drag track is inside the left edge of the paper, away from the stops.
Tooltips grow inward from the outer edge of the hovered column and clear the clock, banner, promotion, pick
button and input. The list sits at the right edge of the centred layout for every seat. Its position matches
across seats except where minimum widths or the overall width caps apply. All dimensions below are GUI pixels.
These measurements assume three members. The first log capacity also applies to killers. The second applies
while someone is speaking in a named team.

| Window | Viewer reader / list | Team / reader / list | Log lines, quiet / speaking | Cell, killer / named team |
| --- | --- | --- | --- | --- |
| 320×240 | 228 / 80 | 88 / 148 / 68 | 11 / 9 | 21×29 / 21×27 |
| 427×240 | 318 / 91 | 116 / 196 / 91 | 11 / 9 | 28×29 / 28×27 |
| 640×360 | 471 / 135 | 172 / 289 / 135 | 19 / 17 | 41×32 / 41×32 |

At 320×240 the three-column reader still has a 130 px text measure. At 427×240 the article viewport is 163 px
high, or 147 px with a one-line promotion notice. The centred layout caps the line length on larger screens.
`SelfSelectTabs` owns the rows, eligibility and result. `SelfSelectClientGameTest` checks both models, input guards,
menu path, numbered requests, wrapped role colours, chat ordering, picker targets and bilingual labels,
pop placement and speaker packing without a running client.

To look at the screen in the real game: `./gradlew runHudSnapshot -PhudSnapshotMode=selfselect` (dev-only, gametest
`hudsnapshot.SelfSelectSnapshotScene`; opens a client window) runs a real opening per scene on the integrated server
over the local player and stand-in players, lets `SelfSelectClient` put the screen up, and saves every scene at GUI
scale 3 and 2 to `build/run/hudSnapshot/snapshots/ss_*.png`. The opening's clock is held by the harness there, since
no Wathe start attempt runs in its fake round. `ss_witch_shared_pick` shows both row marks while browsing another
role. `ss_undercover_guide` opens a killer's entry from the Undercover's reference list. `ss_reading_won`,
`ss_reading_lost` and `ss_reading_random` cover the three draw results. `ss_killer_emotes` stages a shared pick and
three emotes through the server handler. `ss_locked_killer` shows a request to a killer with no offer.
`ss_emote_picker` opens the tray with B. `ss_emote_pop` adds Enter, checks the actual role echo and captures
the bounce about 300 ms after arrival. `ss_witch_talkers` interleaves text and emotes, feeding the local
microphone and Lumi's received frames directly to `SelfSelectTalkers` during settling.

Signal data for the screen (owner 2026-12-14). The killers' roster is numbered. `View.mates()` holds
`Mate.numbered()` entries in number order (id `Mate.numberedId(number)`, empty name) and `View.selfNumber()` is the
local killer's own number; named mates have number 0. A killer who keeps the dealt role (locked by an admin, or tied
to a partner) also sits in the KILLER seat: `View.picks()` is false, the option list is empty, the role is known from
the first tick, and that killer's roster entry carries the role from the first tick, as a locked witch's does.
`SelfSelectClient.emotes()` is the `SelfSelectEmoteLog` of the
local seat group (killers, Witch faction, Team Jiahao): `SelfSelectEmoteS2CPayload` lines arrive on the client thread
and are kept as `Line(sender, name, number, emote, role, self, arrivedMillis, sequence, afterChat)` (last 50;
`afterChat` = the chat message number the emote follows, `arrivedMillis` on `SelfSelectEmoteLog.now()` for fading);
`send(emote, option)` sends `SelfSelectEmoteC2SPayload` and mirrors the server's limit of two a second (`maySend`).
`SelfSelectClient.talkers()` is `SelfSelectTalkers`: `talking(nowMillis)` gives the roster members of a talking
faction whose microphone is open, in roster order, the local player included, each for 300 ms after the last audio
frame. It is written from Simple Voice Chat's threads by `SelfSelectTalkReceiver` (through the
`sparkdlc_client_voice` entrypoint; without that mod it stays empty) and read on the client thread; only ids on the
roster the client tick last entered are recorded. Both are emptied exactly when the faction chat is
(`SelfSelectClient.forget`, and a change of the group: `SelfSelectEmoteLog.group` equals `SelfSelectChatLog.group`
for a seat that talks). `SelfSelectSignalsClientGameTest` covers both classes without a client.
_Avoid_: role picker (viewers pick nothing), lobby screen, chat screen

**Round-start map briefing**:
`mapintro` captures the server map's configured name and description, starting participant count and effective jump
rule once on `ON_FINISH_INITIALIZE`, then sends one public `map_intro` snapshot. `client.hud.mapintro` waits for the
opening blackout to clear, reveals the lower-left title and two-line description together, then reveals the synced
game-mode name, starting count and jump rule one line at a time. All four stages fade out together after seven
seconds (eight seconds total). A later role welcome never replays it. The opening
count stays fixed; round end, world change and disconnect discard the display.
_Avoid_: live player count, per-role welcome, client-side map lookup

**Task navigation**:
An opt-in aid through which a player manually follows guidance toward one of their unfinished tasks.
_Avoid_: auto-walk, automatic task completion

**Navigation intent**:
Whether the player has enabled task navigation for the current round; a temporary pause preserves that intent.
_Avoid_: route status, visible trail

**Task point**:
A world location that lets a player progress toward an unfinished task, either by performing it there or obtaining its required supplies.
_Avoid_: quest, navigation target (one confirmed task point of an unfinished task)

**Navigation target**:
An unfinished task together with its nearest reachable task point, as confirmed by task navigation. Every unfinished sleep, food and drink task has its own; the primary target is the one the navigation route and trail lead to.
_Avoid_: task list, every task point

**Navigation candidate**:
A task point eligible to become a navigation target under the player's current tasks and access permissions; supplies the player already carries do not remove one. Access counts a door by its lock and the player's own keys and role door abilities, never by whether the door is open, jammed or blasted; a bed's occupancy and a platter's contents count only within 8 blocks of the player.
_Avoid_: assigned task location, current target

**Navigation retargeting**:
A low-priority check for a nearer point of any unfinished task, triggered by player movement or relevant world changes the player can see. A valid route stays visible until an alternate saves at least three metres or twenty percent for ten ticks, and the primary target then moves to it; an unusable target starts a new search immediately.
_Avoid_: resetting guidance on every door swing, closest straight-line point

**Task navigation movement rules**:
The permitted ways of traversing the current map for task navigation, combining the map's movement settings with the player's current movement capabilities.
_Avoid_: map shape, navigation route

**Navigation route**:
The walkable path from the player's position toward the primary navigation target.
_Avoid_: straight-line bearing, task marker

**Navigation trail**:
Short, brighter particle waves that repeatedly start near the player's current route position and progress a limited distance along the walkable route.
_Avoid_: straight beam, task marker, one-way stream

**Navigation compass**:
The top-centred RPG direction strip with one icon per navigation target at its true bearing, all in a single row; the primary target's distance follows the remaining route, the others show their walkable route length.
_Avoid_: actionbar, next-turn arrow

**Navigation target outline**:
An owner-only glowing silhouette of each navigation target's actual model, including both bed halves or the food/drink platter, coloured by task and visible through walls under the existing viewer rules.
_Avoid_: block bounding box, globally glowing block

**Settings store**:
One config file that settings rows write into (`sparkdlc.json`, `wathe.json`); the
**SparkDLC settings screen** saves each touched store once per flush, and "Undo" puts back the values it opened with.
_Avoid_: config manager, save target

**Wathe instinct toggle**:
A client interpretation of Wathe's `key.wathe.instinct` as hold or rising-edge toggle behavior.
_Avoid_: instinct ability, highlight rule

**Key combination**:
A key binding that needs Ctrl, Alt and / or Shift held with its key ("Alt + V"). Any binding of vanilla's Controls
screen can be one, the mod's or not; a binding without modifiers is a plain binding and behaves exactly as in vanilla.
While all its modifiers are held, a press of the key goes to the combination alone and the plain bindings on that key
get nothing (of several combinations, the one with the most modifiers); otherwise the plain bindings get the press,
whatever modifier is held, so Shift + W still walks. Letting go of the key or of a modifier releases it. Whoever got
the first press of a key, the combination or the plain bindings, keeps that key until it comes up, so letting go of
Alt before R does not start a reload and pressing Alt while R is held does not unload. Two bindings share an input
when key and modifiers are both the same. Controls warns about shared inputs except for attack with TACZ shoot and
use with TACZ aim, where the main hand determines the action. Wathe's key suppression and the Kidnapper lock still
reach every binding on the same input. Alt + T stays independent of chat on T. The modifiers belong
to the key they were chosen with: on its default key a binding has its default modifiers (none, except Alt for TACZ's
unload and config keys, "Alt + R" and "Alt + T"), on another key none until the player chooses some, so vanilla's
Reset brings a default combination back.
Kept under `keyCombos` in `sparkdlc.json` together with the key they were chosen for, and applied only while the
binding is still on that key; `options.txt` holds the key alone, as in vanilla.
_Avoid_: hotkey, shortcut, chord, modifier key (one part of a combination), shared key (plain bindings on one key)

**Key capture window**:
The small window vanilla's Controls screen opens over itself when a row's key button is clicked, in place of vanilla's
"press a key while the row is highlighted", which takes the first key and so could never take a **Key combination**.
It binds the next key or mouse button together with the Ctrl / Alt / Shift held at that moment; a modifier key pressed
and let go by itself is bound as a plain key, so sneak can still be Left Shift. Esc cancels and changes nothing; the
Unbind button clears the binding (in vanilla Esc does that). A click of any mouse button on one of the window's own
buttons is never taken as a mouse binding.
_Avoid_: rebind popup, key dialog, settings page (it is no part of the **SparkDLC settings screen**)

**Event sound volume**:
A user-facing `0.0..2.0` multiplier (a 0-200 % slider) applied only to cataloged event sounds after vanilla sound
category volume. Above 1 the sound's OpenAL `AL_MAX_GAIN` is raised to match (`client.mixin.settings.SoundSourceMixin`),
since OpenAL otherwise caps a source at 1.
_Avoid_: master volume, music volume, global sound volume

**Event sound group**:
A named settings row that maps one assist volume slider to one family of event sounds.
_Avoid_: sound category, channel

**Event sound master volume**:
One more `0.0..2.0` multiplier applied on top of every **Event sound group**'s volume; like the groups, it never
touches a sound outside the **Event sound catalog**. Group times master is capped at 2.
_Avoid_: master volume (vanilla's), global volume

**Audio page section**:
How the **SparkDLC settings screen** lays out **Event sound group** rows: train and round sounds, the rest of Wathe's
own sounds (doors, locks, blocks and machinery, knife and bat, revolver and derringer, grenades, shop), then role moments by
faction (any role, then the mod's gear and sabotage that belong to no one role, killers, neutrals, Team Jiahao,
civilians, witch faction), then traits by category. A role row reads "role ·
sound" with the role's guide colour; it is shown only while the mod that plays those sounds is installed and the sound
manager knows its sample. Sections fold, and the folded state is remembered in `sparkdlc.json`. Each row can play a
**Sound preview**: one representative sound on its in-game category, through the normal sound system so every volume
applies, one at a time and at most ten seconds.
_Avoid_: sound category, channel, tab

**Event sound catalog**:
The explicit whitelist of sound-event identifiers and selected resource identifiers that SparkAssist may scale.
Every event of the mod's own `assets/sparkdlc/sounds.json` is in it (`verifyEventSoundCoverage` fails the build
otherwise); Wathe and NoellesRoles sounds are in it only where listed. An event whose sounds.json entry points at vanilla
or Wathe audio is listed by event id only, so that audio keeps its volume wherever else it plays.
_Avoid_: all mod sounds, auto-discovered sounds

**Streamed sound buffer**:
Every streamed sound (music, long ambience, of any mod) is read into memory on the worker thread that opens it
(`client.sound.StreamedSoundBuffer`, `client.mixin.minecraft.SoundLoaderStreamedBufferMixin`). Vanilla interrupts the
sound thread on every `SoundSystem#stopAll` (joining, changing world or server), and an interrupted read closes the
one file channel of the mod jar it reads from: nothing in that jar loads again until the game restarts, so every sound
of that mod that had not played yet is silent. With the buffer the sound thread reads no jar for any stream opened by
`SoundLoader#loadStreamed`; a sound instance that supplies its own stream (Fabric's `getAudioStream`) is not covered.
_Avoid_: preload, sound cache

**Sound load failure log**:
One warning per sound file whose load fails (`client.sound.SoundLoadFailureLog`, hooked at the two loads of
`SoundSystem#play`). Vanilla drops such a sound without a log line.
_Avoid_: missing sound warning (vanilla's, for an event without a sounds.json entry)

**Listener gain guard**:
The master gain is handed to OpenAL only as a value it accepts (`client.sound.ListenerGain`, at vanilla's
`SoundListener#setVolume`): below zero becomes silence, a value that is not finite leaves the gain as it was. Wathe's
round fade asks for a negative gain for about two seconds at each round start and end; OpenAL's refusal used to stay
in the context, and the next sound to start was dropped and its source leaked.
_Avoid_: volume clamp (the category sliders are clamped elsewhere, by vanilla)

**Client sound runtime**:
The client playback path where SparkAssist recognizes cataloged sounds, applies
event sound volume, and refreshes active sound categories.
_Avoid_: server sound playback, sound registration

**Optional sibling mod support**:
Identifier-based support for known Wathe, NoellesRoles, SparkWitch, and
SparkTraits sounds without owning those mods' role or talent logic.
_Avoid_: required sibling mod, shared role system

**Personal inventory guide**:
A non-modal reader at the left edge of Wathe's live inventory follows role changes. Its dark blue-green enamel
surface has fine grain, a faint mint faction watermark and a bright resize grip. The long banner shows the complete
**Chapter plate** illustration in its original proportions. A caption joins its bottom edge, with a role gem, a
double-size name that wraps, and nothing else (owner 2026-12-14: the redesign adds no text). Green, red, blue, purple and gold
keep their meanings with lighter inks on the dark background.

The Role and Traits tabs switch between the current role and observed round traits. On narrow drawers, the
heading ends in an ellipsis, then tab labels shorten to initials. A **Full guide key** hint too long for the drawer
ends in an ellipsis. Chapter headings have separate plus/minus controls. The first section and
first trait start open. Fold choices for the others are remembered independently until the game restarts.

Opening and closing slide horizontally over 200 ms. Only the toggle at the middle of the moving edge remains
visible and clickable when closed. Its tooltip names the **Full guide key**, the only way to the whole guide
from this inventory. Dragging the right edge reflows the text and remembers the width across inventory reopens.
The page starts at the top margin. The body figure beside the equipment slots and all shop and inventory controls
stay clear. At GUI scale 3 a 1.5× reading canvas matches the physical pixel size of text, images and spacing at
scale 2. The right-hand owner trait/skill card keeps its native sizing and presentation.
_Avoid_: embedded full guide, modal shade, cropped long banner

**Full guide key**:
X (rebindable in controls) opens the centered guide in play and from inventories. Its first opening in a
round selects the current role; later openings restore the browsed entry and scroll, including after a role change.
Opening an inventory does not consume that first-opening selection. Escape, the inventory key (E), the guide key
(X) and both close buttons exit the complete guide directly, preserving the browsed page. A focused search field
keeps every key instead, so a query can contain E or X; Escape then only leaves the field. In an inventory the key
does nothing while a text field has the keyboard (the creative search box, the recipe book's search through
`client.mixin.guidebook.RecipeBookWidgetAccessor`). The physical keyboard press is observed before vanilla routes shared
keys: the default X also loads creative toolbars, and rebuilding that map otherwise sends every X press to the
vanilla binding. The physical edge and binding queue coalesce into one opening on the client tick.
Wathe's map vote screen (`MapVotingScreen`, opened by Wathe over everything when a vote starts) carries the same key
and the inventory's book button in its top-right corner (`GuidebookInventoryButton.addToMapVote`), with the vote
screen as the guide's parent; both are off during the roulette (`GuidebookEntryPoint.onMapVote`), when Wathe puts its
screen back every tick.
_Avoid_: per-inventory auto-jump, inventory-only shortcut

**Guidebook decoration**:
The full guide opens as a railway timetable. A dark enamel directory sits beside an ivory reader, joined by
two clips. The columns measure 158 and 400 GUI pixels at 640×360 and 115 and 292 at 427×240.
Mint highlights the selection and gold identifies roots and earned marks. Row tips show shortened names in full.
The search well, tree, scroll tracks, close controls and reader use the same geometry for drawing and input.
Guide-only inks and strokes live in `GuidePalette`, `GuidePrint` and `DrawerPaint`. Other Express screens retain
their shared palette and artwork.

The faction ornaments include a **Chapter plate**, watermark sigil, ribbon bookmark, **Closing seal**, steam
and rim foliage. The owner info card retains its own ornaments. The **Round seed** fixes variations, and dynamic
textures cache the detailed pixels. No ornament covers a directory or card row. `guidebookDecor` selects off,
light, medium or full. Off keeps a plain title and removes the seal. `guidebookFoliage` controls plants separately.
_Avoid_: theme, skin, texture pack, resource pack, changing shared Express inks

**Guide text size**:
The `guidebookTextSize` setting (small / standard / large / larger) for the guide screen's article body: each step
adds one screen pixel per font pixel at the current GUI scale (scale = (guiScale + step) / guiScale, at least one
screen pixel), so the pixel font stays sharp. The body is laid `measure / scale` wide and drawn magnified; the page
header, directory and the inventory side panels keep their size. Article line spacing is 13 GUI pixels before
scaling. Callouts use a tinted inset and section markers share the heading’s colour.
_Avoid_: zoom, font scale

**Decoration set**:
The page (whose **Chapter plate** and **Emblem** are shown) and its theme colour, plus the faction's fallback
scene, sigil, foliage, accent colour, seal mark and charm. The faction part comes from the entry's tab and
faction group (the directory's own grouping); the entry's optional JSON `decor` object overrides single members.
The accent (ticket edge, ribbon and closing seal) is the directory group's faction colour, so killer traits are red like
killers, and grey for pages of no faction (global traits, the basics, credits, no role). A player's set is the set
of their role's page.
_Avoid_: theme, style preset

**Chapter plate**:
The scrolling ticket at the head of an article. A perforated seam divides a dark title stub from the illustration.
The role or entry name uses double-size type when it fits and up to two native-size lines otherwise. The earned
mark has its own line. The fixed band shows the faction or group, then the running title and section as the page
scrolls. The picture is 56 GUI pixels tall. Its stepped frame adds three pixels per edge, and the entire heading
uses 75 pixels including spacing. With decoration off or a text column narrower than 160 pixels the title uses 35.

Hand-made plates (`guidebook_plates/<namespace>/<path>.png` and `.json`) use paper, three inks and four
theme tones. A wide page shows all 256 columns at native size. A narrow page crops around the recorded focus.
Missing art gets a seeded scene from the **Decoration set**, composed for the available width. The frontispiece
and the **Personal inventory guide** use the illustration without the title stub.
_Avoid_: banner for the full guide, separate header image, stretched artwork, cover

**Emblem**:
An entry’s optional woodcut of up to 17×17 pixels, keyed by entry id. It prints in the page’s theme colour on
a light carrier inside the **Chapter plate**. If the crop would clip it, a winged medallion on the title stub
holds it instead. A procedural scene can supply its own focal detail when the entry has no emblem.
_Avoid_: icon, avatar, portrait, faction seal

**Closing seal**:
A faction wax seal between two hairlines follows the article and its optional source button. It scrolls with the
page and only appears at the end.
_Avoid_: stamp, footer

**No-go zone**:
A rectangle decorations may never paint over: band text, buttons, the text column, the scrollbar gutter,
directory rows, the HUD band, panel interiors and the binding clips on both facing rims. Enforced per pixel.
_Avoid_: hit box, obstacle (the directory's placement term)

**Round seed**:
A value fixed when a round starts that picks this round's decoration variants (stars, trees, curls, vines) and
is kept after the round ends so the lobby and title screen show the last round's look.
_Avoid_: world seed, random

**Card decoration**:
The role card's and the trait card's call into the guidebook's `GuidebookDecorApi` (each through its own
`GuidebookCardDecor`) at two points of their card draw; a failure disables that card's decoration for the session.
_Avoid_: dependency, mixin

**Page source** ("查看源码"):
The source code behind a guidebook page, read in the game: the full guide ends an article with a "查看源码" button when
`client.guidebook.source.GuidebookSources.has(entry id)`. The files come from one generated client resource,
`assets/sparkdlc/guidebook_source/sources.zip` (`index.json` + `files/<origin>/<path>`; a zip because a resource id
cannot hold an upper-case Java file name), packed at build time by `bundleGuidebookSource`
(`gradle/guidebook-source.gradle`) and never committed. The resource reload only remembers the resource; the zip is
read on first use and one file is unpacked when first shown; a missing or broken zip means no page has source, never a
crash. Pure model in `guidebook.source`: `SourceIndex`, `SourceArchive` (random access to the zip in memory) and
`JavaHighlighter`, a hand-written lexer that colours by spelling and never throws.
To add a page's source: add rows `entry id <TAB> origin <TAB> path or glob` to `tools/guidebook-source/map.tsv`
(format at its top; origin `sparkdlc` for this repository, `wathe` / `noellesroles` for a file kept under
`tools/guidebook-source/upstream/<origin>/` with the upstream licence and a `SOURCE.json` whose version is the pinned
one), then `./gradlew build verifyGuidebookSource`.
The button is appended by `GuidebookScreen` (the typesetter's `sourceLabel`; ornament kind `SOURCE`, the demo button's
strip with a `</>` plate), after the last block and above the tailpiece; never on the credits page, and not in the
inventory drawer. Clicking it turns the reader pane into the **source view**: same frame and band (band text
"title › File.java"), a dark editor panel with a mint active tab and a separate status strip. The
watermark, plate, seal and ribbon stay hidden in this view. State and input are
`client.guidebook.source.SourceView`, drawing is `client.guidebook.ui.SourcePainter`, geometry and the character grid
are the pure `guidebook.source.SourceViewLayout` / `SourceGrid`. The view is never persisted: a reopened guide shows
the article, and leaving the view restores the article's scroll.
- File strip: "返回正文", the file tab (click for a drop-down list of every file, scrolling when long), "n / m",
  previous / next. An upstream file shows its origin's name beside the file name and in the list, and its tab
  underline takes the origin colour; on a narrow strip the back label, then the count, then the name's tail are given
  up, in that order.
- Code: line numbers, no wrapping, light syntax colours per `SourceTokenKind` on dark enamel. The font is the built-in
  `minecraft:uniform` (GNU Unifont, covers CJK), each character drawn alone and centred on a 4 x 9 px cell, two cells
  for a wide glyph: the game's fonts are proportional, so a line drawn as one string would not keep its columns.
  A file is highlighted and laid on its grid when first shown and kept for the life of the screen; only visible lines
  and columns are drawn. A file whose text is missing shows one muted line.
- Status line: origin name and version, licence, path (leading folders dropped first when it does not fit).
- Input: wheel scrolls lines, Shift + wheel or a horizontal wheel scrolls columns, the vertical thumb drags;
  Page Up / Page Down / Home / End; Left / Right or `[` / `]` switch file. Escape closes the file list, then leaves the
  view, and only then (pressed again) closes the guide; the guide and inventory keys keep their meaning. Choosing an
  entry in the directory leaves the view for that entry's article.
_Avoid_: authoring the button in the page JSON, committing the zip, a row for an entry id no page has, drawing a code line as one string

**Source origin**:
Where a bundled file comes from, shown beside it with version, repository and licence: `sparkdlc` (this mod, the
project version) or a pinned upstream snapshot.
_Avoid_: mod id, namespace

**Hidden achievement**:
A local achievement that is invisible until earned: no icon, title, placeholder, count or progress before that.
Its id is stored in players' saves and must never change once released.
_Avoid_: advancement (the vanilla server-side system), quest, challenge (a vanilla frame name)

**Achievement level**:
An achievement's difficulty, Level 1 to 5. It picks the frame (1–2 task, 3–4 goal, 5 challenge) and is shown as
"Level x" before the description and in the toast heading ("Level x 成就达成").
_Avoid_: frame (derived from the level), tier, rarity

**Achievement save**:
One account's local file at `config/sparkdlc/achievements/<account uuid>.json` with the unlocks in unlock order
and the **General round stats**. Never sent to a server; offline and bot rounds count the same as online ones.
A save the pre-fusion jars left at `config/sparkassist/achievements/` is copied over on the first start
(`legacy.LegacyFiles`; the old file stays as the backup), and stats keyed by an old id are folded into the current
id when the save is read: counts are added, sets united (`legacy.LegacyAchievementSave`).
_Avoid_: progress, server data

**General round stats**:
Per-account counts of rounds, wins, deaths and tasks, per role and per faction, food and drink finished, and the
roles killed per **Kill group** (for ever, and since the last death in that group). Named after play, never after an
achievement, so the save reveals nothing about what is left to find.
_Avoid_: achievement progress, counters

**Kill group**:
Which side a kill was made from, judged by the killer's role and effective faction at that moment: police (one of
the eight police roles while civilian), killer (effective killer faction) or Grand Witch. Police and killer keep a
streak set that lasts one life across rounds and is emptied when the player dies in that group.
_Avoid_: faction (a kill group is narrower), kill count

**Round settlement**:
The moment a tracked round becomes inactive after Wathe's round-end result arrived and the player held a role: the
stats are updated, achievement conditions run and new unlocks toast. `/stop`, disconnects and late spectators never
settle.
_Avoid_: round end (the Wathe event), evaluation tick

**Match record**:
Wathe's server-side event log of a round (deaths with killer and reason, purchases, tasks, poisonings, item and
skill uses) that SparkFactionAPI hands to clients at round end. Missing on servers without that support, in which
case record-based achievements cannot be earned that round. Its ticks are record ticks, counted from the server's
match start; what the client saw itself counts round ticks from the first live tick it saw, and the two agree to
within network latency.
_Avoid_: replay (the SparkFactionAPI screen), chat replay

**Match timeline**:
The queries rules use over one round's **Match record**: the role and effective faction a player had when an event
happened, kills (never dying by your own hand), deaths and psycho windows.
_Avoid_: final role (Wathe's round-end result, which is only the last role)

**Achievement page**:
The extra tab SparkAssist adds to the vanilla advancements screen, only in this client's advancement tree. Earned
achievements sit on a track in unlock order; the tab is never reported to the server and does not exist before the
first unlock.
_Avoid_: advancement tab (any server tab), achievement screen

**Demo**:
A short animated scene played by the optional Ponder (思索) mod, opened from a guide page's **Demo button**. An
**Item demo** is keyed to the item's id, so Ponder also plays it when the player holds W over that item; a **Role demo**
(`sparkdlc:roles/<namespace>/<role>`) is opened only from the guide and needs the mod that owns the role. Demos need
a loaded world, so the guide hides demo buttons on the title screen and whenever Ponder is missing.
_Avoid_: video, tutorial clip, cutscene

**Demo button**:
A full-width mint ticket with a separate play symbol opens a **Demo**. Its page block
(`{"type": "demo", "scene": ..., "text": ...}`) takes no space when the demo cannot play.
_Avoid_: link, play icon

**Actor**:
A player figure in a **Demo**, every face a shade of its role's own colour (`Role.color()`), with a name tag in that
colour. Standing actors are drawn by the vanilla player renderer, so Wathe's arm poses and held items look as in a
round; a killed actor becomes Wathe's body, face down where it faced.
_Avoid_: NPC, mannequin, armor stand

**Stage**:
The structure a **Demo** plays on (`assets/sparkdlc/ponder/**.nbt`, y = 0 is Ponder's base plate), built from
Wathe blocks by a local generator script.
_Avoid_: map, schematic world

**Hotbar wheel**:
A client-only radial view of the hotbar (`client.hotbar`, owner 2026-12-07: "按一个键可以调用一个轮盘出来（数量为快捷栏
数量）。轮盘就是快捷栏"). Holding its key (`key.sparkdlc.hotbar_wheel`, default Z (R is Iris's shader reload), in Wathe's key category) opens one
ring segment per hotbar slot on the wheel around the crosshair, clockwise from twelve o'clock, each with its item (count,
durability and cooldown drawn as on the hotbar) and its hotbar key; the slot in hand has a brass rim, the highlighted
one is brass, and the hub shows the highlighted item's name (else the one in hand, else "空手"). The mouse moves a
pointer instead of the camera; letting go of the key picks the segment pointed at, or nothing if the mouse never
aimed. A tap (under 250 ms, no aim) leaves it open until a left click or another press picks; a left click always
picks, a right click closes, the scroll wheel steps the highlight. Walking is untouched; attack, use, pick-block and
the hotbar scroll never see a press while it is open (`client.mixin.hotbar.HotbarWheelMouseMixin`, priority 500 so its
HEAD hooks run first; side buttons and a mouse button the wheel key is bound to pass), and the camera stays still
(`HotbarWheelLookMixin`, priority 1100, the outermost wrapper of `changeLookDirection`, so scope scaling and the
Perfumer drift never move the pointer). Once any screen is open the wheel neither takes input nor draws. A pick is one press of that slot's vanilla hotbar key
(`HotbarKeyPressAccessor` on `KeyBinding.timesPressed`) at the start of the tick, read by `handleInputEvents` in the
same tick, so every lock on the number keys (Kidnapper, Partygoer carry, Serial Killer, M67, stuns, remote views,
Last Escape) applies unchanged and nothing is sent of its own. Closed by any screen, the F1 HUD toggle, losing the
mouse, death, spectating and every connection edge; a wheel closed with its key still down stays shut until release.
Which slots are on the wheel, and in which order, is the player's (owner 2026-12-07: "进入轮盘 UI，然后让他们自己绑定对应
的快捷格（就是 1-9，或者别的）"): `hotbarWheelSlots` in `config/sparkdlc.json`, nine positions clockwise from twelve
o'clock, each a hotbar slot (stored 0-based, 0 to 8) or empty (-1), no slot twice (`HotbarWheelBindings`; default
slot 1 to 9, stored `[0, …, 8]`). The wheel in play shows
only the positions that pick a slot, in that order, so emptying positions leaves fewer, larger segments; with none
left it does not open. Edited in `HotbarWheelEditScreen` (Settings, General, Controls, "快捷栏轮盘", a `ScreenOption`
row that takes part in Undo and Reset page): click a position, then a hotbar cell under the wheel or that slot's
hotbar key (a key also moves on to the next position, its repeats are ignored); right click, Delete or the empty cell
clears it; a slot already at another position swaps with it. Nothing is focused when it opens, so the Enter that
opened it never lands on Reset; coming back, the settings screen focuses the row again. State machine `HotbarWheelSession` (no Minecraft classes, segments only;
`HotbarWheel` maps segments to slots), drawing `HotbarWheelHud`, shapes and colours shared with the editor in
`HotbarWheelRing`.
_Avoid_: weapon wheel (it holds every hotbar item), radial menu screen (it is no `Screen`)

**Underworld look**:
What the second phase of a Rain-Prayer Village round looks like (owner 2026-12-15): terrain fog from 8 to 48 blocks
for a living Operator and to 64 for everyone else, souls and all spectators alike, with a dark green fog colour under a dark violet sky.
`RainVillageUnderworldLook` fades it in over 3 s and out over 2 s from `RainVillageRoundComponent.inUnderworld()` alone
and resets it on a world change. Three mixins (`client.mixin.gamemode.rainvillage`): the fog distance at the
`setupTerrain` call site of `WorldRenderer.render` (the Sack Ghost realm fog's point, so Sodium's culling sees it), the
fog colour where `BackgroundRenderer.render` samples the biome's, and the return of `ClientWorld.getSkyColor`. It only
ever shortens the fog, so Blindness, water and the realm's nearer fog win; the Specter's Otherworld keeps its own
colours, the Blind's view its own distance. No shader, block change or music.
_Avoid_: realm (that is the Sack Ghost's), Otherworld (the Specter's)

**Keepsake row and objective markers**:
How a Rain-Prayer Village round with objectives shows them (owner 2026-12-15), both from `RainVillageRiteComponent`
alone (`client.gamemode.rainvillage`, every number in `RainVillageRiteLayout`). The row (`RainVillageRiteHud`) is for
every member of either side, the waiting dead too: the keepsakes as 16 px icons (dim = with its dead one, plain =
carried, pulsing = on the ground, gold mark = offered) and offered / all, at the top right under money, team wallet and
mana (`WitchManaHudRenderer.columnBottom`); it moves under the task compass or the Sack Ghost's realm panel where they
would touch. The markers (`RainVillageRiteMarkers`) are for living Operators alone, in both worlds: an icon through
walls at every bound place, fallen keepsake and the altar, smaller and fainter from 12 to 80 blocks away; only the one
nearest to the crosshair, within 10 degrees, has its name and distance. The altar is larger and breathes while the viewer
carries something or everything is offered. F1 hides both, any open screen the row, Blindness the markers.
_Avoid_: item, waypoint

**Safety rule for unrelated roles/talents/sounds**:
The rule that anything outside the named assist case must keep previous behavior.
_Avoid_: broad audio suppression, role rebalance, talent patch

## Relationships

- **SparkAssist client settings** store one **Wathe instinct toggle** mode and
  one **Event sound volume** per **Event sound group**.
- The **SparkDLC settings screen** is the only UI for **SparkAssist client settings** and for the scope settings; it
  owns no values itself (each page edits its feature's store).
- A player chooses a **Key combination** only in the **Key capture window** of vanilla's Controls screen; the
  **SparkDLC settings screen** has no row for it, although its modifiers are kept in `sparkdlc.json`.
- Each **Event sound group** owns one or more identifiers in the
  **Event sound catalog**.
- The **Client sound runtime** consults the **Event sound catalog** before
  applying any **Event sound volume**.
- **Optional sibling mod support** contributes known identifiers to the
  **Event sound catalog**; it does not make SparkAssist responsible for sibling
  role or talent state.
- The **Safety rule for unrelated roles/talents/sounds** overrides convenience:
  no catalog match means no volume change.

## Example Dialogue

> **Dev:** "Can we lower Corrupt Cop Moment music with SparkAssist?"
> **Domain expert:** "Yes, because it is an **Event sound group** backed by
> identifiers in the **Event sound catalog**. Do not lower unrelated
> NoellesRoles sounds unless they are explicitly added to that catalog."

## Flagged Ambiguities

- "Sound category" can mean vanilla categories such as `AMBIENT`, `MUSIC`, or
  `PLAYERS`; SparkAssist's user-facing concept is **Event sound group**.
- SparkTraits sounds are cataloged as **Optional sibling mod support** and are
  mirrored in `fabric.mod.json` `suggests`; this remains identifier-only and does
  not create a runtime dependency.
- "Instinct" can mean Wathe highlight behavior or SparkAssist's
  **Wathe instinct toggle**; this context uses it only for the local key mode
  assist.
- "Modifier" means Ctrl, Alt or Shift held with another key as part of a **Key combination**; Left Shift bound by
  itself (vanilla's sneak) is a plain binding's key, not a modifier.
