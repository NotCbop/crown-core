# Crown Core

The official client mod for the **Crown Championship** server, built for **Minecraft 1.21.11** using Fabric.

Install Crown Core to get the full Crown Championship experience: a team-coloured **kill feed**, a live **broadcast-style scoreboard**, animated **game loading screens**, the event's games in your **pause menu**, and your own **sticker album**.

---

## ✨ What it adds

### 💀 Kill feed HUD

* A polished, team-coloured kill feed showing **attacker → method → victim**, with inline player heads, kill-method icons, and kill-streak or assist badges. (Thank you Pe3ep)
* Your own kills and deaths are marked **(YOU)**.
* The server hides it automatically during non-PvP games.

![Kill Feed Example (Credit Pe3ep)](https://cdn.modrinth.com/data/cached_images/7f9a0186174f124c7e944250b7eae64ab8a93c82.png)

### 📊 Broadcast-style scoreboard

* The sidebar is redrawn like a sports broadcast: a rounded box with an accent line in your team's colour.
* When a team overtakes another, their rows slide past each other, and the climber gets a sweep in its colour (gold for a new leader).
* Points count up or down to their new total instead of jumping.
* The board slides in and out, and a new game's lines deal in one after another.
* Drag it anywhere on your screen and make it bigger or smaller with `/crownboard edit`.
* It shows exactly what the server puts on the scoreboard; only the look and the motion change.

### 🎬 Game loading screens

* Animated loading screens between games, with the game's icon, title and a progress bar, over clips from that game.

### ⏸️ The event in your pause menu

* Press Esc during an event to see its name and all its games in order, right next to Minecraft's own buttons.
* Games already played show where your team placed, with medals for the top three.
* The game being played shows its logo, the time left, the round, the map and the coin multiplier.
* Games nobody has picked yet stay a question mark, and Dodgebolt waits at the end.

### 📖 My album

* The **My album** button in the pause menu opens your Crown Championship career as a sticker album.
* See your score, best finish, coins, kills and every team you have played for.
* Collect **36 stickers**, from playing your first event to winning the Dodgebolt final. Point at one to see how to get it.
* Turn the page for your results event by event and your best games.
* Curious about someone else? Search for any player and open their album.

### 📋 Player list

* The player list (Tab) sits in a rounded box like the scoreboard, and slides in from the top and back out.

### 🔱 Trident fix

* Riptide tridents keep their speed in water while you wear Depth Strider boots. Minecraft normally slows them down, which is a bug ([MC-136249](https://bugs.mojang.com/browse/MC-136249)).
* Only works on the Crown Championship server, and the server can switch it off.

### 🚧 Update check in the server list

* If the server needs a newer Crown Core than yours, its entry in your server list is blocked off with barriers and shows which version you need.
* Trying to join opens a screen with the download link instead, so you update before joining rather than getting kicked.

### 🧾 Resource-pack failure reporter

* If the Crown Championship resource pack fails to apply, the mod uploads the end of your game log to [mclo.gs](https://mclo.gs/).
* A clickable and copyable link is then posted in chat, so staff can quickly work out why the pack failed to load.

### 🛡️ Fewer disconnects

* A malformed packet from the server is logged instead of throwing you out with a "Network Protocol Error".

---

## 📦 Requirements

| Dependency        |               Version | Notes    |
| ----------------- | --------------------: | -------- |
| **Fabric Loader** |              ≥ 0.16.0 | Required |
| **Fabric API**    | For Minecraft 1.21.11 | Required |
| **Java**          |                   21+ | Required |

---

## 🚀 Installation

1. Install **Fabric Loader** for Minecraft 1.21.11.
2. Download **Fabric API** for Minecraft 1.21.11.
3. Place both the Fabric API jar and the Crown Core jar inside your Minecraft `mods` folder.
4. Launch the game and join the Crown Championship server.

The server resource pack is accepted for you automatically: the kill feed fonts, icons and other assets come from it.

### Updating

Download the new jar, **delete the old Crown Core jar** from your `mods` folder, and restart the game. The server tells you when an update is required.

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

Switches between the broadcast-style scoreboard and your normal one. Your choice is saved.

```text
/crownboard edit
```

Lets you move and resize the scoreboard. Drag it to move it and drag a corner to resize it. The mouse wheel or `+`/`-` also change the size, the arrow keys move it one pixel at a time, and holding Shift switches snapping off. Your layout is saved.

```text
/crownboard reset
```

Puts the scoreboard back on the right edge at its normal size.

```text
/crowntab <on|off>
```

Switches between the rounded, sliding player list and Minecraft's normal one. Your choice is saved.

```text
/crownmenu <on|off>
```

Shows or hides the event and the **My album** button in your pause menu. Your choice is saved.

---

## 📡 What the mod shares

So that you know exactly what leaves your game.

**With the server:**

* **Your Crown Core version**, so the server can tell you when an update is required.
* **Anti-cheat check:** only when the official Crown Championship server asks, the mod reports what is loaded in your game: your installed mods and their versions, the key bindings that mods added, and the file names (never the folder paths) of Java agents and native libraries. It stays inside Minecraft: it does not look at other programs or scan your files.

**With the internet:**

* **When you open the album**, it loads the public results from the Crown Championship website, and the skins of players who are not online from Mojang. Your name is not part of the requests to the website. The answers are kept in `crown/cache` in your game folder.
* **When a server's resource pack fails to load**, the end of your game log goes to mclo.gs (see above). Anyone with the link can read it.

---

## ❓ FAQ

### The kill feed icons or player heads do not appear.

The kill-method icons and custom fonts come from the Crown Championship resource pack, so check that it loaded (if it failed, the mod posts a log link in chat for staff).

Player heads and team colours only appear for players who are currently online.

### Can I use this mod on other servers?

Yes, it is safe to keep installed, but Crown Core is built for the Crown Championship server. The kill feed, scoreboard, loading screens, pause menu extras and player list only switch on there; everywhere else you get Minecraft's normal HUD and menus.

Good to know: with Crown Core installed, server resource packs are accepted automatically on **every** server, not only on Crown Championship.

### I use Essential. Where is my character in the pause menu?

It steps aside on the Crown Championship server so that the event's games fit there. The wardrobe is still in Essential's own list on the right. If you would rather have your character, use `/crownmenu off`.

---

## 🙏 Credits and license

* Original **Video Player** mod by **NGoedix**: https://github.com/NGoedix/WatchVideoMod
* Kill feed design inspired by the **[Trident](https://modrinth.com/mod/trident-mcci)** mod and reimplemented using vanilla `GuiGraphics`; kill feed screenshot by **Pe3ep**
* Trident fix based on **[Riptide Depth Strider Fix](https://github.com/Thijmer/riptide-depth-strider-fix/)** by **Thijmer** (CC0)
* Loading screen textures from the **Celestesium** mod (MIT), recoloured
* Video decoding by **[JCodec](https://github.com/jcodec/jcodec)**
* The font **Pinch** by **ChevyRay**, made with FontStruct, [CC BY-SA 3.0](https://creativecommons.org/licenses/by-sa/3.0/); unchanged, only the file is renamed
* Game logos, team heads, stickers and icons from the Crown Championship resource pack

Released under the **CC0-1.0** license. That does not cover the font, JCodec and the event's artwork, which keep their own terms.

---

## ⚠️ Development notice

Some features in this mod were created with the assistance of AI while I continue learning Java. The code is still reviewed, tested, and maintained for use on the Crown Championship server.
