# Install guide

## 1. On the PC (Windows 10 or 11)

Run `Pochitto-Setup.exe`. Java is included. The installer is not code signed, so Windows may say the publisher is unknown: choose **More info**, then **Run anyway**. Only do this for a file you downloaded from this repository or built yourself.

Pochitto opens in its own window and stays in the system tray near the clock. Right click the tray icon for **Start with Windows** or **Quit**.

## 2. On the phone (Android 5 or newer)

Copy `Pochitto.apk` to the phone and open it. Android asks you to allow installing from that app: allow it, install, then you can turn the permission off again.

## 3. Connect

Open Pochitto on both. The phone looks for the PC by itself; type the 6 digit code once. The **Link** button on the phone lets you force USB or Wi-Fi.

### USB (fastest, also charges the phone)

1. Install the Android tools on the PC: `winget install Google.PlatformTools`
2. On the phone, open Settings > About phone, tap **Build number** seven times, then turn on **USB debugging** in Developer options.
3. Plug in the cable and accept the prompt on the phone.

### Wi-Fi

1. PC and phone must be on the same network.
2. In Windows, set that network to **Private**.
3. The installer adds the firewall rule. If you run the jar yourself, run `allow-wifi.bat` once.

## Updating

Run the newer setup file and install the newer APK over the old one. Your buttons, themes and paired phones are kept in `%APPDATA%\Pochitto`.

**Coming from PocketDeck?** The setup removes the old PC app and copies your buttons across. The phone app is a new app: uninstall PocketDeck on the phone, install Pochitto and enter the code once.

## Uninstalling

Windows Settings > Apps > Pochitto > Uninstall. Delete `%APPDATA%\Pochitto` to remove your settings too.
