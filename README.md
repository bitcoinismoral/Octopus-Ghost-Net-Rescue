# Octopus Ghost Net Rescue

A free and open-source Android game about **ghost nets** (lost and abandoned fishing gear) and the
remarkable intelligence of **octopuses**.

You're a diver clearing ghost nets from a reef. Every octopus you free becomes a helper that acts the way
real octopuses do: it picks nets apart with its dexterous arms, explores and finds other trapped
octopuses, and camouflages itself when a fishing boat arrives. If a trawl net does catch one, it may squirt
ink and jet away. When a boat comes, swim up under it and poke holes in the hull until it gives up and
heads back to port, before it hauls octopuses aboard and dumps another net.

Every rescue shows a short octopus fact or ghost-gear fact at the bottom of the screen. Sources for all
facts are in [FACTS.md](FACTS.md).

## Features

- Level-based reefs that grow bigger, with more nets and more frequent boats
- Octopus helpers with behavior grounded in real octopus biology
- Floating joystick + action button, plus keyboard and game controller support
- No ads, no tracking, no analytics, **no internet permission**
- No third-party libraries; everything is drawn with Android's Canvas
- Works offline on Android 7.0 (API 24) and later

## Controls

| Input | Touch | Keyboard / controller |
| --- | --- | --- |
| Swim | Drag on the left half of the screen | Arrow keys / WASD / D-pad |
| Cut net / poke hull | Hold on the right half of the screen | Space / Enter / A |
| Pause | Pause button (top right) or Back | Esc / Start / P |

## Building

Requirements: JDK 17 and the Android SDK (platform 35).

```sh
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # unsigned release APK
```

Every push to `main` is built by GitHub Actions; the APKs are attached to the workflow run, and tagged
versions (`v*`) are published as GitHub releases.

## F-Droid

The app is set up for F-Droid inclusion:

- GPL-3.0-or-later, no proprietary dependencies, no non-free network services
- Dependency metadata blob disabled (`dependenciesInfo { includeInApk = false }`)
- Store listing text and icon in `fastlane/metadata/android/en-US/`

To submit, open a merge request to [fdroiddata](https://gitlab.com/fdroid/fdroiddata) with a metadata file
for `io.github.bitcoinismoral.octopusrescue`, pointing at a tagged release (e.g. `v1.0.0`).

## Project layout

```
app/src/main/java/io/github/bitcoinismoral/octopusrescue/
  MainActivity.kt   Activity, full-screen setup, back handling
  GameView.kt       Game loop, touch/keyboard input, menus
  Game.kt           Rules and simulation (diver, nets, octopus AI, boats, trawls)
  Renderer.kt       All drawing, HUD and fact banner
  Entities.kt       Data classes for diver, nets, octopuses, boats, particles
  World.kt          Seabed, rocks, kelp and coral
  Facts.kt          Octopus and ghost-gear facts (sources in FACTS.md)
  Prefs.kt          Saved progress (on device only)
```

## Contributing

Issues and pull requests are welcome, especially new facts (with sources), translations, accessibility
improvements and art.

## A note on real life

Removing ghost nets takes training. If you find lost fishing gear, report it to local authorities or a
ghost-gear removal group. And please never damage real boats; the hull-poking is just a game mechanic.

## License

Copyright (C) 2026 the Octopus Ghost Net Rescue contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3 of the License, or (at your
option) any later version. See [LICENSE](LICENSE).
