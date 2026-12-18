# Cobble Band

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/cobble-band"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Make music out of the game's own sounds. Set up a mixing desk, put a blank disc on it, and draw notes on a grid, a track for each sound you want: any sound in the game, from a harp to a zombie's groan. Sign what you made and it comes off the desk as a music disc that plays in any jukebox, for everyone in earshot.

![A mixing desk between a note block and a jukebox, a disc standing in its slot](screenshots/mixing-desk.jpg)

## Good to know

- **Craft a mixing desk** and place it, right-click it with a blank disc to put it on, then right-click it with an empty hand to compose.
- **Every sound in the game is there**, from a harp to a zombie's groan, mods' sounds included, on up to eight tracks.
- **Sign** asks for a title, then pops the disc off the desk as a music disc named for it.
- **Put a signed disc in a jukebox and it plays**, to everyone within the song's range. A redstone pulse into a jukebox holding a song starts it again from the top.

## Recipes

- **Mixing Desk**: a stone button, a lever and a stone button over planks, a note block and planks.
- **Blank Disc**: four flint, a black dye and an amethyst shard make two.

## Learn more

- [Making a song](docs/composing.md): song lengths, the sound browser, the tracks, the grid and the knobs, notes with knobs of their own, signing, and why every sound in the game is allowed.
- [Discs, jukeboxes and desks](docs/discs.md): how a song plays in a jukebox and with redstone, what breaking a desk gives back, and copying a song.

## For server owners

### Pandorical

Cobble Band runs server-side, and needs [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical) there: the server will not load it without them. Pandorical syncs the desk and the discs to connecting clients, draws the length and composing screens, and plays the shaped notes.

Clients need Pandorical to join: the desk and the discs are new to the game. A player who gets in without it, such as a Bedrock player through [Pandorical Geyser](https://github.com/fatlard1993/pandorical-geyser), cannot compose, and hears each note of a song plainly, at the nearest pitch the game can play.

### Development

Installing is in [DEVELOPMENT.md](DEVELOPMENT.md). It targets the versions in this mod's `gradle.properties`.

### License

MIT, see [LICENSE](LICENSE).
