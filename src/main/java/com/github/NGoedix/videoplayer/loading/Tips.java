package com.github.NGoedix.videoplayer.loading;

import com.github.NGoedix.videoplayer.state.Games;

import java.util.List;
import java.util.Map;

/**
 * One-line advice per game. Every line is a rule of the server's own scripts (coin values, timings, cooldowns), so
 * change it here when the game changes there. Keep them under about 65 letters: they are read in a few seconds.
 */
final class Tips {

    private static final Map<String, List<String>> ALL = Map.ofEntries(
            Map.entry("ar", List.of(
                    "Finish, even if you are far behind. An unfinished race pays nothing.",
                    "Jump in mid-air to open your elytra on the flying sections.",
                    "Got a trident? Hold right click to boost forward.",
                    "Fall off and you go back to your last checkpoint, not the start.",
                    "The gap between 1st and 5th is 150 coins. Every place counts.",
                    "Everybody's place pays, so the whole team has to race.")),
            Map.entry("bb", List.of(
                    "The middle unlocks ten seconds into the fight.",
                    "Fill the middle with your own concrete and you win on the spot.",
                    "If time runs out, the team with more concrete in the middle wins.",
                    "Wiping the other team is not enough. Somebody has to fill the middle.",
                    "Break their concrete in the middle to push them back.",
                    "A round win is worth more than six kills.",
                    "You have one life per round, and a round lasts a minute.")),
            Map.entry("bbf", List.of(
                    "Your pearl takes you to a teammate, once every 30 seconds.",
                    "Rows, columns and diagonals pay on top of the tiles in them.",
                    "The card shows up ten seconds before the start. Split it up.",
                    "One of your pickaxes has Silk Touch. Check your third slot.",
                    "Night falls halfway through, so leave the mob tiles for then.",
                    "Coins are paid at the end, by your share of everybody's tiles.",
                    "You start with an elytra and two rockets. Save one to get home.")),
            Map.entry("bm", List.of(
                    "Harder builds are worth more stars.",
                    "Golden Builds are worth the most. A new one comes every two minutes.",
                    "Unfinished builds still count for the part you got done.",
                    "Falling costs you everything you carry and sends you home.",
                    "The gallery gets new builds every 90 seconds.",
                    "You can have three builds going at once, and the golden one too.")),
            Map.entry("gr", List.of(
                    "A door only opens when your team is standing on the pads.",
                    "Every room is its own race, so one bad room is not the end.",
                    "Rooms pay by speed. The fastest team in a room gets 180 coins.",
                    "The first team through the whole course gets the biggest prize.",
                    "After the eighth room there is still a sprint to the line.",
                    "Every team has the same rooms in the same order.")),
            Map.entry("hitw", List.of(
                    "Every wall you survive pays a coin.",
                    "The walls speed up four times in a round.",
                    "The platform gets smaller. Stay away from the edges.",
                    "Some walls are only there to fool you. Watch before you jump.",
                    "New kinds of walls join in as the round goes on.",
                    "One life per round. Pick a gap early and commit to it.",
                    "Late in the round two walls can come right after each other.")),
            Map.entry("md", List.of(
                    "A team is out when all of its players are frozen at once.",
                    "Heaters thaw teammates close by. Two heaters are twice as fast.",
                    "Punch a heater to break it.",
                    "Only one of you can hold the Telepickaxe. Right click to take it.",
                    "Every coin crate you mine pays the whole team.",
                    "Leave a melting room at once. When its doors shut, you are out.",
                    "A freeze only pays if they never thaw out.")),
            Map.entry("pkt", List.of(
                    "Each player can only hunt four times, so take turns.",
                    "Runner Vision shows you the hunter for three seconds.",
                    "Runners earn coins for every ten seconds they last.",
                    "Tag all their runners before their hunter gets yours to win.",
                    "Survive the full minute for the biggest runner bonus.",
                    "Tagging fast pays more than tagging late.")),
            Map.entry("pkw", List.of(
                    "Bonus paths are optional, and that is where the best medals are.",
                    "Finish the course to raise your whole team's multiplier.",
                    "The hard ending adds the most to your team's multiplier.",
                    "Each gold medal is worth more than the one before.",
                    "One fall in overtime and you are out.",
                    "The scroll takes you back to the last intersection.")),
            Map.entry("rrr", List.of(
                    "Only a TNT cart can break through a copper gate.",
                    "Powered rails refill the cart's fuse. Don't space them too far.",
                    "Weak blocks crumble and can't hold rails. Bridge with solid ones.",
                    "The golden cart starts at the very first rail. Fix every gap.",
                    "Emeralds are worth 25 coins each to your team.",
                    "You can only mine the cavern during a Gold Rush. Dig fast.",
                    "Shift click in the shop to buy a whole stack.")),
            Map.entry("rsr", List.of(
                    "Updrafts give back half of your missing flight time.",
                    "Your wings recharge whenever you are not gliding.",
                    "A hit drains the other player's wings.",
                    "Fire at the wall beside you to launch yourself off it.",
                    "Broken wings only work again once you have landed.",
                    "The updrafts are gone in the last part of the round.",
                    "Every player you outlast pays three coins.")),
            Map.entry("sg", List.of(
                    "Nobody can hurt you for the first 30 seconds. Loot.",
                    "Airdrops land in the open. Mine one and the whole team is paid.",
                    "The border shrinks six times and gets very small.",
                    "At the end everyone loses hearts, so finish the fight before.",
                    "You get coins for every player who goes out while you live.",
                    "Chests don't refill. If it is open, move on.")),
            Map.entry("skb", List.of(
                    "You never run out of concrete. Bridge early.",
                    "The border starts closing after 30 seconds.",
                    "Later the ceiling and the floor close in too.",
                    "Every player who goes out while you live pays you.",
                    "Chests hold better loot than what you start with.",
                    "One life per round, three rounds.")),
            Map.entry("sot", List.of(
                    "Coins only count once you bank them or leave with them.",
                    "The Sphinx banks your coins for a fifth of them.",
                    "One block of sand buys ten more seconds.",
                    "The sand timer holds just over two minutes. Don't hoard sand.",
                    "A dead teammate waits in a tomb. One sand sets them free.",
                    "Vaults hold the most coins. You need the key in their colour.",
                    "The exit shuts when the sand runs out. Leave in time.")),
            Map.entry("tgttos", List.of(
                    "Hit a chicken on the other side to finish.",
                    "The first four full teams to finish get a bonus.",
                    "Punch too much and karma takes your punches away for a while.",
                    "Fall and you go back to the start of the map.",
                    "Some maps give you blocks or items. Check your hotbar.",
                    "A round lasts a minute and a half.")),
            Map.entry("db", List.of(
                    "One arrow is enough. So is one mistake.",
                    "There are only two arrows. Know where both of them are.",
                    "Cross to their half and you lose your bow until you go back.",
                    "The arena shrinks when someone goes out.",
                    "Keep missing and the arena shrinks as well.",
                    "Three round wins take the crown.")));

    private static final List<String> ANY = List.of(
            "Coins you earn count for your whole team.",
            "The coin multiplier goes up during the event. Late games pay most.",
            "The top two teams play Dodgebolt for the crown.");

    private Tips() {}

    static List<String> of(Games.Game game) {
        return game == null ? ANY : ALL.getOrDefault(game.id(), ANY);
    }
}
