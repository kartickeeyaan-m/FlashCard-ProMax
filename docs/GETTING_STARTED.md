# Getting started

## Android
Download the signed APK from the project's GitHub Releases once a verified public release exists. Android may ask you to authorize installation from your browser or file manager. Verify that the release and checksum are from the project's official repository before installing. Grant microphone permission only if you want to use Speak. Voice recognition may not reliably recognize isolated syllables.

Existing private-edition users: export an Android-compatible ZIP backup first. Do not uninstall your working app. A different Android application ID installs separately; restore your backup in the new app and verify deck counts, tags, images and progress before deleting anything. Pair again if necessary.

## Windows
1. Install Node.js 24 or later from https://nodejs.org/.
2. Extract the desktop release ZIP. Run `start-windows.bat` for local study or `start-lan-windows.bat` to enable optional phone sync.
3. Open http://127.0.0.1:8765 in Chrome or Edge. Keep the server terminal running during use.
4. On upgrades, export a backup, stop the server, preserve the existing data directory, and refresh the browser after relaunch.

## Import
Use a two-column UTF-8 CSV or tab-separated file (front, back), or a header with optional media:
```csv
front,back,front_image,back_image
ねこ,Cat,,
ありがとう,Thank you,,
```
Use direct HTTPS image URLs only for material you have permission to use, or attach your own images on each side. Audio is optional because Listen is built in.

## Study and sync
Set front/back language names and direction, then practice by listening, typing or speaking. The Japanese reading mode can accept matching script variants while strict-script mode checks the writing itself. Speech recognition is not a phonetic pronunciation assessment.

Keep both devices on a trusted private network. Start LAN mode on the laptop, use its pairing address and secret from Settings, and connect in Android settings. Treat the key like a password. Back up both libraries before pairing or restoring; never forward the sync port to the public Internet. Conflicting changes may require user review.
