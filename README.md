# SleepSwitch

SleepSwitch is a Quick Settings reminder tile. It checks in at the selected interval and gives a 30-second response window. Tapping **I'm using it** starts the next interval. If there is no response, the app attempts to lock the screen when device-admin access is enabled, then requests Bluetooth shutdown. When Bluetooth is off, reminders pause and resume after Bluetooth is turned on again.

## Android Bluetooth restriction

This app targets API 32 so it can continue to request Bluetooth shutdown on Android 13 and later. Apps targeting API 33 or later are blocked from calling `BluetoothAdapter.disable()` unless they are system, device-owner, or profile-owner apps. SleepSwitch checks the adapter state and reports whether Android accepted and completed the shutdown; device policy may still prevent it. Lock-screen control is optional and requires the user to enable SleepSwitch as a device administrator. Locking the screen does not guarantee that media playback stops.

## Requirements

- Add the SleepSwitch tile to Quick Settings.
- Grant Nearby devices permission on Android 12+.
- Allow notifications on Android 13+.
- Allow Alarms & reminders access where the device requires it for exact timing.

The app uses alarms and notifications only. It does not inspect screen contents, track touches, or run a continuous foreground service.

## Build

Use JDK 17, Gradle 8.13, and Android SDK 35:

```powershell
.\gradlew.bat assembleDebug
```
