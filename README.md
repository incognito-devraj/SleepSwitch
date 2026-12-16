# SleepSwitch

SleepSwitch starts a configurable inactivity countdown. When Android Accessibility events indicate activity, the countdown starts over. If the timer expires, the app can request Bluetooth shutdown and optionally lock the device.

## Build

- JDK 17
- Gradle 8.13 (use the checked-in `gradlew` wrapper)
- Android Gradle Plugin 8.13.1
- Kotlin Gradle Plugin 2.3.10
- Android SDK platform 35

```powershell
.\gradlew.bat assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.

The release build type is configured but is unsigned. Configure a private signing key outside source control before distributing a release APK. Never put signing credentials in the repository.

## First run

1. Install the debug APK and open SleepSwitch.
2. Grant Nearby devices access when enabling Bluetooth control on Android 12+.
3. Allow exact alarms in **Alarms & reminders** if Android requests it.
4. Enable **SleepSwitch inactivity monitoring** in Android Accessibility settings. This is required for cross-app activity resets; Android requires the user to enable the service manually.
5. Grant notification permission on Android 13+ to see the persistent countdown notification. Android may still expose foreground-service status in system UI when drawer notifications are denied.
6. Optionally enable **Lock device automatically** and confirm Device Admin activation.
7. Optionally enable the floating timer and grant **Display over other apps** permission.
8. If the phone restricts background activity, review its battery/background settings. SleepSwitch opens Android's battery-optimization page but does not silently exempt itself.

SleepSwitch does not read accessibility window text or store event contents. It observes click, scroll, text-change, focus and window-transition event types outside its own package. Android does not deliver a reliable event for every touch, hardware key, gesture, lock-screen action or system interaction. Some window transitions can also be generated without direct user input. The timer is therefore an estimate of inactivity, not a guaranteed device-wide input sensor.

## Features

- Presets: 2, 5, 10, 15, 30, 45 and 60 minutes; custom 1–1440 minutes.
- Exact alarm replaced on observed interaction; cancel clears persistent enabled state and the alarm.
- Bluetooth receiver waits for and records the final Bluetooth state; it never records success unless the adapter reaches OFF.
- Optional Device Admin lock, persistent countdown notification, and draggable overlay.
- Boot recovery starts a fresh inactivity interval; app-update recovery preserves the remaining interval.
- Event log stores only the latest 20 timestamped status messages in SharedPreferences.

## Permission behavior

- `BLUETOOTH_CONNECT`: status and Bluetooth control on Android 12+.
- `SCHEDULE_EXACT_ALARM`: reliable scheduled expiry where Android requires special access.
- `RECEIVE_BOOT_COMPLETED`: recovery after reboot and app update.
- `FOREGROUND_SERVICE` / `POST_NOTIFICATIONS`: ongoing countdown notification while notification mode is enabled.
- Accessibility service: user-enabled event monitoring; `canRetrieveWindowContent=false`.
- Device Admin: optional force-lock permission after an explanation and explicit Android confirmation.
- `SYSTEM_ALERT_WINDOW`: optional overlay, requested only when enabled by the user.

The app currently targets SDK 32 to retain the BluetoothTest behavior. It is a sideload/testing build, not a Play-ready release. Google Play submissions from August 31, 2026 must target API 36 or higher, and AccessibilityService use requires a Play declaration and review; the Play policy restricts automation uses and may not approve this app's timer-triggered actions. Review the current [target API requirement](https://support.google.com/googleplay/android-developer/answer/11926878) and [AccessibilityService policy](https://support.google.com/googleplay/android-developer/answer/10964491) before any store release.

## Recovery and device-specific behavior

Boot recovery uses `BOOT_COMPLETED` and creates one replacement alarm using a stable `PendingIntent`; repeated recovery replaces that alarm rather than adding duplicates. If exact-alarm access is revoked, scheduling fails closed and monitoring is disabled. Force-stopping the app from Android settings prevents receivers from running until the user opens it again. Android and device makers may apply additional restrictions.

Vivo/Funtouch OS, Xiaomi/HyperOS, Redmi and POCO behavior has not been tested. ADB could not start in the development environment, so Bluetooth changes, Accessibility delivery, Device Admin locking, overlay drag, process death, reboot recovery and vendor background behavior still require physical-device testing.

## Test checklist

- Grant/revoke Bluetooth permission and exact-alarm access.
- Start and cancel each preset and a custom duration.
- Use a second app and verify observed events reset the countdown; test unobservable system gestures separately.
- Verify Bluetooth reaches OFF before treating shutdown as successful.
- Enable/disable Device Admin and verify lock only when selected.
- Test notification cancel/open actions, notification permission denied/granted, and overlay enabled/denied/dragged.
- Force-stop/process-kill and reboot, then verify recovery without manually opening SleepSwitch (force-stop is expected to suppress recovery until launch).
- Repeat on supported Android versions and Vivo, Xiaomi/HyperOS, Redmi and POCO devices before claiming compatibility.

## Status

Implemented and build-verified: app UI/settings, accessibility event service, timer scheduling/cancellation, boot/update recovery, Bluetooth final-state verification, notification and overlay code, optional Device Admin lock code.

Not verified on physical hardware: actual Bluetooth shutdown under this integrated app, accessibility event coverage, notification policy behavior, screen locking, overlay interaction, reboot delivery, manufacturer background restrictions and release signing.
