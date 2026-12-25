# CLAUDE.md

Guidance for working in this repository.

## Project

**CrownCore** (formerly "Crown Championship Utilities") — a Fabric client/server mod for
**Minecraft 1.21.11** (Java 21). Version 2.0 is the whole client side of the Crown Championship event: a HUD for every
game, team panel, player list, results, records, replays, profiles, the website's archive, pause menu and settings, next
to the older kill feed, broadcast scoreboard, loading screen, cutscene editor, resource-pack handling and version
handshake. It started as NGoedix's *Video Player* mod, but all video/music playback, the TV/radio blocks and the
WaterMedia dependency are gone; the only video left is the loading screen's clips (JCodec, pure Java). The mod registers
**no blocks, items or commands server-side**.

- Mod id is still `videoplayer` and the base package is `com.github.NGoedix.videoplayer`
  (the rename to "CrownCore" is **display-name only** — see `fabric.mod.json`). Do not rename the id or package. Mod
  assets live under the `crown` namespace.
- The other half is the Paper plugin **CrownChampionshipUtils** (its own project, own README). It reads the event's
  Skript variables and tells the mod what is going on. A change to a data key needs both sides.

## Build & run

```powershell
.\gradlew.bat compileJava        # fast compile check (use --offline if deps are cached)
.\gradlew.bat build              # full build -> build\libs\ (main jar = the one without -sources)
.\gradlew.bat runClient          # launch a dev client; use the IDE Debug config for hot-swap
```

Runtime mods needed alongside this one: **Fabric API** (required). Nothing else: **no WaterMedia, no Kotlin and no
Noxesium**. The only library is **JCodec 0.2.5**
(pure-Java H.264 decoder, no natives), jar-in-jar'd via `include` in `build.gradle`.

## Mappings gotcha (important)

Uses `loom.officialMojangMappings()`, but this 1.21.11 layered mapping set **renames some classes**
vs. classic Mojmap. Code in this repo uses, and you should use:

- `net.minecraft.resources.Identifier` (NOT `ResourceLocation`); factory `Identifier.fromNamespaceAndPath(ns, path)`
- `net.minecraft.client.DeltaTracker` (second arg of `HudRenderCallback.onHudRender`)
- `GuiGraphics`: `fill`, `drawString(font, String|Component, x, y, color)`, `blit(RenderPipelines.GUI_TEXTURED, id, ...)`,
  `blitSprite(RenderPipelines.GUI_TEXTURED, id, x, y, w, h, color)`, `renderItem`, `guiWidth()/guiHeight()`

When unsure of a mapped name, **verify against the loom tiny file instead of guessing** (format is
`official  intermediary  named`):
`~/.gradle/caches/fabric-loom/1.21.11/loom.mappings.1_21_11.layered+hash.*/mappings.tiny`

Mixins live in `com.github.NGoedix.videoplayer.mixin` and are declared in
`src/main/resources/videoplayer.mixins.json` (client-only entries go in its `client` array). Loom
remaps mixin refs in-place, so there is **no separate refmap file** in the built jar — that is
expected. There is no access widener.

## Layout

- `VideoPlayer.java` — `ModInitializer`: only registers the `crown:play` payload type (both sides).
- `client/ClientHandler.java` — `ClientModInitializer`; wires up the older features, then
  `client/Features.register()`, which starts everything new in 2.0. The order there is the drawing order of the HUD and
  the order of the pages. `LoadingScreen` registers last so it covers everything.
- `client/` — also `Pages`, `CrownCommand`, `CrownKeys`, `CrownServer` (Crown-server detection), `HideUiBlocker` (F1 block).
- `network/PacketHandler.java` + `network/packet/PlayBroadcastMessage.java` — the `crown:play` channel.
- `state/` — what the server says about the event (`CrownState`, `GameData`), the fixed facts (`Games`, `Teams`), `Demo`.
- `kit/`, `kit/widget/` — drawing, type, colours, motion, icons, sounds, screens and widgets. Everything 2.0 draws with.
- `hud/` — `HudPiece`, `Hud`, `HudLayout`, `Notices`, `Scenes`; `hud/games/` one HUD per game; `hud/edit/` layout editor.
- `team/` team panel, `tab/` player list, `spectate/` spectator bar and keys, `moments/` banners, `recap/` results,
  `media/` pictures from the server, `pause/` pause menu, `ready/` ready check, `settings/` options and their screens.
- `records/` personal bests, `profile/` sticker album, `events/` past events, `web/` the website's data behind those two.
- `replay/format` file format and store, `replay/record` recorder, `replay/play` playback, `replay/ui` list and viewer.
- `stream/` streamer mode, `update/` update notice and the gate in the server list.
- `killfeed/`, `scoreboard/`, `loading/`, `cutscene/`, `anticheat/`, `packlog/`, `combat/` (client-side bow arrow
  prediction), `mixin/`.

## Kit and look (`com.github.NGoedix.videoplayer.kit`)

**Only pack art.** The owner's rule: no new textures, icons or sounds. Every picture comes from the event's resource pack
through `kit.Art` (`Art.pack("_fonts/coin")`, `Art.crisp(...)`) or `kit.Icon` (by name). `Art` takes the live
`mcc:textures/...` file while the server's pack is loaded, so seasonal changes show up by themselves, and otherwise the
copy under `assets/crown/textures/pack/`. Those copies are written by `python tools/sync_pack_art.py [pack folder]`, which
**empties that folder first**: to bundle another picture add it to `wanted()` there, never copy one by hand. Sounds
(`kit.Sfx`) are the pack's and vanilla's. Surfaces, bars and lines are drawn in code with `Kit` / `Draw`.

- `Draw` quads, lines and images on float coordinates. Clip with `Draw.clip`/`unclip`, never `g.enableScissor` (it rounds
  a scaled rectangle and cuts letters off). `Kit` panels, gold plates, strips, gauges.
- **Few elements per frame:** Minecraft compares every GUI element with those already drawn, so the cost grows with the
  square of their number. Put loose fills between `Draw.begin()` and `Draw.end(g)` (one element for the whole shape);
  outlined letters go through `Type.big` (`Lettering`, one element). Every HUD piece opens its own stratum in `Hud`.
- `Type` — `title` is the event's lettering (font `crown:title`, bundled as `font/hud.ttf`; keep `hud_font_license.txt`
  next to it, the font is CC BY-SA 3.0), `body` is Minecraft's font, `gold` the one big number. Also the wording of numbers.
- `Motion` easing and `Glide`; ask `Motion.reduced()` before sliding or counting. `Ink` colours, `Heads` faces.
- Pages extend `CrownScreen` (backdrop `PAGE`, `VEIL` or `CLEAR`): `build()` adds widgets from `kit/widget`, `paint()`
  draws. The look: solid enamel with cut corners, gold title plates over the edge, sentence case, no all caps, no emoji,
  no flat translucent boxes. The kit in one picture: `/crowncore demo kit`.

## Event state and wire contract (`state/`, plugin `com.crown.state`)

`crown:play` carries plain UTF-8 bodies both ways. On join the mod sends `version;<v>` and
`hello;state,moments,recap,records,media,ready,spectate`; the plugin sends state only to clients that said hello, and only
what changed. A new capability goes into that list in `ClientHandler`.

`state;<topic>;<json>` → `CrownState.receive` → records plus `CrownState.Listener` callbacks. Kept topics:

| Topic | Content |
|---|---|
| `event` | `{id,name,phase,game,num,of,mult,map,round,rounds,played,hold}`; phase = lobby, intro, dome, voting, countdown, live, break, results, dodgebolt, finished |
| `teams` | `[{id,n,name,rgb,icon,coins,game}]`, coins = event total (multiplied), game = this game |
| `players` | `[{u,n,t,c,g,k,d,a,s}]`, s = alive, out, done, spec, off; c and g are base coins, before the multiplier |
| `vitals` | `{"<uuid>":[health,max,absorption,"word"]}`, own team only; max 0 = hearts are off in this game, only the word counts (`CrownState.word`) |
| `timer` | `{left,total,run,label}` in ms; `{}` = no clock. The mod counts on by itself |
| `game` | `{id,g:{},t:{"red":{}},p:{"<uuid>":{}}}`, keys agreed between one collector and one HUD |
| `own` | same shape as `game`, for what only one team may know (`game` goes to everybody); a HUD reads it with `OwnTeam.data(id)` |
| `clear` | forget everything |

Everything else reaches `Listener.onShot(topic, json)`: `moment`, `recap`, `records`, `media`, `ready`, `flagged`,
`spectate` and `teampanel` (what the team panel may show). C2S besides the above: `spectate;<uuid|next|previous|off>[;<order>]`,
`ready;<yes|no>;<json>`, `acreport;...`.

- Client thread only. Nothing is ever null except single lookups (`team(id)`, `me()`, `myTeam()`: spectators and staff
  have no team). `GameData.Bag` reads a missing key as the fallback.
- Clean up when the player leaves with `CrownState.onLeave(...)`, not with `mc.execute` in Fabric's DISCONNECT event:
  Minecraft drops its waiting tasks there. `Listener.onClear` also runs when a demo ends.
- A HUD piece or listener that throws is logged and switched off or skipped; it never takes the client down.
- **Hidden scores:** during the last regular game the plugin sends `hold:true` and no coins, places or coin logs.
  Everything that shows coins, places or gaps must ask `CrownState.hideScores()` (hold, or streamer mode covering standings); `teams()`
  then comes in server order. While it is true: tab list, pause menu and loading card show faces instead of standings,
  the results are a short version without scores, overtakes are dropped. During `hold` replays store no places, and
  records wait until it is over. Tasks, stars and other giveaways are up to each collector. `web.Archive`
  leaves the running event out of its answers for as long, in case somebody has pushed the results already.

## HUD pieces, demo scenes and pages

- `HudPiece` draws itself at 0,0 in its natural size; `Hud` places, scales, fades and slides it. `wanted()` says whether
  it belongs on screen. The `id` is the key in the saved layout: never change it. Places are anchors 0..1 (share of the
  free room), saved by `HudLayout` in `config/crown-hud.json`. `Hud` hides all pieces behind the loading screen, the
  player list, a replay and F3, with the setting "Show the Crown HUD" off, and all but the results' own while those play.
  A piece also steps aside for a picture from the server that covers it.
- `hud/edit/` (page `layout`) moves every piece, the kill feed and the scoreboard over pretend data.
  `renderPreview` is what it shows; listeners do not run there.
- `Notices.push(icon, title, text)` — a short note at the top right. Use it sparingly.
- `Scenes.add(id, title, run)` — a scene for `/crowncore demo <id>` and the "Try the HUD" page. `Demo.start("skb")` fills
  `CrownState` with a pretend event through the same JSON; the real one goes on underneath and returns after
  `/crowncore demo stop`. A scene with an event of its own calls `Demo.startOwn()` first, or it is taken for a real one and recorded. Every game has `hud.<id>` and `loading.<id>`; also `team`, `tab`, `spectate`, `recap`, `pause`,
  `moments`, `media.image`, `records`, `ready.problems`, `profile.mine`, `events`, `replays`, `replay.sample`, `update`,
  `streamer`, `settings`, `fov`, `layout`, `kit`, with variants after a dot. Check `Demo.active()` before saving anything.
- `Pages.add(id, title, about, icon, inMenu, open)` — opens with `/crowncore <id>` and, with `inMenu`, from the pause menu:
  `events`, `profile`, `records`, `results`, `replays`, `ready`, `settings`; not in the menu: `layout`, `fov`, `try`.
- `/crowncore` alone opens the settings. `/crowncore streamer [on|off]`, `/crowncore streamer names|standings|server hide|show`.
  It is not called `/crown` because a client command would swallow the plugin's.
- Keys (`CrownKeys`, group "CrownCore"): right/left/down arrow = watch next, previous, nobody; Backspace = skip or open
  the results (registered in `Recap`); past events, replays, settings and layout are unbound. Names are in `lang/en_us.json`.

**A new game:** a line in `state/Games`, a `hud/games/<Name>Hud` extending `GameHud` (its `Piece`s, and `demo()` with
believable values) listed in `GameHuds.ALL`, and in the plugin a `<Name>Collector` listed in `Collectors` (`collect()` for
everybody, `own()` for one team's secrets). Write the keys down in the HUD's javadoc. Personal bests: `PersonalBests.report(game, measure, label, value, time)`
(`time` = milliseconds, less is better; or a `Kind`).

**A new setting:** one line in `settings/CrownConfig` (`toggle`, `number`, `choice` or `volume`). The settings page and
`config/crown-core.json` follow by themselves; read it with `.get()`, or push it somewhere with `.onChange(...)`. Then
check what `SettingsPicture` shows beside it.

## Features on top of the state

- **Team panel** (`team/`): faces, hearts, who is out. The server decides per game what may be seen (`teampanel`).
- **Player list** (`tab/`): replaces the tab list while the state is known; `TabHudMixin` moves boss bars and sidebar away.
- **Moments** (`moments/`): banners for team wipe, last standing, clutch, flawless, overtake, round win, personal best.
  The plugin judges, the mod only draws; at most four wait, old news is dropped.
- **Results** (`recap/`): the `recap` shot plays as a band, folds into a tab and stays readable as page `results`.
- **Spectating** (`spectate/`): the mod asks, the plugin decides and moves the camera. The bar shows only while it says `can`.
- **Pictures** (`media/`): PNG, JPG and GIF in parts over the channel or from an https address on the host list in `MediaFetch`
  (the plugin has the same list in its config: a new host needs both). 8 MB, 2048x2048, 200 frames.
- **Ready check** (`ready/`): version, pack, mods and a few remarks; answers staff with yes or no and a few plain facts.
- **Records** (`records/`): bests per account and game, filed only once a game reaches its results.
- **Album and past events** (`profile/`, `events/`): read the public website through `web.Archive`. `peek...()` never
  blocks and starts loading by itself; the site's address data and public key are looked up at run time and never stored or logged.
- **Replays** (`replay/`): `Recorder` follows the phases and records what this client sees: players, blocks, things,
  kills. No chat, no server address. Playback builds a private world, which means leaving the server, or plays in place
  (`openHere`) when the player stands in the same arena. `ReplayPlayer.active()` switches HUD, kill feed and keys off. The
  format has a version: old files must stay readable.
- **Streamer mode** (`stream/`): covers names, standings and server details in everything CrownCore draws, not in chat or
  name tags. Print names with `Player.shownName()` or `StreamerMode.shown(name)`.
- **Update notice** (`update/`): one request to Modrinth per start, off with the setting.

### Files on the player's computer

| Place | What |
|---|---|
| `config/crown-core.json` | settings, field of view per game |
| `config/crown-hud.json` | HUD layout |
| `config/crown-killfeed.properties`, `config/crown-board.properties` | kill feed on/off, scoreboard on/off, place and size |
| `config/crown-core-records.json`, `config/crown-core-splits.json` | personal bests, Ace Race splits |
| `config/crown-album.json`, `config/crown-last-results.json`, `config/crown-update.txt` | stickers, last place per game, version waved away |
| `crown/replays/*.crownreplay` | replays; `replayKeep` limits them, starred ones stay |
| `crown/cache/`, `crown/media-cache/` | website data and skins, pictures from the server (96 MB at most); safe to delete |

### Mixins of 2.0

`MinecraftPauseMixin` (Esc) and `HudTrialEscMixin` (Esc ends a trial first), `PlayerTabOverlayMixin` + `TabHudMixin`,
`RecapSidebarMixin` (the sidebar makes room for the results), `SettingsHudMixin` (no HUD behind settings and field of view),
`GameRendererFovMixin`, `ClientLevelBlockMixin` (block changes for the recorder), `GuiGraphicsAccessor` (kit), and
`Replay*Mixin`/`Invoker`/`Accessor` (only act while a replay plays). `GuiSidebarMixin`, `RecapSidebarMixin` and
`TabHudMixin` all touch `renderScoreboardSidebar`: their priorities matter.

## Broadcast scoreboard (`com.github.NGoedix.videoplayer.scoreboard`)

On Crown servers the sidebar is drawn by the mod instead of the game (`mixin/GuiSidebarMixin` cancels
`Gui#renderScoreboardSidebar` when `BroadcastBoard.render` returns true). It shows exactly what the server put on
the scoreboard (same objective, same lines, fonts and colours; read every frame the way vanilla does), restyled and
animated like a sports-broadcast standings box:

- Rounded (2 px) box, darker title band, a 1 px accent line (the bottom row of the title band, edge to edge) in the viewer's team colour (Crown yellow without one);
  slides in/out, resizes smoothly, and deals its lines in one by one when the layout is new (another game/title).
- Text-only changes (same rows in the same places: a ticking timer, points) are shown at once. Rows coming, going or
  changing places are debounced (`DEBOUNCE_MS`): FastBoard sends one line per packet, so a half-updated board is never
  animated.
- `BoardLine` recognises **team standings rows** by the shape the server's Skript writes
  (`scoreboardManager.sk`, `scoreboards/hub.sk`): `" 1. <icon> <team>.......1234<coin>"`, with `-`/`→` instead of the
  place and `???` when hidden. Those rows are tracked by team, not by line: an overtake slides the rows past each
  other (rows under a moving one are simply not drawn there, so the box keeps one opacity), the climber gets a sweep in its colour (gold for a new leader), and
  points count up or down to their new value. Everything else is drawn as it comes.
- Standings rows need 2+ dots before the points and no `:`/`.` after them, so Ace Race's time rows
  (`1. Name.....00:12.35`) stay plain lines. If the server's line format changes, update `BoardLine.STANDING` — rows it no longer recognises just stop animating.
- Lines are read through `StringDecomposer.iterateFormatted`, i.e. with legacy `§x` codes applied and removed. SkBee's
  FastBoard names every line after a colour code (`§0`..`§f`) that ends up at the end of the line; read raw, a digit
  in it was taken for the points, so every points change looked like a different team (old row faded out, new one in).
- Switches: the player's `/crownboard on|off` (`BoardToggle`, `config/crown-board.properties`) and the server's
  `board on|off` body on `crown:play` (back on after a disconnect). Off restores the client's usual sidebar.
- **Place and size are the player's** (`BoardLayout`, saved by `BoardToggle` next to the on/off choice): `scale`
  (0.5-3) and an anchor `anchorX`/`anchorY` in 0..1, the fraction of the free room the box sits along (default 1, 0.5 =
  right edge, centred), so a box that changes size grows away from its nearest edge and can't leave the screen.
  `draw` lays the box out with its top left at 0,0 and places it with one pose translate + scale; it slides in/out over
  the nearer side. Clip with `BroadcastBoard.clip`, not `g.enableScissor`: the latter floors a scaled rectangle to
  whole pixels and cuts the bottom off the letters at any scale but 1.
- `/crownboard edit` opens `BoardEditScreen` (next tick; the chat screen is still closing when the command runs):
  drag the box to move (snaps to edges/middle), drag a corner to resize, wheel or +/- to scale, arrows to nudge, Shift
  for no snapping. It only draws a frame over `BroadcastBoard.bounds()`; the board itself is still the HUD's. While it
  is open `BroadcastBoard.editing` draws the board anywhere (not a Crown server, switched off) and with a sample when
  there is no sidebar. `/crownboard reset` restores the default.
- While Crown Board is active, `GuiSidebarMixin` captures the current sidebar before drawing the HUD.
  `ScoreboardMixin` hides the default and team sidebar slots from other HUD layers for that draw only.
  Dawn checks sidebar visibility earlier in `GameRenderer`. `BroadcastBoard.isDawnVisibilityCheck` identifies
  its boolean helper by package and signature so Dawn can still refresh its cached rows while hidden.
  The tab list, below-name objectives and scoreboard updates outside HUD rendering still see the real data.

## Kill feed (`com.github.NGoedix.videoplayer.killfeed`)

A vanilla `GuiGraphics` HUD in the shape of the kill feed from the Trident mod (Kotlin + SheepLib + Noxesium there, so it
is reimplemented, not copied). Everything it draws is in this mod or has a bundled copy, so it is complete without the
server's pack.

- `KillFeed` — state, options and registration (HUD render + tick expiry). The options (`maxKills`, `removeSeconds`,
  `rightSide`, `marginX`, `positionY`, `scale`, `reverseOrder`, `showYouInKill`) are set by the "Kill feed" group in
  `CrownConfig`; add new ones there. The layout editor moves the feed through the same settings.
- `KillFeedRenderer` — draws each entry: rounded team-coloured pills, the `crown:killfeed/left|right` chevron sprites tinted
  per side, inline player heads (`Component.object(new PlayerSprite(...))`), names in `crown:title`, method icon,
  streak/assist badges. Names go through streamer mode.
- `KillMethod` — which icon a death gets: two of the pack's pictures, swords (`_fonts/kills.png`) for everything somebody did
  and the skull (`_fonts/skull.png`) for the rest. **This is where you change which icon is which.**
- `KillFeedAssets` — the `mcc:icon` texture→char lookup in the server's pack, with the bundled font `crown:kills` as the
  fallback, and the ARGB helper.
- `DeathMessages` + `KillFeedChatListener` — detection. Matches the server's skript death messages,
  normally prefixed `[💀] ` (skull = U+1F480): `[💀] <victim> <verb> [by <attacker>].`. Group 1 = victim,
  group 2 = attacker. The server's `playerFormattedName` wraps the username in a rank icon glyph, so
  `resolveName` strips it back to the bare username (prefers a tab-list match) for head/colour lookup.
  Self-explosion repeats the victim as attacker, so the listener nulls attacker == victim. The local
  chat path listens on `ClientReceiveMessageEvents.GAME`; both it and the plugin broadcast (below) feed
  the shared `KillFeedChatListener.handleText(String)`. In `DeathMessages` the `[💀] ` prefix and the
  trailing period are **optional**, so the same patterns match both the victim's chat line and the
  plain vanilla death text the plugin broadcasts.
- **Showing kills to everyone:** the server messages a death only to the victim's chat, so the victim's
  client is the only one that sees it via the chat path. To show the feed to all modded players, the
  CrownChampionshipUtils plugin relays each `PlayerDeathEvent` (its `getDeathMessage()` text) as a
  `killmsg <text>` body on the `crown:play` channel to every modded player **except the victim**
  (who already has it from chat). `PacketHandler` routes `killmsg` to `handleText`. `(YOU)` is computed
  per-client in `KillFeedRenderer` (`self.equals(name)`), so it lights up for the attacker or the victim
  on their own screen automatically. Caveat: spectators get the **vanilla** wording, so skript-only
  "while trying to escape X" kills lose the attacker for everyone but the victim.
- `KillFeedCommand` — client `/killfeed on|off`: the player's own preference (`KillFeed.userEnabled`, saved in
  `config/crown-killfeed.properties` by `KillFeedToggle`); `/killfeed side` flips the edge (a `CrownConfig` option). The server
  has its own switch (`KillFeed.enabled`): `killfeed on|off` on `crown:play`, to hide the feed in games without fighting.
  The feed renders only when BOTH are on, on a Crown server, and not during a replay (`KillFeed.shouldShow()`).

### Kill feed assets

Under `src/main/resources/assets/crown/`: `textures/gui/sprites/killfeed/left.png` and `right.png` (the chevrons, drawn at
8×15 px and tinted with the attacker's and the victim's colour) and `textures/killfeed/streaks/streak1.png`..`streak5.png`
(13×9; shown from streak 2, clamped to 5). Replace the files to change them. Heads come from the tab list, team
colours from the event state (without it from the tab list too), so heads only appear for players who are online.

## Loading screen (`com.github.NGoedix.videoplayer.loading`)

`LoadingScreen` keeps the time and the video, `TitleCard` draws the picture: the game's logo from the pack on a sliding
band of its checker, map, "Game 5 of 8", the multiplier and the games played so far, then `TeamCard` (your place, coins and
lane; the top teams for spectators; teammates' names while scores are hidden), one tip from `Tips` and a checker floor
that fills as the progress. Without event state only the title part shows; an unknown game shows the crown. `LastResults`
remembers the last place per game from the `recap` shot. The setting "Loading screen details" switches the extras off.
It is laid out in "stage units" of whole screen pixels, so it fills the screen the same way at every GUI scale. Registered
last, so it covers everything; cleared when the player leaves.

**Background clips** (`LoadingClips` + `ClipPlayer`): the mp4s under `assets/crown/loading_clips/<game>/` (the game's file
name in `Games`, `dodge_bolt` for the finale; a game without a folder plays `hub/`) cycle behind it: shuffled, 5 s each,
1.2 s crossfades, max two alive, tinted gray-blue. Each `ClipPlayer` decodes on its own daemon thread with JCodec at
30 fps, reads only the luma plane (clips are stored grayscale), and the render thread uploads the newest frame. JCodec only
handles **H.264 baseline**, so always add clips through `tools/encode-loading-clips.ps1` (needs ffmpeg): put raw clips in
`loading-clips-src/<game>/` (gitignored) and run
`powershell -ExecutionPolicy Bypass -File tools\encode-loading-clips.ps1` — it outputs 640x360, 30 fps, grayscale,
baseline, first 10 s, ~250-500 KB each. A resource pack can add or replace clips too.

Everything that moves is placed with **float pose transforms**, never rounded blit coordinates, and clock math is done in
`double` or from a difference of times (epoch millis have no precision as `float`).

Driven by the plugin over `crown:play`: `loadscreen;<seconds 1-120>;<title>;<subtitle>;<game>` shows it (a blank title
falls back to the game's name; it fades out **on its own** — a missed "off" can't trap anyone), `loadscreen off` dismisses
early. Plugin command: `/loadscreen <target> <seconds> <game|none> [title][|<subtitle>]` or `/loadscreen <target> off`
(also a `/crown` subcommand); `;` is stripped (it's the body separator).

## Cutscene editor (`com.github.NGoedix.videoplayer.cutscene`) - dev build

The mouse timeline for the server's `/cutscene` (Skript, `cutscenes/cutscene.sk` + `cutscenes/editor.sk` in the server
project). **The server owns the scene and plays it**; the mod only draws what it is told and sends back what the mouse
does. Staff only: the script ignores clicks from anyone who is not an operator. Without the mod the same script falls
back to a boss bar timeline and hotbar tools.

- `CutsceneMessage` - `crown:cutscene`, S2C only, plain UTF-8 JSON. `{"k":"scene",...}` is everything on the timeline
  (sent after every change), `{"k":"at",...}` the playhead, `{"k":"close"}`. The script checks for this channel in
  `getListeningPluginChannels()` to know that a player has the editor, so do not rename it.
- `CutsceneScene` - the parsed scene. Times are ticks and **tick 1 is second 0** (same rule as `cutSeconds()`).
- `CutsceneEditor` - state, the small HUD timeline while flying, and `send(action, fields)`: vanilla's
  `ServerboundCustomClickActionPacket` with id `cutscene:<action>`, the same packet the buttons of the script's
  dialogs send. `cutUi()` in `editor.sk` handles both.
- `CutsceneEditScreen` - tracks, dragging, zoom, inspector. Holding the right button flies: the cursor is caught
  through GLFW directly because `MouseHandler.grabMouse()` closes the screen, and the movement keys are passed on by
  hand. The server closes the screen whenever it locks the player to the camera; `CutsceneEditor.open` reopens it.

## Crown-server detection (`client/CrownServer.java`)

The kill feed, the scoreboard and the pause menu only appear on servers running the CrownChampionshipUtils plugin. `CrownServer`
flips `isPresent()` when Paper's `minecraft:register` announces the `crown:play` channel
(`C2SPlayChannelEvents.REGISTER`), excluding the integrated/singleplayer server (this mod's own
server side also announces that channel), and as a fallback when any `crown:play` payload actually
arrives (`markPresent()` in `PacketHandler`). Reset on disconnect. `KillFeed.shouldShow()` includes
it, so the chat-parsing path can't produce a feed from similar death messages on other servers.
Features fed by the plugin (loading screen, F1 block, everything that reads `CrownState`) don't need the gate: without the
plugin's payloads `CrownState.phase()` is `NONE` and they stay quiet.

## Server resource packs & version handshake

- `mixin/ServerDataMixin` forces `ServerData.getResourcePackStatus()` to `ENABLED` for **every**
  server, so server-sent packs are always auto-accepted (no prompt, can never be declined). The
  Crown pack carries the server's own icons and lettering, so a decline would silently break the event's look.
- `mixin/PacketErrorMixin` cancels `ClientCommonPacketListenerImpl#onPacketError` (logs the bad
  packet instead), so a malformed server packet never triggers the "Network Protocol Error"
  disconnect — a reimplementation of Mobilelize's Network-Protocol-Disconnect mod.
- On play join, `ClientHandler` sends `version;<mod version>` (read from `fabric.mod.json`) C2S on
  `crown:play`. The CrownChampionshipUtils plugin compares it against config `mod-version.required`
  and warns (clickable `download-url`) or kicks (`action: warn|kick`) outdated players. Modded
  clients that register the channel but never report within 5s are treated as pre-handshake builds;
  vanilla players are ignored. Empty `required` disables the check. `/crown list` shows each
  player's reported version.

## Cheat client reporting (`anticheat/AntiCheatScanner.java`)

The plugin sends `acscan;<probe|probe...>` on join and every few minutes. The mod replies with
`acreport;<section>;<a|b|c>` per section (`mods`, `keys`, `found`, `agents`, `libs`), then
`acreport;done`. The mod only gathers facts: **signatures live in the plugin's `anticheat:` config**,
so they change without a mod update and can't be read from the mod jar. It stays inside the game
process (no process list, no disk scanning) and sends file names only, never paths. A modified
client can lie, so a clean report proves nothing. Behaviour cheats (kill aura, fly) need a
server-side anticheat. `ALLOWED_SERVER_HOSTS` limits which servers may request a scan (the address
typed into the client must match), so **add any test server's address there** or it reports "no scan reply".

What the plugin decided to tell the player comes back as the `flagged` shot (`[{name,reason,action}]`) and shows in the
ready check. Files, java agents and libraries stay with the staff.

## Update gate in the server list (`update/CrownUpdateGate.java`)

Outdated players are stopped before they join, not only kicked after. The server's Skript
(`util/crownVersionPing.sk`, called from `on server list ping`) appends a single space to the MOTD whose **insertion**
(shift-click text, never displayed) is `crowncore:<version>|<download url>`, taken from the CrownChampionshipUtils
config `mod-version.required` / `download-url`, only while `mod-version.action` is `kick`. The mod reads it from
`ServerData.motd` after the ping:

- `mixin/ServerEntryMixin` (`ServerSelectionList.OnlineServerEntry#renderContent`, TAIL) covers the entry with a dark red
  box, a big barrier at each end and "CrownCore update required / You have X, this server needs Y".
- `mixin/ConnectScreenMixin` (`ConnectScreen#startConnecting`, HEAD — every way of joining ends there) cancels the
  connection and opens a `ConfirmScreen` with "Get the update" (opens the URL) / "Back".
- Versions compare part by part as numbers (`1.1.10` > `1.1.9`). Mod builds before 1.1.3 do not know the marker, and
  direct connect / a list that was never refreshed has no ping, so the plugin's join check stays as the fallback.

## Resource-pack failure reporter (`com.github.NGoedix.videoplayer.packlog`)

When a server-sent resource pack fails on a client, this uploads the tail of `logs/latest.log` to
[mclo.gs](https://api.mclo.gs/) and posts a clickable + copyable link in chat, so server admins can
diagnose why a player's pack didn't apply.

- `ServerboundResourcePackPacketMixin` (`mixin/`) — injects into the canonical
  `ServerboundResourcePackPacket(UUID, Action)` constructor (`@At("TAIL")`). That packet is built
  only when the **client reports a status to the server**, so it catches failures without touching
  the async download internals, and never fires when decoding incoming packets. Client-only mixin.
- `PackFailureReporter` — `onStatus(id, action)` fires for `FAILED_DOWNLOAD`, `FAILED_RELOAD`
  ("failed to load") and `INVALID_URL`; other statuses are ignored. De-dupes per pack id within 30 s,
  uploads off-thread, and queues the chat `Component`. Pack negotiation can happen in the
  configuration phase (no chat / no player yet), so messages are flushed on `END_CLIENT_TICK` once
  `mc.player` and `mc.gui` exist. `enabled` toggles the whole thing.
- `McLogsUploader` — `POST https://api.mclo.gs/1/log` with form body `content=<log>` (Java 21
  `HttpClient`), parses the JSON `url`. mclo.gs auto-scrubs IPs / tokens / home paths. Only the last
  ~1 MB of the log is sent (the failure context is always at the tail).

Chat link uses the post-1.21.5 record events: `new ClickEvent.OpenUrl(URI)` for the link and
`new ClickEvent.CopyToClipboard(String)` for the `[copy]` suffix, with `HoverEvent.ShowText`.

## Conventions

- Match the surrounding code style; the original code uses Mojmap-style names with the `Identifier`
  rename noted above.
- New client-only code goes in a feature package with a `register()` that is called from `client/Features`.
- Prefer a `CrownConfig` option over a hard-coded constant for anything a player might want to tune.
- Player-facing text: short, plain, sentence case, never all caps, no emoji, no "LABEL: value".
- Nothing about the player leaves the computer except what the README's privacy section lists; update it when that changes.
