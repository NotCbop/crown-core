# CrownCore

The client mod of the **Crown Championship**, for **Minecraft 1.21.11** on Fabric.

It gives every game of the event its own panel, shows your team at a glance, sums up each game when it ends, records
your games so you can watch them again, and keeps your results from past events. On other servers it stays out of the way.

---

## What is in it

### While you play

* **A panel for every game.** Each of the 16 games has its own: the border closing in, the walls coming at you, the course
  with everyone on it, your team's bingo card.
* **Team panel.** Your teammates' faces, their hearts, and who is out. The server decides in which games hearts are shown.
* **Kill feed.** Who got whom, in team colours, with kill streaks and assists. Your own are marked (YOU).
* **Crown moments.** A short banner for a team wipe, a clutch, the last one standing, a round won without losses.
* **Scoreboard.** The sidebar in the style of a sports broadcast: rows slide past each other when a team overtakes.
* **Player list.** Hold Tab to see all teams in order, how far apart they are and who is still in.
* **Watching others.** Once you are out, step through the players who are still in with the arrow keys.
* **Loading screens** with the map, your team's place and a tip for the game.

![The kill feed, picture by Pe3ep](https://cdn.modrinth.com/data/cached_images/7f9a0186174f124c7e944250b7eae64ab8a93c82.png)

### Between games

* **Results** after each game: how the standings moved and what you did.
* **Pause menu** with the evening so far, the standings and all the pages below.
* **My records.** Your best numbers in every game.
* **My album.** Your career and a sticker album that fills up as you play. You can look up other players too.
* **Past events.** Results, finals and records of all events, from the Crown Championship website.
* **Ready check.** Tells you before the event whether your version, resource pack and mods are fine, and what to do if not.

### Replays

CrownCore records every Crown game you play and keeps the last 30 on your computer. You can fly around freely, follow a
player or see the game through their eyes, slow it down, jump from kill to kill, and set up camera paths for videos.

A replay plays in a world of its own, so you leave the server for it. If you are still standing in the arena where it was
recorded, it can also play right there. Press `H` in a replay to see all its keys.

### And also

* **Streamer mode** hides other players' names, the standings or server details in everything CrownCore draws.
* **A field of view for each game**, if you like; yours comes back afterwards.
* **Update checks**: a note on the title screen when a newer CrownCore is out, and a clear sign in the server list when the
  server needs a newer one than yours.
* **Pack trouble is easier to solve**: if the server's resource pack fails to load, you get a link to your log for the staff.
* A broken packet from a server is written to the log instead of throwing you out.

---

## Installation

You need Minecraft 1.21.11, [Fabric Loader](https://fabricmc.net/use/) 0.16.0 or newer and
[Fabric API](https://modrinth.com/mod/fabric-api). Java 21 comes with the Minecraft launcher.

1. Download CrownCore from [Modrinth](https://modrinth.com/mod/crown-core).
2. Put it into your `mods` folder together with Fabric API.
3. Start the game and join the event.

To update, put the new file in and **delete the old one**. Your settings, records and replays stay.

---

## Keys

You can change them in Minecraft's controls, in the group "CrownCore".

| Key | What it does |
| --- | --- |
| Right / Left arrow | Watch the next / previous player, once you are out |
| Down arrow | Stop watching and fly around |
| Backspace | Skip the results, or open them again afterwards |
| Not set | Past events, Replays, CrownCore settings, Move the HUD |

## Settings and layout

Everything is under **Settings** in the Crown pause menu, or `/crowncore`. "Try the HUD" shows every panel with pretend
scores, so you can set things up before the event.

To move or resize things, use `/crowncore layout`. Drag a part, pull its corner to resize it, press Space to
switch it off. The arrow keys move it by one pixel, Shift switches snapping off while you drag, and Ctrl+Z takes a step
back. You can copy your layout as a code and send it to a friend.

If moving things on the screen bothers you, turn on **Reduced motion**.

## Commands

| Command | What it does |
| --- | --- |
| `/crowncore` | Opens the settings |
| `/crowncore events`, `profile`, `records`, `results`, `replays`, `ready` | Opens that page |
| `/crowncore layout`, `fov`, `try` | Move the HUD, field of view per game, try the HUD |
| `/crowncore streamer on` or `off` | Streamer mode |
| `/crowncore streamer names hide` or `show` | What streamer mode covers; also `standings` and `server` |
| `/crowncore demo <scene>`, `/crowncore demo stop` | Shows one part with pretend data |
| `/killfeed on`, `off` or `side` | Shows or hides the kill feed, or moves it to the other side |
| `/crownboard on` or `off` | Crown's scoreboard, or the usual sidebar |
| `/crownboard edit`, `/crownboard reset` | Moves and resizes the scoreboard, or puts it back |

---

## Privacy

**On the event server** the mod tells the server:

* its version, and which CrownCore features it has;
* whom you want to watch while you are out;
* for the ready check: whether you are ready, whether your version and resource pack are fine, how many of your mods are a
  problem, and roughly how good your connection is;
* for the anti-cheat check, only when the official server asks: your installed mods and their versions, key bindings
  added by mods, and the file names (never the folders) of Java agents and native libraries in the game. It does not look
  at other programs and does not search your files.

**On the internet** it asks:

* Modrinth for the newest version, once per start. You can turn that off ("Tell me about updates").
* The Crown Championship website for results, when you open the album or past events. Your name is not part of the
  request.
* Mojang for the skins of players who are not online.
* The Crown Championship website or Discord for a picture, when the event shows one. You can turn that off ("Pictures from
  the server").
* mclo.gs, only when a resource pack fails to load: the end of your game log goes there and you get the link in chat.
  mclo.gs removes IP addresses from logs. Anyone with the link can read it.

**Replays, records and settings stay on your computer.** Replays contain no chat and no server address. They are in the
folder `crown/replays` of your game folder, the rest is in `config`.

---

## Questions

**Can I keep it installed on other servers?**
Yes. The Crown HUD, kill feed, scoreboard and pause menu only appear at the event. One thing applies everywhere: resource
packs from servers are accepted without asking.

**I don't see anything new on the server.**
The HUD starts when the server tells the mod about the event. Check that "Show the Crown HUD" is on and that you have the
newest version, and join again.

**Something covers something else.**
`/crowncore layout` moves it. "HUD size" in the settings changes all of it at once.

**Where are the scores in the last game?**
Hidden for everybody until the finalists are known.

**I prefer the normal pause menu or player list.**
Both can be switched off in the settings under "Interface". The normal pause menu is also one click away in Crown's.

**My replays take up too much space.**
Lower "Replays to keep" in the settings or delete some in the list. Replays with a star are never removed by themselves.

**Does streamer mode hide everything?**
No. It covers what CrownCore draws. Chat, name tags above players and other mods are not covered.

---

## Credits and license

* [Video Player](https://github.com/NGoedix/WatchVideoMod) by **NGoedix**, the mod this one grew out of
* Kill feed after the one in [Trident](https://modrinth.com/mod/trident-mcci); thank you, **Pe3ep**
* The font **Pinch** by **ChevyRay**, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/), from
  [FontStruct](https://fontstruct.com/fontstructions/show/1504356/chevyray-pinch); unchanged, only the file is renamed
* [JCodec](https://github.com/jcodec/jcodec), which plays the videos behind the loading screens
* Icons, team heads and game logos come from the event's own resource pack

CrownCore is released under **CC0-1.0**. That does not cover the font, JCodec and the event's artwork, which keep their
own terms.

Parts of this mod were made with the help of AI and are reviewed and tested for the event.
