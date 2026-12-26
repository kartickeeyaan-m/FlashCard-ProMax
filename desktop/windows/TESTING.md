# Windows installer candidate checks
- Node runtime 24.24.0 SHA-256 verified against official published Windows x64 checksum.
- Cross-compiled Go GUI x64 Windows launcher; NSIS Windows executable compiled successfully.
- All 28 Node tests passed in Linux, including installed-service handshake, opt-in LAN enable/disable, rejected unauthorized/cross-origin requests, graceful shutdown, and persistence after restart.
- Headless Chrome regression passed: deck cover, Japanese input, inverse study, mock speech results (not real microphone), four answer sound playback calls, responsive study layout, data persisted.
- Headless Chrome Settings test passed: enable/disable LAN and stop the installed service.
- Actual Windows GUI installer execution, shortcuts, browser opening, firewall prompts, actual speech recognition, and phone-to-Windows pairing require on-device validation. The installer is unsigned. Before public release, test on Windows 10/11 x64, check Windows Security, and confirm third-party redistribution rights. No claim of real microphone or physical Windows testing is made.
