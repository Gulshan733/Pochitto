# Contributing

Thanks for helping.

1. For a bug, [open an issue](https://github.com/Gulshan733/Pochitto/issues) with your Windows version, phone model and Android version.
2. For a larger change, open an issue first so we can agree on it.
3. Fork, make a branch, and keep each pull request to one thing.
4. Run `./build.sh` before you push. For screen changes, add a screenshot.

**Themes** are the easiest contribution: add one JSON file to `themes/` (see [themes/README.md](themes/README.md)).

**Popular apps** live in `agent/src/main/resources/catalog.json`.

Keep the phone screen working on Android 5: no features newer than Chrome 95, and test both orientations.

Never commit `signing-key/` or any other key or password.
