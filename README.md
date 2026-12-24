# Home Made Jewellery Manager

Android Studio starter project for a small handmade jewellery business.

## Current working MVP
- Offline SQLite database on each phone
- Dashboard with product count, stock units and estimated stock cost
- Jewellery product create, edit and delete
- Product code, category, stock, unit cost and selling price
- JSON export and restore for products, raw materials, customers, orders and expenses tables
- Language selector UI and Gujarati/Hindi app-name resources
- INR display

## Important scope note
This is the first MVP foundation, not the complete business suite yet. The current visible screens implement Dashboard, Products and Backup/Restore. The database already includes starter tables for materials, customers, orders and expenses, but their management screens, sales workflows, user login/roles, photo gallery, PDF/Excel reports and complete in-app Gujarati/Hindi translations are planned for the next development phase.

Each phone has its own database. Backups are manual; there is no automatic synchronization or merging. Restoring a backup replaces the supported tables on that phone. Always export a backup before restoring.

## Open in Android Studio (Windows 10)
1. Extract `HomeMadeJewelleryManager.zip`.
2. Open Android Studio.
3. Choose **Open** and select the extracted `HomeMadeJewelleryManager` folder (the folder containing `settings.gradle.kts`).
4. Allow Gradle sync. Internet is needed the first time to download Android Gradle Plugin and libraries.
5. If prompted, use JDK 17 (Android Studio's embedded JDK is suitable).
6. Connect an Android phone with USB debugging enabled, or create an emulator.
7. Choose the `app` run configuration and press **Run**.
8. To build APK: **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
9. Find the debug APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Build configuration
- Kotlin + Jetpack Compose
- Android Gradle Plugin 8.7.3
- Kotlin 2.0.21
- compileSdk 35 / minSdk 24
- SQLiteOpenHelper for offline storage

## Backup workflow
On phone A: Backup tab > Create backup > share/copy the JSON file to phone B.
On phone B: Backup tab > Choose backup file > select the JSON file.
Restoring overwrites records in the supported tables on phone B.
