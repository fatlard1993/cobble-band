# Cobble Band

<a href="https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/cobble-band"><img src="https://fatlard1993.github.io/ender-index/badge.svg" alt="Get it on ender index"></a>

Make music out of the game's own sounds. Set up a mixing desk, put a blank disc on it, and draw notes on a grid, a track for each sound you want: any sound in the game, from a harp to a zombie's groan. Sign what you made and it comes off the desk as a music disc that plays in any jukebox, for everyone in earshot.

![A mixing desk between a note block and a jukebox, a disc standing in its slot](screenshots/mixing-desk.jpg)

## Making a song

1. **Craft a mixing desk** and place it. It turns to face you.
2. **Craft blank discs** and right-click the desk with one to put it on, then choose how long the song will be: a Jingle of 1 bar, a Ditty of 2, a Tune of 4 or a Song of 8. A bar is sixteen steps.
3. **Compose**: right-click the desk with an empty hand. One player composes at a desk at a time.

While you are at the desk, everything else goes quiet: the world, the weather, mobs, music and other jukeboxes are hushed, so you hear only what you are writing. They come back as soon as you leave the screen.

The first time, the screen opens on the sounds, to choose the first track's. It starts on the note block's instruments (harp, bass, bell, flute and the rest), but **every sound in the game is there**: blocks, mobs, items, the weather and the world around, music, and the rest, mods' sounds included. Search for one by name (bell, zombie, chime), narrow it to a group, and press **▶** to hear it before choosing it; only you hear it.

![Choosing a sound: a search, the groups, and every sound in the game to hear or choose](screenshots/sound-browser.jpg)

The screen then has three parts:

- **Tracks**, down the left: up to eight, each one sound. Click one to work on it, or **+ Track** to start another. Below them, the **tempo** (Presto to Adagio, every step a whole number of game ticks), how far the song is **heard** from the jukebox (16 to 128 blocks), and **▶ Play** to hear the song from the start, only you.
- **The grid**, in the middle: steps from left to right, semitones up and down, the middle row the track's own pitch, an octave above and below. **Click to place a note, or drag across to draw it as long as you like**: a note one step long rings for as long as its sound does, and a longer one is held for its length and stops at its end. Its first step shows brighter than the rest, so two notes side by side never look like one long one. **Click a note to take it away**, or choose **Erase** and drag over the notes to clear. A note sounds as you draw it. Several notes on one step play together. A long song is two bars to a page: turn the pages with the arrows above.
- **Knobs**, on the right, for the track you are on:
  - **Pitch** moves the whole track up or down in semitones, **Fine** tunes between them.
  - **Volume**, and **Tone**: dark takes the treble away, thin takes the bass away.
  - **Start** plays from partway into the sound, and **Length** cuts it short, so a sliver of a sound can be a note of its own. **Swell** brings it in gently, and **Fade** fades out the end of a cut sound.
  - **Motion**: the sound rises, sinks, drifts one way, or circles round the jukebox while it plays.
  - **Layers**: stack up to two more sounds onto the track's, played together as one voice.
  - **Remove track** takes the track off (press it twice).

![Composing: the tracks down the left, the notes of the harp track on the grid, and its knobs on the right](screenshots/composing.jpg)

**Right-click a note** to give that one note knobs of its own: it shows a lighter colour on the grid, and **Reset** gives it back the track's.

**Leave** closes the screen with the disc still on the desk, to come back to. Sneak and right-click the desk with an empty hand to take the disc off. **Sign** asks for a title, up to 32 characters, then pops the disc off the desk as a music disc named for it: `"Lullaby" by Steve`. A song with no notes in it cannot be signed.

## Playing

Put a signed disc in a jukebox and it plays, from the jukebox, to everyone within the song's range. It works as any music disc does: hoppers put it in and take it out, a jukebox playing it powers what is beside it, a comparator reads the song's length in bars (1, 2, 4 or 8), it stops when it is taken out, and a jukebox in playlist mode moves on to the next disc when it ends. The title and composer show as it starts.

**A redstone pulse into a jukebox holding a song starts it again from the top**, whether it was playing or had finished. A pressure plate by a jukebox makes a doorbell, a fanfare for a door, or a trap.

Everyone hears it as it was made: pitches past the game's usual half to double, the tone, the slices, the swells and fades, the motion and the layers, played under their Jukebox/Note Blocks volume.

## Every sound means a player chose it

The rest of the suite keeps to one rule about sounds: a sound that says something is there (a zombie, an explosion, a bell, a creeper's hiss) only plays where that thing really is. Cobble Band is the deliberate exception. Every sound in the game is available on purpose, mob voices and explosions included, because here a player chose to make the sound, the way they would build a fake creeper out of wool. A song is free to be a prank, a haunted house, or a trap that hisses before the floor gives way.

## Breaking a mixing desk

The disc on it comes back: a song with anything on it as an **Unfinished Song**, which can go on any empty desk to carry on with, and a disc nothing was chosen for as a plain blank disc. An empty desk takes a blank disc or an unfinished song, never a signed one.

## Copies

Right-click a desk holding a blank disc with a signed song to copy it. The blank disc is used up, whatever length it was given, and a copy comes off the desk: the same song, title and composer, marked with which copy it is. Every copy of a song, copies of copies included, is numbered in the order they were made. You keep the disc you copied.

## Recipes

- **Mixing Desk**: a stone button, a lever and a stone button over planks, a note block and planks.
- **Blank Disc**: four flint, a black dye and an amethyst shard make two.

## For server owners

### Pandorical

Cobble Band runs server-side, and needs [Fabric API](https://modrinth.com/mod/fabric-api) and [Pandorical](https://github.com/fatlard1993/pandorical) there: the server will not load it without them. Pandorical syncs the desk and the discs to connecting clients, draws the length and composing screens, and plays the shaped notes.

Clients need Pandorical to join: the desk and the discs are new to the game. A player who gets in without it, such as a Bedrock player through [Pandorical Geyser](https://github.com/fatlard1993/pandorical-geyser), cannot compose, and hears each note of a song plainly, at the nearest pitch the game can play.

### Development

Installing is in [DEVELOPMENT.md](DEVELOPMENT.md). It targets the versions in this mod's `gradle.properties`.

### License

MIT, see [LICENSE](LICENSE).
