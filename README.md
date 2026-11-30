# Slipbook

Slipbook is a native Android receipt ledger. It turns a receipt photo into a draft expense using the bundled Latin-script model from [Google ML Kit Text Recognition v2](https://developers.google.com/ml-kit/vision/text-recognition/v2/android). It works offline once installed.

## Instructions

1. Open Slipbook and select **Try a sample receipt** on the empty ledger. The sample runs through the same OCR pipeline as an imported photo and should suggest **MAPLE CORNER** and **$15.12**. To use your own image, select **Scan photo** and choose a photo from Android's file picker.
2. Review or edit the merchant and amount. Choose a category and purchase date and optionally add a note. **View scanned text** shows the original OCR results when available.
3. Save the expense. The ledger lists receipts by purchase date and shows the count and spending total in USD. Select a category to narrow the list and recalculate the summary.
4. Tap a saved receipt to edit or delete it. **Add manually** opens the same form without a photo.

If the app cannot open the photo or find readable text, it opens a blank form with the option to choose a different photo. If the scan has text but lacks a clear total, the amount stays blank. The form requires a merchant and a positive USD amount with no more than two decimal places.

## Build and run

Open this repository in Android Studio with JDK 17 and Android SDK 36 installed. Run the `app` configuration on an Android 9 (API 28) or newer device or emulator. The debug APK is also available under **Artifacts** in [GitHub Actions](https://github.com/teehpayne/slipbook-android/actions).

Build from a terminal with `./gradlew assembleDebug`, or `gradlew.bat assembleDebug` on Windows. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Implementation and verification

- **Image processing.** Android's file picker provides access to the selected image. Slipbook decodes and downsizes large photos before passing them to ML Kit. A small parser suggests a merchant and an explicitly labeled total from the recognized text.
- **Local storage.** SQLite stores expense details and OCR text for later review. Slipbook keeps the selected photo out of its database and does not upload receipt data. The app supports USD and Latin-script OCR.
- **Tests.** Run parser tests with `./gradlew testDebugUnitTest`. On a fresh emulator, run `./gradlew connectedDebugAndroidTest` to exercise real sample OCR, validation, local storage, filtering, editing, and deletion. GitHub Actions disables mobile data and Wi-Fi for the emulator test.
