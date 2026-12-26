# Build from source

## Android
- Install JDK 21, Android SDK platform 37 with minor API 2 and required build tools. The Gradle wrapper pins Gradle 9.9.3. See android/gradle/libs.versions.toml for dependency versions.
- Set ANDROID_HOME or put sdk.dir in an untracked android/local.properties.
- From android/, run ./gradlew :androidApp:assembleRelease --no-configuration-cache (Windows: gradlew.bat :androidApp:assembleRelease --no-configuration-cache).
- The application ID is com.kartickeeyaan.flashcardpromax, versionName 1.0.0, versionCode 100, minimum SDK 29.
- For signed builds set FLASHCARD_KEYSTORE_FILE, FLASHCARD_KEYSTORE_PASSWORD, FLASHCARD_KEY_ALIAS, FLASHCARD_KEY_PASSWORD securely in your local environment. Never commit secrets or a keystore. Keep the same identity and certificate for subsequent sideload updates.
- The candidate was compiled with a cached dependency mirror; Android lint and shared annotation extraction were excluded because their offline dependency was unavailable. A full clean online build, lint and on-device testing remain release gates. Do not omit those checks for the published release.

## Desktop
- Install Node.js 24+. In desktop/, run npm ci then npm test.
- Run npm start for local use or npm run lan for paired LAN sync. Use Chrome or Edge at http://127.0.0.1:8765.
- Runtime ZIP includes dependencies, not personal library files.
- Never bind the server publicly; export a local backup before version updates.

## Source and compatibility
The source tree excludes the previous iOS/CLI projects, build outputs, local configurations, signing and user records. The Android package ID changed, but internal namespaces and serialized record IDs remain stable. Some legacy shared data interfaces are retained where needed by the local storage implementation. No upstream native public-network client is shipped.
