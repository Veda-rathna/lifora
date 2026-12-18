# Lifora Android

Native Kotlin + Jetpack Compose rewrite of the Lifora web app (repo Veda-rathna/remember-app).
Read docs/ARCHITECTURE.md before changing anything; docs/inventory.md is the feature checklist; docs/BUILD.md has the commands.

- No emojis in the UI. No WebView.
- Persisted names on the server and in the data keep the old name "remember" (cookie remember_session, etc.). Never rename them.
- Build and run tests before committing: ./gradlew testDebugUnitTest assembleDebug
