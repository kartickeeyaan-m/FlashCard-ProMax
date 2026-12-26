# Release candidate checklist

- [x] Android application ID and version set to com.kartickeeyaan.flashcardpromax / 1.0.0.
- [x] New private release key generated; never publish the key or password.
- [x] Public account, community browsing and recap UI removed; old native public-network client and FFI bindings removed.
- [x] Source distribution excludes user data, build caches and unrelated platform projects.
- [x] Desktop Node suite twice: 27/27 passed each.
- [x] Android host-level local store smoke checks twice: persistence, UTF-8, media, backup and restore, unsafe paths and reset isolation.
- [x] Android release compilation completed (offline lint/annotation extraction excluded).
- [x] Portable source Gradle task configuration dry-run passed using cached mirror.
- [ ] Build portable source on a fresh machine with online dependencies and run full lint.
- [ ] Test Android APK twice on a physical device and Windows desktop installation in Chrome/Edge twice. No physical device, Windows or functioning Chromium executable was available in the build environment.
- [ ] Test old-to-new app export/restore and two-device pairing with actual Android/Windows hardware. Verify all study modes, audio, images, keyboard and microphone behavior.
- [ ] Independently audit all third-party assets/dependencies and network data flows; confirm privacy policy and reporting channel.
- [ ] Review git diff and security findings, then create public GitHub release.

Do not uninstall the old application before exporting and verifying a backup. This new application ID installs separately. Upload the source to GitHub; attach the APK and desktop ZIP through GitHub Releases, not as regular Git-tracked files. Attach the public SHA-256 list; never attach the private signing backup. Use the release asset URLs for a static download website.
