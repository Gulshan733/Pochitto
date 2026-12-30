# How it works

```
Android app (a thin WebView shell)
        |  HTTP over USB (adb reverse) or Wi-Fi
        v
PC app (Java)  --->  Windows: open apps, send keys, tray icon
        |
        +--------->  helper.ps1 (PowerShell): volume, microphone, now playing
```

| Folder | What is in it |
|---|---|
| `agent/` | PC app: Java 17, the JDK's HTTP server, Gson and JNA |
| `web/` | Phone screen and PC editor: React, TypeScript, Vite |
| `android/` | Phone app: plain Java, finds the PC and shows the screen |
| `installer/` | NSIS script for the Windows setup |
| `themes/` | Example theme and the theme format |

## Ports

TCP 8765 serves the screens and the API. UDP 8766 answers the phone's search for the PC.

## Local API

Phones send their pairing token in `X-Token`. Every POST also needs `X-Deck: 1`.

| Request | Purpose |
|---|---|
| `POST /api/pair` | Exchange the 6 digit code for a token |
| `GET /api/state` | Pages, buttons (without their actions) and themes |
| `GET /api/events` | Tells screens when the settings change |
| `POST /api/press` | Press a button by id |
| `GET /api/apps`, `POST /api/assign` | List apps and put one on a tile |
| `GET /api/live` | Volume levels and the current song |
| `POST /api/volume` | Set `speaker`, `music` or `mic` to 0 to 100 |
| `POST /api/media` | `playpause`, `next` or `previous` |
| `POST /api/config` | Save settings (editor on the PC only) |

## Testing without Windows

`-Ddeck.fakeApps=apps.json` supplies an app list (`[{"Name":"…","AppID":"…"}]`) and `-Ddeck.fakeLive=live.json` supplies volume levels and a song (`{"speaker":{"level":50,"muted":false},"music":null,"mic":null,"media":null}`).
