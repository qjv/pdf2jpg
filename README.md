# PDF to JPG

A small Android app for Android 10 and later. It uses Android’s built-in PDF renderer and JPEG encoder, with no third-party runtime dependencies or Internet permission.

- Share a PDF from another app to **PDF to JPG**. Conversion starts automatically. You can also use **Open with** or **Choose PDF**.
- Find one JPG per PDF directly in **My Files → Internal storage → Pictures → PDF to JPG**. Pages are stacked vertically in reading order.
- Pages share a white background and are rendered at up to 180 dpi. The app scales long PDFs down to keep the JPG within 3,200 × 16,000 pixels and 12 megapixels. JPEG quality is 90.
- Keep the app open until export finishes. Unlock password-protected PDFs before converting.

## Build an APK

Open this directory in Android Studio, use JDK 17 and Android SDK 35, then use **Build → Generate App Bundles or APKs → Generate APKs**. With Gradle 8.11.1 installed, the command-line equivalent is `gradle assembleDebug`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For a build in GitHub Actions, put the project files at the root of a repository. A push to `main` starts the build automatically. You can also select **Run workflow** under **Actions → Build Android APK**. Download **PDF-to-JPG-APK** from the completed run.

Apache License 2.0.
