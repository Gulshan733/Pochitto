# Troubleshooting

**The phone cannot find the PC.** Check Pochitto is running in the tray. On Wi-Fi: same network, set to Private in Windows, and run `allow-wifi.bat`. Some routers block devices from seeing each other; use USB.

**USB does not connect.** Run `adb devices` in a terminal. If the phone is missing or "unauthorized", turn on USB debugging and accept the prompt. Try another cable: some only charge.

**The knob shows "No speaker" or a dash.** Volume control uses Windows PowerShell. Company policies can block it. Check you can open PowerShell, then restart Pochitto.

**The knob shows "No music".** Start playing something. The program appears once it is using sound.

**The widget says "Nothing playing".** The player must show up in Windows' own media controls (the panel that appears when you press the volume keys).

**An app tile does nothing.** The app may have been moved or updated. Hold the tile and pick it again.

**Wrong code too many times.** After five wrong tries, wait a minute.

**The phone says the web engine is too old.** Update "Android System WebView" in the Play Store.

Still stuck? [Open an issue](https://github.com/Gulshan733/Pochitto/issues) with your Windows version, phone model and Android version.
