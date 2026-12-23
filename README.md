<img src="packaging/ScrDeck.png" alt="" width="112">

# ScrDeck

A toolbar for [scrcpy](https://github.com/Genymobile/scrcpy), the Android screen mirroring tool. It sits on the side of the phone window, like the one on the Android emulator, and adds the buttons scrcpy doesn't have.

<img src="docs/mirroring.png" alt="A Pixel 7 Pro mirrored on a Mac with the ScrDeck toolbar docked to its right, and the ScrDeck window in front" width="640">

- **Screenshot:** full resolution, straight from the phone. Preview it, then copy or save it, or set it to do either right away.
- **Record:** start and stop without interrupting the mirror.
- **Phone buttons:** power, volume, back, home and recents.
- **Settings:** save folder, resolution, bitrate, audio, always on top, and phone screen off.

The start window lists your phones, with the settings under them. It follows your system's light or dark mode.

<img src="docs/start-window.png" alt="The ScrDeck start window with a Pixel 7 Pro connected by USB and the settings below it" width="400">

## Built on scrcpy

ScrDeck starts scrcpy and works alongside it. scrcpy does the mirroring, control and recording. ScrDeck is not a fork: it contains no scrcpy code and doesn't ship scrcpy, so you install that separately. This project isn't affiliated with scrcpy or Genymobile.

scrcpy is Copyright (C) 2018 Genymobile and Copyright (C) 2018-2026 Romain Vimont, under the [Apache License 2.0](https://github.com/Genymobile/scrcpy/blob/master/LICENSE).

## What you need

- An Android phone with [USB debugging](https://developer.android.com/studio/debug/dev-options) turned on
- scrcpy: `brew install scrcpy` on a Mac, or see [scrcpy's install guides](https://github.com/Genymobile/scrcpy#get-the-app)
- adb. If you have Android Studio you already have it, and ScrDeck uses that copy. If not, on a Mac run `brew install --cask android-platform-tools`.
- A JDK, version 17 or newer, to build it

## Build and run

| Task | Command |
| --- | --- |
| Build an app with its own Java, for the system you're on | `./gradlew packageApp` (in `build/app`) |
| Build a jar | `./gradlew jar` (in `build/libs`) |
| Run the jar | `java -jar build/libs/scrdeck.jar` |
| Run the tests | `./gradlew test` |

On a Mac, drag `build/app/ScrDeck.app` into Applications.

## Where it works

ScrDeck is written for macOS, Windows and Linux, but so far it has only been used with a real phone on macOS. On Linux it has been run with a simulated phone, and on Windows it hasn't been run at all.

- Recordings have no sound.
- On Windows, recordings are saved as `.mkv` because scrcpy can't be stopped cleanly there.
- On Linux under Wayland, the toolbar can't follow the phone window. It floats, and you can drag it.

## How it's put together

Kotlin and Swing, with [FlatLaf](https://github.com/JFormDesigner/FlatLaf) for the look and [JNA](https://github.com/java-native-access/jna) to find the phone window. The code is in `src/main/kotlin`:

| File | What it does |
| --- | --- |
| `Deck.kt` | Runs scrcpy and adb, and holds the app's state |
| `Toolbar.kt` | The toolbar and its messages |
| `PhoneWindow.kt` | Finds the scrcpy window on each system |
| `Home.kt` | The start window: phones and settings |
| `Preview.kt` | The screenshot preview |
| `Theme.kt`, `Controls.kt`, `Icons.kt` | Light and dark colours, and the drawn controls |
| `Tools.kt` | Finds and runs scrcpy and adb |
