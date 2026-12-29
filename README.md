# NCC — Nothing Control Center (v0.6.0)

An independent Android app project using Kotlin and Jetpack Compose. NCC is inspired by the Nothing OS visual language. It is not an official Nothing product and does not replace Android SystemUI.

## v0.6.0 changes

- Reworked the overlay panel instead of opening the app screen for the Control Center surface.
- Right-edge downward swipe opens the Control Center overlay; left-edge downward swipe opens the Notification Center overlay.
- Edge handles span the display height so the gesture can begin at different vertical positions.
- Reworked the overlay layout with a black canvas, large technical clock, white active connectivity surface, charcoal inactive tiles, compact section labels, and a restrained red accent.
- Added dedicated Internet and Bluetooth cards, configurable quick-setting rows, live-read brightness/volume starting values, and a compact media entry strip.
- Tapping outside the panel or dragging it downward dismisses it. The Edit action opens the NCC editor screen.
- Added `WRITE_SETTINGS` permission declaration in the manifest. The user still needs to grant the special access in Android Settings.
- Fixed the edge-service condition where an empty protected-app list prevented the overlay from appearing at all. Unknown foreground state still fails closed; a listed protected app suppresses the edge handles.

## Features retained

- First-run permission checklist for Overlay, Usage Access, Accessibility, Notification Access, Modify System Settings, and DND access.
- Dark/light appearance, accent color, tile geometry and tile color preferences.
- Tile editor with add/remove, long-press reorder, wide/compact sizing, label visibility and reset layout.
- Local Preferences DataStore persistence.
- Notification listener integration after the user explicitly grants Notification Access.
- Brightness and volume controls / Android settings integrations as supported by the device.
- Flashlight action through `CameraManager`.
- User-started foreground service for split-edge gestures.
- Best-effort protected-app suppression using Accessibility package events with Usage Access fallback.

## Enable split-edge gestures

1. Install and open NCC.
2. Open **Settings → Split edge gestures**.
3. Complete the **Setup** checklist: grant **Display over other apps**, **Usage Access**, and enable **NCC Accessibility** in Android Settings.
4. Optionally add package IDs for apps where you want NCC edge handles suppressed.
5. Tap **Start gestures**. A persistent foreground-service notification is shown while the gesture service runs.
6. Swipe downward from the right edge for Control Center or from the left edge for Notification Center.
7. Stop or manually pause the service when you do not want edge handles active.

## Important limitations

- NCC is an app-level overlay. It does not replace Android SystemUI, does not inherit privileged SystemUI permissions, and cannot reproduce every native Quick Settings behavior.
- The Internet and Bluetooth cards open the corresponding Android settings. Several other tiles also route to system settings because Android restricts ordinary third-party apps from directly toggling protected radios and system functions.
- The overlay visual is a Nothing-inspired implementation, not a pixel-perfect extraction of Nothing OS 5.0. The supplied SystemUI APK is a compiled system package; this project does not modify or redistribute its proprietary resources.
- Notification Center currently shows an access/setup surface rather than a complete clone of the native notification shade.
- Foreground-app detection is best effort. Android/OEM scheduling can delay or omit events. Do not treat this feature as guaranteed banking protection; stop NCC gestures before sensitive transactions if needed.
- The Accessibility service listens only to window-state-change events and package names. It does not inspect UI nodes, capture the screen, or automate input.
- Edge handles are touchable overlays along the left and right screen edges and can conflict with OEM navigation gestures. Stop the service if they interfere with normal navigation.

## Build with GitHub Actions

1. Upload the contents of this folder to the root of a GitHub repository.
2. Push to `main` or `master`, or open **Actions → Build NCC Android APK → Run workflow**.
3. Download the `NCC-debug-apk` artifact from the completed workflow run.

The workflow uses JDK 17, Gradle 8.9, Android SDK 35, and builds a debug APK. The current execution environment has no Android SDK/Gradle installation and no network access, so this ZIP has been checked structurally but has **not** been compiled or device-tested here. Run the GitHub Actions build before installing it.

## Local build

- Android Studio with JDK 17.
- Android SDK Platform 35.
- Open the project root and run **Build → Build APK(s)**.
