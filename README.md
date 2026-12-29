# NCC — Nothing Control Center (v0.3.1 Android project)

Native Android implementation using Kotlin and Jetpack Compose. NCC is an independent project inspired by Nothing OS visual language; it is not an official Nothing product and does not replace Android SystemUI.

## Included

- First-run permission checklist with live active indicators for Overlay, Usage Access, Accessibility, Notification Access, Modify System Settings, and DND access.

- Dark/light appearance, accent color, tile geometry and tile color customization.
- Control Center screen with configurable 2–4 column tile layout.
- Tile editor: add/remove tiles, long-press reorder, wide/compact sizing, label visibility and reset layout.
- Local Preferences DataStore persistence.
- Notification Center backed by Android `NotificationListenerService`, only after the user explicitly grants Notification Access.
- Brightness and volume controls / Android settings integrations as supported by the device.
- Flashlight via `CameraManager`.
- **Global split-edge gesture prototype:** a user-started foreground service installs a narrow left edge swipe zone for Notification Center and a right edge swipe zone for Control Center.
- **Banking Safe Mode (best effort, fail closed):** requires Usage Access and a user-maintained list of sensitive app package IDs. Gesture zones are removed when a listed app is foreground, when foreground state is missing/stale, when Usage Access is absent, or when the NCC app itself is foreground. A manual pause switch is also provided.
- GitHub Actions workflow builds a debug APK and uploads it as an artifact.

## Enable split-edge gestures

1. Install and open NCC.
2. Open **Settings → Split edge gestures**.
3. Complete the first-run **Setup** checklist: grant **Display over other apps**, **Usage Access**, and enable **NCC Accessibility** in Android Settings. The checklist displays a green check and “Aktif” after each setting is detected.
4. Add the exact package IDs of the banking apps you want protected. NCC does not automatically discover every bank app; the list is user-maintained.
5. Add sensitive app package IDs, then tap **Start gestures**. The button stays disabled until overlay, Usage Access, Accessibility, and at least one protected package are configured. A persistent foreground-service notification is shown while the gesture service is running.
6. Right edge swipe-down opens the NCC Control Center; left edge swipe-down opens the NCC Notification Center.
7. Use **Manual pause** or **Stop** before sensitive transactions if you want the overlay service fully suppressed.

## Important limitations and safety

- Android does not provide ordinary third-party apps with a guaranteed real-time foreground-app detection API. NCC reads Usage Access events approximately every 650 ms. Detection may lag, be unavailable, or behave differently on some OEM builds. A short transition window can exist before a banking app is recognized. This is **not guaranteed banking protection**.
- NCC fails closed if Usage Access is missing, no sensitive package has been configured, or the latest foreground event is unknown/stale. This means edge gestures may remain unavailable until Android supplies a usable event.
- The edge gesture windows are touchable overlays, 24 dp wide and 150 dp tall near the top corners. They can intercept touches in those narrow strips while enabled. OEM SystemUI gestures may take precedence or conflict. If gestures behave unexpectedly, stop the service.
- For financial transactions, the safest option is to stop NCC gestures and use the phone's native SystemUI. Do not rely on NCC Safe Mode as the sole protection.
- The service uses `SYSTEM_ALERT_WINDOW`, Usage Access, Accessibility and a foreground service. These are sensitive special accesses and must be explicitly enabled by the user. NCC Accessibility listens only to window-state-change events and package names; it sets `canRetrieveWindowContent=false`, does not inspect UI nodes, capture the screen, or automate input. NCC does not request SMS or contacts access.
- The middle-of-home-screen swipe gesture is not included: ordinary apps cannot reliably intercept launcher gestures across all launchers. It requires launcher-specific integration or making NCC a launcher.
- Several system toggles are routed to Android settings because modern Android restricts direct third-party control of Wi-Fi, mobile data, airplane mode and other protected settings.
- Notification Access can expose notification content to NCC. Enable it only if you want notifications displayed in NCC. No ad or analytics SDK is included.

## Build with GitHub Actions

1. Create a GitHub repository.
2. Upload the contents of this folder to the repository root, including `.github/workflows/android.yml`.
3. Push to `main` or `master`, or open **Actions → Build NCC Android APK → Run workflow**.
4. Download the `NCC-debug-apk` artifact from the completed workflow run.

The workflow uses JDK 17, Gradle 8.9, Android SDK 35 and builds a debug APK. The workflow YAML has been normalized to valid root-level indentation in v0.3.1. This source package has not been compiled in the current environment; GitHub Actions is the intended build verification step.

## Local build

- Android Studio with JDK 17.
- Android SDK Platform 35.
- Open the project root and run **Build → Build APK(s)**, or run `gradle assembleDebug` with Gradle 8.9 installed.

## Release signing

The workflow creates a debug-signed APK for testing. For a distributable release, configure a private signing key using GitHub Actions Secrets and add a separate release-signing job. Never commit keystore files or passwords.


## v0.5.0 — Nothing-style edge overlay

- The edge gesture service now opens a full-screen `TYPE_APPLICATION_OVERLAY` window directly; it no longer launches `MainActivity` to show the panel.
- Right-edge downward swipe opens the Nothing-inspired Control Center overlay; left-edge downward swipe opens the Notification Center overlay.
- The overlay contains the configured quick tiles, brightness and volume sliders, media card, time/date header, and an Edit shortcut.
- Tapping the dimmed area outside the panel dismisses it. Opening the editor intentionally launches the NCC app.
- Added the `WRITE_SETTINGS` manifest permission declaration so Android can list NCC under Modify system settings; the user must still grant this special access in Android Settings.

### Important limitations

This is an app-level overlay that imitates the Control Center interaction. It does not replace Android SystemUI or gain privileged access to all Quick Settings APIs. Several tiles route to Android settings because modern Android restricts third-party apps from directly toggling certain radios. The notification panel currently provides a notification-access setup surface; it is not a complete clone of the native notification shade.

Build with GitHub Actions (`assembleDebug`). This environment did not have Gradle/Android SDK installed, so a local compile or device test was not performed.
