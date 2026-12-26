# Architecture

Android is Kotlin/Jetpack Compose with a Kotlin Multiplatform shared domain/data layer inherited from the upstream project. The desktop edition is a separate Node.js HTTP server and browser frontend (HTML/CSS/JavaScript); it uses a local SQLite-backed library.

The desktop interface listens only on loopback, by default port 8765. Enabling LAN mode adds a separate sync endpoint on port 8766. Paired exchange uses AES-256-GCM envelopes with a shared secret; record hashes support conflict detection. This describes the current implementation, not an independent security certification. Legacy internal record paths and manifest schema identifiers are intentionally retained for backup compatibility. Do not rename them without an explicit migration and compatibility tests on both platforms.

Japanese input relies on kana conversion and dictionary-derived candidates/reading matching. Speech uses the platform/browser recognition engine; listening uses available text-to-speech voices. Device capabilities and pronunciation results vary. Images can be locally attached or externally referenced. The UI is intended as a learning tool, not a certified language assessment.
