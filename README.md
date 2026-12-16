# SleepSwitch

SleepSwitch is a lightweight reminder utility controlled from an Android Quick Settings tile. It does not inspect screen contents, track touches, or run a continuous monitoring service.

## Behavior

- Enable from the SleepSwitch Quick Settings tile or the app.
- Default interval is 15 minutes; selectable intervals are 2, 5, 10, 15, 20, 30, 45, and 60 minutes.
- A notification asks “Still using your phone?” and provides an “I'm using it” action.
- Tapping the action restarts the interval. No response during the 30-second grace period triggers a best-effort Bluetooth shutdown request.
- A result notification states whether Bluetooth was confirmed off or Android rejected/failed the request. Android's normal screen timeout locks the phone.
- The reminder and grace alarms use exact alarms for timing. On Android versions that require it, the user must grant Alarms & reminders access.
- The tile must be added to Quick Settings by the user. Reminder notifications and Nearby devices access must be granted for the relevant features.
- The enabled cycle is restored after reboot; pending timers are replaced using stable alarm identities.

## Bluetooth limitation

SleepSwitch targets API 32. Android documents that apps targeting API 33 or newer cannot toggle the local Bluetooth adapter with `BluetoothAdapter.disable()`; apps targeting API 32 or lower can still call it with the required Bluetooth permission, but Android/device policy may reject the request. SleepSwitch checks the return value and then checks the adapter state. It never reports Bluetooth off unless the adapter reaches `STATE_OFF`. See the [BluetoothAdapter API](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter).

## Permissions

- `POST_NOTIFICATIONS` on Android 13+ to display the prompt and result.
- `BLUETOOTH_CONNECT` on Android 12+ to query/control the adapter; legacy Bluetooth permissions are capped at Android 11.
- `SCHEDULE_EXACT_ALARM` for the 15-minute alarm and 30-second response window where Android requires special access.
- `RECEIVE_BOOT_COMPLETED` to restore an enabled reminder cycle.

No Accessibility, Device Admin, overlay, Usage Access, or foreground-service permission/service is included.

## Build

Use JDK 17, Gradle 8.13 wrapper, Android Gradle Plugin 8.13.1, Kotlin Gradle Plugin 2.3.10, and Android SDK platform 35:

```powershell
.\gradlew.bat assembleDebug
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`.
