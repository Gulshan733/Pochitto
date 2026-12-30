<div align="center">

# Pochitto

**Turn an old Android phone into a macro deck for your Windows PC.**

Open apps, run shortcuts, turn the volume with a real feeling knob and see what is playing, all from a phone you already own. No root. No account. No cloud.

*Pochitto* (ポチッと, "po-CHEE-toh") is the Japanese sound of pressing a button.

[![Build](https://github.com/Gulshan733/Pochitto/actions/workflows/build.yml/badge.svg)](https://github.com/Gulshan733/Pochitto/actions/workflows/build.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Windows](https://img.shields.io/badge/PC-Windows%2010%2F11-0078D6)
![Android](https://img.shields.io/badge/phone-Android%205%2B-3DDC84)

<img src="docs/images/landscape.png" width="860" alt="Pochitto on a phone: twelve app tiles, a volume knob and the current song">

</div>

## What you get

- **12 big app tiles.** Tap an empty tile, pick an app from your Start menu. An app that is already open comes to the front.
- **A volume knob that does three jobs.** Turn it for the speaker, tap the middle to switch to music only, tap again for the microphone.
- **A widget under the knob:** the current song with play and skip, or a calendar.
- **Pages for everything else:** shortcuts, typed text, websites, files, media keys, commands and multi step macros.
- **Six themes**, plus your own as a small JSON file.
- **USB or Wi-Fi**, whichever you have.

## Screenshots

| Turn only the music down | Calendar, knob on the left |
|---|---|
| <img src="docs/images/music.png" alt="Knob set to Music"> | <img src="docs/images/calendar.png" alt="Calendar widget with the knob on the left"> |

| Hardware theme with a scroll wheel | Frost theme |
|---|---|
| <img src="docs/images/wheel.png" alt="Scroll wheel style"> | <img src="docs/images/frost.png" alt="Light theme"> |

<div align="center">
<img src="docs/images/portrait.png" width="300" alt="Upright layout">
&nbsp;&nbsp;
<img src="docs/images/portrait-neon.png" width="300" alt="Upright layout in the Neon theme">
</div>

**The editor on your PC** (themes, pages, knob and widget settings):

<img src="docs/images/editor.png" width="860" alt="Pochitto editor">

<sub>Screenshots are captured from the real app screens in a desktop browser, with a sample song. App names and logos belong to their owners; Pochitto is not affiliated with them.</sub>

## Install

You need a Windows 10 or 11 PC and a phone with Android 5 or newer.

1. **PC:** download `Pochitto-Setup.exe` from [Releases](https://github.com/Gulshan733/Pochitto/releases) and run it. Java is included.
2. **Phone:** download `Pochitto.apk` from the same page and install it.
3. Open both. Type the 6 digit code from the PC into the phone, once.

No download there yet, or you prefer your own build? See [Build it yourself](#build-it-yourself).
The full walk through, including USB and firewall steps, is in the [install guide](docs/INSTALL.md).

## Documentation

| | |
|---|---|
| [Install guide](docs/INSTALL.md) | PC, phone, USB, Wi-Fi, updating, uninstalling |
| [User guide](docs/USAGE.md) | Tiles, pages, the knob, widgets, button types |
| [Themes](themes/README.md) | Make and share your own look |
| [Troubleshooting](docs/TROUBLESHOOTING.md) | Phone cannot find the PC, knob does nothing, and more |
| [How it works](docs/ARCHITECTURE.md) | Parts, local API, security model |
| [Changelog](CHANGELOG.md) | What changed |

## Build it yourself

On Linux or WSL, with Node 18+, JDK 17+ and Maven:

```bash
git clone https://github.com/Gulshan733/Pochitto.git
cd Pochitto
./build.sh             # PC app       -> dist/pochitto.jar
./build-apk.sh         # phone app    -> dist/Pochitto.apk
./build-installer.sh   # Windows setup -> dist/Pochitto-Setup.exe
```

The extra packages for the APK and installer are listed at the top of each script.
On Windows you can also run `dist/pochitto.jar` with `start-pochitto.bat`.

## Privacy and security

Everything stays between your phone and your PC. A phone must pair with a code, and can only press buttons you made and control volume and playback. Traffic is **not encrypted**, so use USB or a network you trust. Details in [SECURITY.md](SECURITY.md).

## Project status

Version 0.4.0, an early release. The screens and server are tested. The Windows volume and "now playing" code is new in this version, so please [report](https://github.com/Gulshan733/Pochitto/issues) anything odd.

Ideas for later: pages that follow the active app, OBS live state, meetings in the calendar.

## Contributing

Bug reports, themes and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md).

## License

[MIT](LICENSE). Third party parts are listed in [THIRD-PARTY.md](docs/THIRD-PARTY.md).
