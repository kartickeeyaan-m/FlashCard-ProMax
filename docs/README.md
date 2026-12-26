# FlashCard ProMax website
Static HTML, CSS and JavaScript. No build step or backend is needed.

## GitHub Pages
1. Copy the website files (index.html and accompanying files) into your site's publishing folder (for example, docs/ in the repository).
2. In Settings > Pages choose Deploy from a branch, select the branch and publishing directory.
3. Once your release is actually published, edit release-config.js: set repository to the HTTPS URL of your official GitHub repository and tag to the published release tag. Set android, desktop and checksums to either the exact asset file names or their full GitHub release-download URLs.
4. Upload the Android APK, Windows setup EXE and checksum text to the GitHub release, not to the website.
5. Commit the configuration and check every download. Until repository is set, the website intentionally disables release links.

No credentials, personal flashcard decks, Android signing keys or private data should be committed. The website includes the original project attribution in the footer and license text. The interactive demonstrations offer seven sample languages, three flashcards per language, and three Japanese reading examples; they are not the complete desktop or Android app.

The website currently describes Android 1.0.0 and desktop 1.0.2, which are release candidates pending physical-device and remaining licensing checks.

The searchable language directory is generated from the released desktop language catalog (71 languages, 101 locale choices) and Android common fallback list (32 languages, 38 locale choices). Actual speech availability varies by runtime/device. Keep languages.js synchronized with the app lists if they change.
