# FlashCard ProMax Desktop 1.0.2

Maintained by Kartickeeyaan M. The Windows x64 release is installed by running the setup EXE. It bundles Node.js and dependencies and creates Start menu and desktop shortcuts. Launch the shortcut to open the local application at http://127.0.0.1:8765 in Chrome or Edge app mode (default browser fallback). No terminal or separate Node installation is needed.

- Before updating from the older ZIP version, export the old library backup in Settings and stop its terminal. Import the backup into an empty new library. Do not delete the old folder until verification.
- The installed library lives in %LOCALAPPDATA%\FlashCard ProMax\data. Updates and uninstallation preserve it.
- Enable or disable encrypted LAN sync directly in Settings. Use trusted private networks only. After closing the browser window, the local service can remain running; use Settings > Stop desktop service to stop it.
- Speak and Listen depend on installed browser services; live microphone recognition is not guaranteed to operate offline.
- The setup and launcher are unsigned; do not bypass security warnings for unverified downloads.

For source development, install Node.js 24+, run npm ci, npm test and npm start. The source CLI --lan flag remains for optional sync. See windows/BUILD.md to reproduce the Windows distribution; see ../docs/GETTING_STARTED.md for users.
