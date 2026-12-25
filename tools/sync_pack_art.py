"""Copies the event resource pack's own art into the mod, so the album can show it while the server's pack is not loaded.
While it is loaded the mod uses the pack's files (see kit/Art.java), so a seasonal change on the server shows up without a
mod update. A new picture in kit/Icon.java, state/Games.java or profile/Sticker.java has to be added here as well.

    python tools/sync_pack_art.py [path to the Crown-Championships pack]
"""
import shutil
import sys
from pathlib import Path

PACK = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[2] / "Crown-Championships"
SRC = PACK / "assets/mcc/textures"
ASSETS = Path(__file__).resolve().parent.parent / "src/main/resources/assets/crown"
OUT = ASSETS / "textures/pack"

ICONS = "accept coin crown dome finish_flag home kills medals player star time unknown winner".split()
TEAMS = "red orange yellow lime green cyan aqua blue purple pink".split()
GAMES = ("ace_race battle_box bingo_but_fast build_mart dodgebolt grid_runners hole_in_the_wall meltdown parkour_tag "
         "parkour_warrior railroad_rush rocket_spleef sands_of_time sky_battle survival_games tgttos").split()
STRIPS = ("ace_race battle_box bingo build_mart grid_runners hitw meltdown parkour_tag parkour_warrior railroad_rush "
          "rocket_spleef_rush sands_of_time sky_battle survival_games tgttos").split()
STICKERS = ("ace_of_diamonds ace_of_hearts ace_of_spades bait best_pet_owner bffs blast_off boxer daredevil dodger dynamighty "
            "full_deck hardcore movement_player pirate reach_for_the_sky sky_high sniper soft_verge swordsman the_catch "
            "therminator weightlifting world_traveller").split()
SPECIALISTS = ("ace_race battle_box bingo_but_fast build_mart grid_runners hole_in_the_wall meltdown parkour_tag parkour_warrior "
               "sky_battle tgttos").split()


def wanted():
    for i in ICONS:
        yield f"_fonts/{i}"
    for metal in ("gold", "silver", "bronze"):
        yield f"_fonts/parkour_warrior/medal_{metal}"
    for g in GAMES:
        yield f"_fonts/{g}"
        yield f"_fonts/game_icons/game_{g}"
    for s in STRIPS:
        yield f"games/{s}_anim"
    for t in TEAMS:
        yield from (f"_fonts/team/{t}", f"_fonts/team/{t}_gray", f"_fonts/team_winter/{t}", f"_fonts/team_halloween/{t}")
    yield "_fonts/team/spectator"
    for s in STICKERS:
        yield f"stickers/icon/{s}"
    for g in SPECIALISTS:
        yield f"stickers/icon/{g}_player"
    yield from ("island_interface/generic/sticker_previous", "island_interface/generic/sticker_next",
                "island_interface/social/session/browser", "island_interface/social/session/map_standard")


def main():
    if OUT.exists():
        shutil.rmtree(OUT)
    n = size = 0
    for name in wanted():
        src = SRC / f"{name}.png"
        if not src.exists():
            print("not in the pack:", name)
            continue
        dst = OUT / f"{name}.png"
        dst.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(src, dst)
        n += 1
        size += src.stat().st_size
    shutil.copyfile(PACK / "assets/mcc/font/hud.ttf", ASSETS / "font/hud.ttf")
    print(f"{n} pictures, {size / 1024:.0f} KB")


if __name__ == "__main__":
    main()
