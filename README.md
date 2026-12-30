# PitchIQ — AI Football Prediction & Betting Analytics

PitchIQ is a Kotlin + Jetpack Compose Android application built with Material 3, MVVM architecture, Room caching, DataStore preferences, free-tier football APIs (**TheSportsDB** and **OpenLigaDB**), **Firebase Firestore** (Google Sign-In via Credential Manager), and **Firebase AI Logic (Gemini)**.

## Key Features

- **Home Dashboard**: Live, today, upcoming, and completed matches, league & date filters, top AI insight, accuracy/ROI snapshot, and quick Safe / Medium / High Risk slip shortcuts.
- **Matches & Deep Analysis**: Search across Premier League, La Liga, Serie A, Bundesliga, Ligue 1, Champions League, Europa League, and Conference League. Inspect last-10 match form, home/away splits, goals, clean sheets, failed to score, H2H history, and transparent notices whenever metrics (e.g., xG, xA, corners, cards, injuries, live odds) are unavailable on free feeds.
- **Gemini AI Match Intelligence (15 Markets)**: Keyless Firebase AI Logic integration (`gemini-4-hydrogen` with automatic failover to `gemini-3.5-flash-lite`) outputting validated structured JSON for all 15 betting markets with probability %, confidence, fair odds, and risk level.
- **Automatic Bet Slips**: Generates Safe, Medium Risk, and High Risk slips (maximum 3 matches each) strictly from statistically supported analyzed fixtures.
- **Smart Value & EV Detector**: Computes implied probability, fair odds, probability edge, and Expected Value (`EV = (Probability × Decimal Odds) − 1`) with manual bookmaker odds input.
- **Bet Slip Tracker**: Cloud-synced via Firebase Firestore under each user's UID. Log manual or AI slips, calculate stake/odds/potential returns, and settle as Won, Lost, or Void with terminal state locking.
- **Reports & Analytics**: Interactive Compose Canvas charts for accuracy trend, risk tier distribution, and accuracy by market, plus Brier score calibration, P&L, ROI, and immutable historical prediction logs.
- **Settings**: Dark/Light mode toggle, language selection, notification preferences, refresh interval, currency/stake defaults, local cache clearing, and Google Sign-Out.

## Architecture

- `app/src/main/java/com/example/AppCheckInit.kt`: Firebase App Check initialization (debug token via intent extra / release reCAPTCHA Enterprise).
- `app/src/main/java/com/example/data/remote/`: Provider abstraction (`FootballDataProvider`) with `TheSportsDbProvider` and `OpenLigaDbProvider`.
- `app/src/main/java/com/example/data/ai/`: `GeminiAnalysisService` using Firebase AI Logic structured JSON schemas.
- `app/src/main/java/com/example/data/local/`: Room cache database (`PitchIqDatabase`) & DataStore (`SettingsDataStore`).
- `app/src/main/java/com/example/data/firestore/`: Named Firestore database repository (`FirestoreRepository`) with hardened `firestore.rules`.
- `app/src/main/java/com/example/ui/`: Material 3 obsidian dark & light theme, reusable analytics cards, Compose Canvas charts, and all screens.

## Build & Setup

1. Open the project in Android Studio (AGP 9.x / JDK 11+).
2. No Gemini API key is required — Firebase AI Logic authenticates through Firebase App Check.
3. No paid football API key is required — TheSportsDB public v3 and OpenLigaDB run out of the box.
4. Build and install:
   ```bash
   ./gradlew :app:assembleDebug
   ```
5. Run local Firestore rules tests (with emulator running on port 8085):
   ```bash
   FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
   ```
