# Cobble Band - Development Guide

For what the mod is and how it plays, see [README.md](README.md).

## Source Map

| File | What is in it |
|---|---|
| `CobbleBand.java` | Registration, Pandorical content sync, the creative tabs, and the events: the preview tick, disconnects, the server stopping |
| `BandStandBlock.java` | The band stand: facing, and what each click puts on it or takes off it; copying a song |
| `BandStandBlockEntity.java` | The disc on a stand and the song on it, and what breaking gives back |
| `LengthScreen.java` | Choosing a song's length as its blank disc goes on the stand |
| `ComposeScreen.java` | Composing: tracks, the grid, knobs, the sound browser, the preview, leaving and signing |
| `Song.java` | A song: its length, tempo, range, tracks, knobs and notes, kept as NBT; a note as a `ShapedSound` |
| `SongLength.java`, `Tempo.java`, `Drift.java`, `Knob.java` | The lengths, tempos and motions a song can have, and each knob's range, step and wording |
| `SoundCatalog.java` | Every sound event, grouped by its id and found by words |
| `Discs.java` | Unfinished and signed songs as items |
| `Playback.java` | A signed disc playing in a jukebox, and a redstone pulse starting it again |
| `CopyCounts.java` | Saved data on the overworld counting the copies of each song, keyed by the id it was signed with |
| `mixin/JukeboxBlockEntityMixin.java` | The jukebox's tick plays the notes; its memory of power and of the song it holds |
| `mixin/JukeboxBlockMixin.java` | The jukebox's neighbours changing, for the pulse |
| `access/JukeboxMemory.java` | The duck interface the jukebox mixin answers to |
| `generate_textures.py` | Draws the disc and sheet music textures and the mod icon from the vanilla jar |

## How a song plays

A signed disc carries `minecraft:jukebox_playable`, naming one of four jukebox songs in the mod's data (`jukebox_song/bars_1` to `bars_8`). Their sound is `cobble-band-justfatlard:silence`, which no client has a file for, and they last an hour, so the game treats the disc as any other: hoppers, comparators (a song's comparator output is its bars), the jukebox's redstone signal while it plays, playlist mode, and stopping when the disc comes out.

The jukebox counts the ticks since its song began, and saves that count, so it is the song's clock. `JukeboxBlockEntityMixin` runs `Playback.tick` at the head of the jukebox's own tick: on a tick that lands on a step (the count divided by the tempo's ticks a step), each note on that step goes to `PandoricalApi.playShaped` at the jukebox with the song's range. Once every step and one more has played, it stops the jukebox's song itself. On the first tick it also says "Now Playing" with the title, after the game's own, which names only the length.

A pulse is a rising edge of `hasNeighborSignal`, remembered on the jukebox. The jukebox powers dust beside it when it starts, which feeds back to it; an edge in the first two ticks of a song is that, and is ignored.

## The composing screen

The grid is Pandorical's `pixel_canvas`: one byte a cell, 0 empty, 1 a note, 2 a note with knobs of its own, steps across and 25 semitone rows down. The client draws ahead and the server lays the same stroke with `PixelCanvas.apply`, then reconciles it with the song: a cell drawn over a note with its own knobs keeps them, and the cells go back to the client when it does. A right-click reports the cell (`PixelCanvas.ACTION_AT`), which is how a note is chosen for its own knobs.

Every panel is built when the screen opens and shown or hidden by updates: the grid and knobs swap with the sound browser, the knobs with the signing form.

Notes are played to the composer alone with `PandoricalApi.playShapedTo`: as they are drawn, as a knob turns, and by the preview, which steps on the server tick and moves the playhead over the grid.

## Installation

Install server-side alongside its declared dependencies (see `fabric.mod.json`); connecting clients need only Pandorical. Version targets live in `gradle.properties` (Minecraft, loader, Fabric API) and `fabric.mod.json` (Java).

`playShaped`, `playShapedTo` and `PixelCanvas.ACTION_AT` are new after Pandorical 15.46.0, which is why the floor is above it.

## Tests

`./gradlew runClientGameTest -Ptest.level=full` under xvfb (or `mc-test --full cobble-band`). `SongsWork` checks a song round-trips through a disc's data and a save, a disc in a jukebox plays each note on its tick and stops when taken out, a redstone pulse starts it again, copies are numbered, and a broken stand gives its disc back. `Showcase` takes the readme's pictures with `-Ppictures`.
