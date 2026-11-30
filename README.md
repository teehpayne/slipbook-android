# Slipbook

Slipbook is an Android app for tracking receipt expenses. Pick a receipt photo and the app looks for the store name and total. Check both before you save. The Latin-script text recognition model comes with the app, so scanning works offline. [Google ML Kit documentation](https://developers.google.com/ml-kit/vision/text-recognition/v2/android)

## Instructions

On an empty ledger, tap **Try a sample receipt**. The scan should fill in **MAPLE CORNER** and **$15.12**. To use your own receipt, tap **Scan photo** and pick an image.

Review the merchant and amount, pick a category and purchase date, and add a note if you want. If the scan misses the total, type it in. **View scanned text** shows what the app read. You can also use **Add manually** to enter the whole receipt yourself.

Tap a saved receipt to change or delete it. The category buttons filter both the receipt list and the spending total. SQLite keeps your entries and any recognized text on the device. The app reads the selected photo for the scan and keeps only the text.

## Running the project

Open the project in Android Studio with JDK 17 and Android SDK 36. Run the `app` configuration on a device or emulator with Android 9 (API 28) or newer.

From the project folder, run `./gradlew assembleDebug` or `.\gradlew.bat assembleDebug` in PowerShell. The APK lands at `app/build/outputs/apk/debug/app-debug.apk`. You can also download the `slipbook-debug` artifact from a successful [GitHub Actions run](https://github.com/teehpayne/slipbook-android/actions).

## Tests

Run `./gradlew testDebugUnitTest` to check the receipt parser and USD amount validation. Run `./gradlew connectedDebugAndroidTest` on a fresh emulator to scan the sample receipt, save it, filter the ledger, edit the amount, and delete the entry. GitHub Actions runs the emulator check with Wi-Fi and mobile data turned off.
