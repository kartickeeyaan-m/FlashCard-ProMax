# FlashCard ProMax

A local-first, multilingual flashcard toolkit, specialized for Japanese language learning.

**Project maintainer: Kartickeeyaan M**

I started this project because I wanted control over the vocabulary I study, with listening, speaking and typing practice on my phone and laptop. FlashCard ProMax brings those capabilities into a private study workflow, without a required account or public deck publishing.

https://github.com/kartickeeyaan-m/FlashCard-ProMax/issues/1
[Watch the demo](https://github.com/kartickeeyaan-m/FlashCard-ProMax/raw/main/docs/assets/showcase.mp4)
## Features

- Create and edit custom decks; paste vocabulary or import CSV/TSV, with optional front and back images.
- Listen, speak and type; choose the languages on both sides independently (voice availability depends on device/browser).
- Japanese romaji conversion, hiragana, katakana, kanji candidates, reading matching and strict-script practice.
- Normal, inverse and both-direction study; shuffle, tag-based study and difficulty-based review.
- Reset deck progress without deleting cards; replay cards by difficulty.
- Private on-device or laptop storage, explicit backups, and optional paired two-way sync over a trusted local network.
- Dark interface and answer feedback sounds.

## Platforms

- **Android:** native APK (release builds to be attached to GitHub Releases).
- **Windows:** local browser interface powered by Node.js 24+, distributed as a ZIP. It is not a standalone EXE; the local server must remain running.
- No hosted account service is required. Internet access may be needed for speech services or externally linked media.
- Some platform-specific functions differ: direct Anki import and Android's device-specific AI/OCR tools are not included in the desktop version.

## Getting started

See [installation and study guide](docs/GETTING_STARTED.md). For developers, see [architecture](docs/ARCHITECTURE.md), [privacy](PRIVACY.md) and [security](SECURITY.md). See [build instructions](docs/BUILD.md) and [release checklist](docs/RELEASE_CHECKLIST.md).

## Project history and license

FlashCard ProMax is an independently maintained customization of the open-source [Loopky](https://github.com/jvsena42/loopky) project, with a new local-first workflow, Japanese-language tools, desktop application and paired sync. The original work is credited to João Victor Sena; Kartickeeyaan M maintains this adaptation. Original features and upstream code are not claimed as new work.

Licensed under the [MIT License](LICENSE) with the original copyright and permission notice retained. Third-party dependencies and assets have their own terms; see [third-party notices](THIRD_PARTY_NOTICES.md).
