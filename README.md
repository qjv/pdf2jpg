# PDF to JPG

A small Android app for Android 10 and later. It uses Android’s built-in PDF renderer and JPEG encoder, with no third-party runtime dependencies or Internet permission.

- Share a PDF from another app to **PDF to JPG**. Conversion starts automatically. You can also use **Open with** or **Choose PDF**.
- Find the numbered JPGs in **My Files → Internal storage → Pictures → PDF to JPG**. Each conversion gets its own folder named after the source PDF.
- Each page is rendered to a white background at up to 180 dpi, with a 3,200-pixel cap on its longest edge. JPEG quality is 90. Only one page bitmap is held at a time.
- Keep the app open until export finishes. If a page fails, the app reports the error and keeps the pages already saved. Unlock password-protected PDFs before converting.

## Build an APK

Open this directory in Android Studio, use JDK 17 and Android SDK 35, then use **Build → Generate App Bundles or APKs → Generate APKs**. With Gradle 8.11.1 installed, the command-line equivalent is `gradle assembleDebug`. The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

For a build in GitHub Actions, put the project files at the root of a repository. A push to `main` starts the build automatically. You can also select **Run workflow** under **Actions → Build Android APK**. Download **PDF-to-JPG-APK** from the completed run.

Apache License 2.0.
