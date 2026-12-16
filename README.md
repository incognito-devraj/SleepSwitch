# SleepSwitch

Phase 1 foundation for a lightweight Android inactivity utility. It preserves the tested Bluetooth shutdown path from the sibling `BluetoothTest` project: an exact `AlarmManager` alarm invokes `BluetoothAdapter.disable()` in a `BroadcastReceiver`, waits for the actual state transition, and logs failures.

## Current status

- Implemented: native Kotlin project, target SDK 32, home screen, duration selection, manual Bluetooth shutdown, exact alarm scheduling/cancellation, persisted timer state, boot receiver, reboot countdown recovery.
- Device-unverified: Bluetooth behavior on a physical device, reboot delivery, manufacturer background restrictions.
- Not yet implemented: AccessibilityService inactivity detection, Device Admin lock, foreground notification, floating overlay, settings screen, release signing.

## Build

Open in Android Studio or run `gradle assembleDebug` using an Android SDK. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

On Android 12+, grant Nearby devices and Alarms & reminders when requested. Bluetooth shutdown is intentionally not reported as successful unless the receiver observes the OFF state.
