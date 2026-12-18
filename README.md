# SleepSwitch

<p align="center">
  <img src="https://github.com/user-attachments/assets/862574a4-bb90-4f0b-9f4c-34d4cb86bb67" alt="SleepSwitch Android utility poster" width="100%">
</p>

**Download:** [SleepSwitch v1.0.0 APK](https://github.com/incognito-devraj/SleepSwitch/releases/download/v1.0.0/SleepSwitch-v1.0.0.apk)

SleepSwitch is a Quick Settings reminder tile. It checks in at the selected interval during scheduled active hours (10:00 PM–7:00 AM by default), or all day if selected, and gives a 30-second response window. Tapping **I'm using it** starts the next interval. If there is no response, optional screen lock may be applied and SleepSwitch opens the available Bluetooth controls. When Bluetooth is off, reminders pause and resume after Bluetooth is turned on again.

## Android Bluetooth restriction

SleepSwitch follows current Android permission behavior. On Android 13 and later, Android requires users to turn Bluetooth off through system controls. Lock-screen control is optional and requires the user to enable SleepSwitch as a device administrator. Locking the screen does not guarantee that media playback stops.

## Requirements

- Add the SleepSwitch tile to Quick Settings.
- Grant Nearby devices permission on Android 12+.
- Allow notifications on Android 13+.
- Allow Alarms & reminders access where the device requires it for exact timing.

The app uses alarms and notifications only. It does not inspect screen contents, track touches, or run a continuous foreground service.

## Permissions and security

SleepSwitch has no internet permission and stores only its timer settings locally. Android's app sandbox isolates its data from other apps, and app data backup is disabled.

The Android permissions are limited to the features shown above: Bluetooth/Nearby devices to check Bluetooth state; exact alarms to schedule reminders; notifications and full-screen alerts to show check-ins; display-over-other-apps for the optional prompt; and boot completion to restore an active timer after restart. No contacts, photos, location, microphone, accessibility, or storage permissions are requested.

Device administrator access is separate and optional. The device-admin policy declares only `force-lock`. When enabled, SleepSwitch uses that policy only after the response window expires. It cannot erase data, set a lock-screen password, install apps, or become device owner. Users can disable it in Android Settings under Security or Device admin apps. Android controls permission grants and whether system actions are available. The app never powers off the phone.

## Build

Use JDK 17, Gradle 8.13, and Android SDK 35:

```powershell
.\gradlew.bat assembleDebug
```
