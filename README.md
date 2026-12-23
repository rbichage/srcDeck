<img src="packaging/ScrDeck.png" alt="" width="112">

# ScrDeck

A toolbar for [scrcpy](https://github.com/Genymobile/scrcpy), the Android screen mirroring tool. It sits on the side of the phone window, like the one on the Android emulator, and adds the buttons scrcpy doesn't have.

<img src="docs/mirroring.png" alt="A Pixel 7 Pro mirrored on a Mac with the ScrDeck toolbar docked to its right, and the ScrDeck window in front" width="640">

- **Screenshot:** full resolution, straight from the phone. Preview it, then copy or save it, or set it to do either right away.
- **Record:** start and stop without interrupting the mirror.
- **Phone buttons:** power, volume, back, home and recents.
- **Drag and drop:** drop an APK on the phone window to install it. Any other file is copied to the phone's Download folder.
- **Copy and paste:** what you copy on the phone can be pasted on the computer. To paste the other way, press Ctrl+V in the phone window, or Cmd+V on a Mac.
- **Settings:** save folder, resolution, bitrate, audio, always on top, and phone screen off.

The start window lists your phones, with the settings under them. It follows your system's light or dark mode.

<img src="docs/start-window.png" alt="The ScrDeck start window with a Pixel 7 Pro connected by USB and the settings below it" width="400">

## Built on scrcpy

ScrDeck starts scrcpy and works alongside it. scrcpy does the mirroring, control, recording, drag and drop, and copy and paste. ScrDeck is not a fork: it contains no scrcpy code and doesn't ship scrcpy, so you install that separately. This project isn't affiliated with scrcpy or Genymobile.

scrcpy is Copyright (C) 2018 Genymobile and Copyright (C) 2018-2026 Romain Vimont, under the [Apache License 2.0](https://github.com/Genymobile/scrcpy/blob/master/LICENSE).

## Install

Get the file for your system from the [latest release](https://github.com/rbichage/srcDeck/releases/latest). The zip and tar files there are only the source code.

**Mac with Apple silicon**

1. Install scrcpy: `brew install scrcpy`
2. Open the `.dmg` and drag ScrDeck into Applications.
3. Open ScrDeck. Apple hasn't notarized it, so macOS blocks it the first time. To allow it, open System Settings, then Privacy & Security, and click Open Anyway.

**Windows**

1. Install scrcpy: `winget install --exact Genymobile.scrcpy`
2. Run the `.exe`. It isn't signed, so Windows may warn you. To go on, click More info, then Run anyway.

**Linux**

1. Install scrcpy with [its own guide](https://github.com/Genymobile/scrcpy/blob/master/doc/linux.md).
2. Run `sh ScrDeck-*-linux-x64.sh`. It installs ScrDeck for you only, without root. To remove it, run the same command with `--uninstall`.

Then turn on [USB debugging](https://developer.android.com/studio/debug/dev-options) on your phone and plug it in.

ScrDeck also needs adb. If you have Android Studio you already have it, and ScrDeck uses that copy. If not, install Google's [platform tools](https://developer.android.com/tools/releases/platform-tools). On a Mac that's `brew install --cask android-platform-tools`.

## Build and run

You need a JDK, version 17 or newer.

| Task | Command |
| --- | --- |
| Build an app with its own Java, for the system you're on | `./gradlew packageApp` (in `build/app`) |
| Build an installer: `.dmg`, `.exe` or `.sh`, for the system you're on | `./gradlew packageInstaller` (in `build/installer`) |
| Build a jar | `./gradlew jar` (in `build/libs`) |
| Run the jar | `java -jar build/libs/scrdeck.jar` |
| Run the tests | `./gradlew test` |

To publish a release, set `version` in `build.gradle.kts`, then push a matching tag such as `v1.2.0`. GitHub builds the three installers and attaches them.

## Where it works

ScrDeck is written for macOS, Windows and Linux, but so far it has only been used with a real phone on macOS. On Linux it has been run with a simulated phone, and on Windows it has only been installed and opened, by the automatic build.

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
| `Output.kt` | Reads what scrcpy prints, for messages about dropped files |
| `Tools.kt` | Finds and runs scrcpy and adb |

## License

Copyright 2026 Reuben Bichage. ScrDeck is under the [Apache License 2.0](LICENSE), the same license as scrcpy.
