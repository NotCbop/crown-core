"""Copies the event resource pack's own art into the mod, so menus, replays and the title screen can show it while the
server's pack is not loaded. While it is loaded the mod uses the pack's files (see kit/Art.java), so a seasonal
change on the server shows up without a mod update.

    python tools/sync_pack_art.py [path to the Crown-Championships pack]
"""
import shutil
import sys
from pathlib import Path

PACK = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[2] / "Crown-Championships"
SRC = PACK / "assets/mcc/textures"
ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/crown"
OUT = ASSETS / "textures/pack"

TEAMS = "red orange yellow lime green cyan aqua blue purple pink".split()
GAMES = ("ace_race battle_box bingo_but_fast build_mart dodgebolt grid_runners hole_in_the_wall meltdown parkour_tag "
         "parkour_warrior railroad_rush rocket_spleef sands_of_time sky_battle survival_games tgttosawaf tgttos").split()
SKIP_FONTS = {"conehead_1", "conehead_2", "default", "logo", "tab_logo", "noxcrew", "line_break", "vote_1", "vote_2"}
MOMENTS = ("build_complete course_complete double_kill freeze golden_build_complete lap_complete level_complete multi_freeze "
           "personal_record quadra_kill rampage room_complete single_kill triple_kill world_record").split()


def wanted():
    for f in sorted((SRC / "_fonts").glob("*.png")):
        n = f.stem
        if n in SKIP_FONTS or n.startswith(("black_box", "generic_", "minecraft_", "hub_", "pixel_", "coin_particles", "mcc")):
            continue
        if n.endswith("_big") and n[:-4] in GAMES or n in ("skyblockle", "skyblockle_big"):
            continue
        yield f"_fonts/{n}"
    for g in GAMES:
        yield f"_fonts/game_icons/game_{g}"
    for t in TEAMS:
        yield f"_fonts/team/{t}"
        yield f"_fonts/team/{t}_gray"
        yield f"_fonts/team/{t}_glow"
        yield f"_fonts/team_flag/{t}"
        for season in ("team_winter", "team_halloween"):
            yield f"_fonts/{season}/{t}"
            yield f"_fonts/{season}/{t}_glow"
            yield f"_fonts/{season}/{t}_spec_gray"
    yield "_fonts/team/spectator"
    for m in MOMENTS:
        yield f"_fonts/action_bar/{m}/7"
    for d in ("_fonts/emojis", "_fonts/parkour_warrior", "stickers/icon", "island_interface/generic", "island_interface/misc",
              "island_interface/settings", "island_interface/social/session", "island_interface/social/session/settings", "games"):
        for f in sorted((SRC / d).glob("*.png")):
            if "noxcrew" in f.stem or "youtube" in f.stem or f.stem.endswith(("_text", "_glow")) and d != "_fonts/emojis":
                continue
            yield f"{d}/{f.stem}"
    yield from ("shield", "locked_safe", "lucky_dip", "slingshot", "fire_bomb", "_fonts/level_up/18")


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    n = size = 0
    for name in dict.fromkeys(wanted()):
        src = SRC / f"{name}.png"
        if not src.exists():
            print("not in the pack:", name)
            continue
        dst = OUT / f"{name}.png"
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
        meta = src.with_suffix(".png.mcmeta")
        if meta.exists():
            shutil.copyfile(meta, dst.with_suffix(".png.mcmeta"))
        n += 1
        size += src.stat().st_size
    shutil.copyfile(PACK / "assets/mcc/font/hud.ttf", ASSETS / "font/hud.ttf")
    print(f"{n} pictures, {size / 1024:.0f} KB")


if __name__ == "__main__":
    main()
