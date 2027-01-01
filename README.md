# Octopus Ghost Net Rescue

A free and open-source Android game about **ghost nets** (lost and abandoned fishing gear) and the
remarkable intelligence of **octopuses**.

You're a diver clearing ghost nets from a reef. Every octopus you free becomes a helper that acts the way
real octopuses do: it picks nets apart with its dexterous arms, explores and finds other trapped
octopuses, and camouflages itself when a fishing boat arrives. If a trawl net does catch one, it may squirt
ink and jet away. When a boat comes, swim up under it and poke holes in the hull until it gives up and
heads back to port, before it hauls octopuses aboard and dumps another net.

Every rescue shows a short fact at the bottom of the screen: about octopus biology, about octopus minds
(their intelligence, their capacity to feel, and why they matter for their own sake), or about ghost gear.
Sources for all facts are in [FACTS.md](FACTS.md).

## Plastic bags, the shop, and real-world cleanups

Plastic bags drift through every reef. Swim into them to collect them, then spend them in the shop on
new wetsuits, net cutters and hull-poking harpoons (better tools work faster).

Every **1,000 bags** a player collects (lifetime total; spending doesn't count against it) unlocks a
**Real-world cleanup** email. The game opens the player's own email app with a pre-filled message and a
claim code addressed to Bitcoinismoral@protonmail.com, and for each one the developer has pledged to
collect a real bag of trash from a beach. The app itself never sends anything and has no internet
permission; nothing leaves the device unless the player presses send in their mail app.

## Donate

The game is free and always will be. If you'd like to support the developer's time and the gas money for
trips to pick up real trash from beaches, donations are welcome (and completely optional):

| Network | Address |
| --- | --- |
| Bitcoin | `bc1qdgl9ujs8cktj2k63af4msqtsmfkfev8hkqnhkp` |
| Lightning | `exquisiteabundance648229@getalby.com` |
| Monero | `8Bggp4fSrRACnoDeX4kAZKNb281geid56NXJr1j5pL9udD1C8X79SyGBKQyoBQUBc98qpEJnczzF4F3jLuRb16wFMR5ZnNj` |

The same addresses are in the app under **Support the cleanup**, with Copy and Open-in-wallet buttons.

## Install

- **Obtainium** (auto-updates from GitHub releases):
  [Add to Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/bitcoinismoral/Octopus-Ghost-Net-Rescue),
  or in Obtainium tap *Add App* and paste `https://github.com/bitcoinismoral/Octopus-Ghost-Net-Rescue`.
- **GitHub releases:** download the latest `OctopusGhostNetRescue-v*.apk` from the
  [Releases page](https://github.com/bitcoinismoral/Octopus-Ghost-Net-Rescue/releases).
- **Zapstore:** search for *Octopus Ghost Net Rescue* in the [Zapstore](https://zapstore.dev) app.
- **F-Droid:** submitted; F-Droid requires 6 months of public development first, so it will be resubmitted in mid-2027.

## Features

- Level-based reefs that grow bigger, with more nets and more frequent, more aggressive boats
- Collect plastic bags and spend them on suits, cutters and harpoons
- Real-world cleanup pledge for every 1,000 bags collected
- Optional Bitcoin, Lightning and Monero donations (in-app, no permissions needed)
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
| Collect plastic bags | Swim into them | |
| Pause | Pause button (top right) or Back | Esc / Start / P |

## Building

Requirements: JDK 17 and the Android SDK (platform 35).

```sh
./gradlew assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease    # unsigned release APK
```

Every push to `main` is built by GitHub Actions. Tagged versions (`v*`) are signed with the developer's
private release key (kept in GitHub Actions secrets) and published as GitHub releases. The committed
`app/debug.keystore` is a public test key for development builds only.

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
  Facts.kt          Octopus, octopus-mind and ghost-gear facts (sources in FACTS.md)
  Shop.kt           Suits, cutters and harpoons
  Prefs.kt          Saved progress (on device only)
```

## Contributing

Issues and pull requests are welcome, especially new facts (with sources), translations, accessibility
improvements and art.

## A note on real life

Removing ghost nets takes training. If you find lost fishing gear, report it to local authorities or a
ghost-gear removal group. And please never damage real boats; the hull-poking is just a game mechanic.

## Credits

Created by **bitcoinismoral**, developed together with **Claude** (Anthropic). See [AUTHORS.md](AUTHORS.md).

## License

Copyright (C) 2026 bitcoinismoral and the Octopus Ghost Net Rescue contributors.

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3 of the License, or (at your
option) any later version. See [LICENSE](LICENSE).
