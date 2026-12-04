# FloatWin

Side-docking floating panel for Android. Opens Facebook, Messenger, YouTube and more
in a panel that floats over any app (e.g. a game) or docks to the left/right edge.

## Build
- Android Studio: open this folder, let Gradle sync, press Run (Android 8.0+).
- No Android Studio: upload this project to a GitHub repo. The included workflow
  (.github/workflows/build.yml) builds the APK and publishes it at
  https://github.com/<user>/<repo>/releases/latest/download/app-debug.apk
  (If the project sits in a sub-folder of the repo, add
  `working-directory: <subfolder>` to the gradle step and prefix the APK path.)

## Use
1. Open FloatWin, allow "Display over other apps", tap Start Floating Window.
2. Open any app. The panel floats on top.
3. Drag the title bar to the screen edge to dock it. Drop it in the middle to float.
4. Buttons: ⇔ cycle float/left/right, − minimize to edge bubble, ✕ close.
   Pills: ‹ back, ⟳ reload, WEB/APP, ◐ opacity, 🎮 game mode (never steals focus).

## Limits
- The panel shows the WEB versions of apps (Android doesn't let an app embed other apps).
- APP mode launches the real app in a freeform window, only on phones that support it.
- Google sign-in is often blocked inside WebViews. File upload/camera/mic don't work in the panel.

## Files
- app/src/main/java/com/example/floatwin/FloatingService.kt  (panel, dock, bubble, WebView)
- app/src/main/java/com/example/floatwin/MainActivity.kt     (launcher screen)
- app/src/main/AndroidManifest.xml
- app/src/main/res/                                           (adaptive app icon)
- app/build.gradle.kts, build.gradle.kts, settings.gradle.kts, gradle.properties
- .github/workflows/build.yml                                 (APK build)
