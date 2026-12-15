# HoloBoards - Paper 26.2

Floating leaderboards (top kills, top deaths, top playtime) and custom holograms, built on TextDisplay entities.
Stats come from the normal Minecraft statistics (offline players from the stats files, online players live).

Build: `gradle build` (JDK 25) -> `build/libs/HoloBoards-1.0.0.jar` into `plugins/`, or use GitHub Actions.

Quick start (needs OP / `holoboards.admin`):

    /holo board kills
    /holo board deaths
    /holo board playtime
    /holo create rules <white>Welcome to the server!
    /holo help

Everything is stored in `plugins/HoloBoards/holograms.yml`; defaults live in `config.yml`.

## GUIs for players
* `/kills`, `/deaths`, `/playtime` - 54-slot ranking, best player top-left, player heads as icons
  (hover: name, value and rank like #1), your own head with your rank in the bottom middle, page arrows.
* `/menu [id]` - custom info menus. Every custom hologram gets one automatically.

## Custom menus (admin)
    /holo menu create rules 3 <gold><bold>Server Rules
    /holo menu setitem rules 5 BOOK <yellow>Rule 1
    /holo menu addlore rules 5 <gray>Be kind to everyone, <player>!
    /holo menu addlore rules 5 <gray>Your kills: <white><kills> <dark_gray>(<rank-kills>)
    /holo menu glow rules 5 on
    /holo menu filler rules BLACK_STAINED_GLASS_PANE
Slots are 1-based (1 = top-left). Use `head:viewer` or `head:<playername>` as material for player heads.
