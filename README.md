# Crown Core

The official client mod for the **Crown Championship** server, built for **Minecraft 1.21.11** using Fabric.

Install Crown Core to get the full Crown Championship experience: a team-coloured **kill feed**, a live
**broadcast-style scoreboard**, animated **game loading screens**, and resource-pack error reporting.

---

## ✨ What it adds

### 💀 Kill feed HUD

* A polished, team-coloured kill feed showing **attacker → method → victim**, with inline player heads, kill-method
  icons, and kill-streak or assist badges. (Thank you Pe3ep)
* Your own kills and deaths are marked **(YOU)**.
* The server hides it automatically during non-PvP games.

![Kill Feed Example (Credit Pe3ep)](https://cdn.modrinth.com/data/cached_images/7f9a0186174f124c7e944250b7eae64ab8a93c82.png)

### 📊 Broadcast-style scoreboard

* The sidebar is redrawn like a sports broadcast: a rounded box with an accent line in your team's colour.
* When a team overtakes another, their rows slide past each other, and the climber gets a sweep in its colour
  (gold for a new leader).
* Points count up or down to their new total instead of jumping.
* The board slides in and out, and a new game's lines deal in one after another.
* It shows exactly what the server puts on the scoreboard; only the look and the motion change.

### 🎬 Game loading screens

* Animated loading screens between games, with the game's icon, title and a progress bar, over clips from that game.

### 🚧 Update check in the server list

* If the server needs a newer Crown Core than yours, its entry in your server list is blocked off with barriers and
  shows which version you need.
* Trying to join opens a screen with the download link instead, so you update before joining rather than getting
  kicked.

### 🧾 Resource-pack failure reporter

* If the Crown Championship resource pack fails to apply, the mod uploads the relevant section of your log to
  [mclo.gs](https://mclo.gs/).
* A clickable and copyable link is then posted in chat, so staff can quickly work out why the pack failed to load.

### 🛡️ Fewer disconnects

* A malformed packet from the server is logged instead of throwing you out with a "Network Protocol Error".

---

## 📦 Requirements

| Dependency        |               Version | Notes    |
| ----------------- | --------------------: | -------- |
| **Fabric Loader** |              ≥ 0.16.0 | Required |
| **Fabric API**    | For Minecraft 1.21.11 | Required |
| **Java**          |                  21+ | Required |

---

## 🚀 Installation

1. Install **Fabric Loader** for Minecraft 1.21.11.
2. Download **Fabric API** for Minecraft 1.21.11.
3. Place both the Fabric API jar and the Crown Core jar inside your Minecraft `mods` folder.
4. Launch the game and join the Crown Championship server.

The server resource pack is accepted for you automatically: the kill feed fonts, icons and other assets come from it.

### Updating

Download the new jar, **delete the old Crown Core jar** from your `mods` folder, and restart the game. The server
tells you when an update is required.

---

## 🎮 Commands

```text
/killfeed <on|off>
```

Shows or hides the kill feed on your screen. Your choice is saved.

```text
/killfeed side
```

Moves the kill feed between the left and right sides of your screen.

```text
/crownboard <on|off>
```

Turns Crown Board on or off. Switching it off restores your client's usual sidebar. Your choice is saved.

```text
/crownboard edit
```

Opens the layout editor. Drag the scoreboard to move it, drag a corner to resize it. The mouse wheel or `+`/`-` also
change the size, the arrow keys move it one pixel at a time, and holding Shift switches snapping off. Your layout is
saved.

```text
/crownboard reset
```

Puts the scoreboard back on the right edge at its normal size.

---

## 📡 What the mod tells the server

So that you know exactly what it shares:

* **Your Crown Core version**, so the server can tell you when an update is required.
* **Anti-cheat check:** only when the official Crown Championship server asks, the mod reports what is loaded in your
  game: your installed mods and their versions, the key bindings that mods added, and the file names (never the folder
  paths) of Java agents and native libraries. It stays inside Minecraft: it does not look at other programs or scan your
  files.

---

## ❓ FAQ

### The kill feed icons or player heads do not appear.

The kill-method icons and custom fonts come from the Crown Championship resource pack, so check that it loaded (if it
failed, the mod posts a log link in chat for staff).

Player heads and team colours only appear for players who are currently online.

### Can I use this mod on other servers?

Yes, it is safe to keep installed, but Crown Core is built for the Crown Championship server. The kill feed, the
scoreboard and the loading screens only switch on there; everywhere else you get the normal vanilla HUD.

Good to know: with Crown Core installed, server resource packs are accepted automatically on **every** server, not
only on Crown Championship.

---

## 🙏 Credits and license

* Original **Video Player** mod by **NGoedix**: https://github.com/NGoedix/WatchVideoMod
* Kill feed design inspired by the **[Trident](https://modrinth.com/mod/trident-mcci)** mod and reimplemented using
  vanilla `GuiGraphics`; kill feed screenshot by **Pe3ep**
* Loading screen textures from the **Celestesium** mod (MIT), recoloured
* Video decoding by **[JCodec](https://github.com/jcodec/jcodec)**

Released under the **CC0-1.0** license.

---

## ⚠️ Development notice

Some features in this mod were created with the assistance of AI while I continue learning Java. The code is still
reviewed, tested, and maintained for use on the Crown Championship server.
