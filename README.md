# SleepSwitch

<p align="center">
  <img src="https://github.com/user-attachments/assets/862574a4-bb90-4f0b-9f4c-34d4cb86bb67" alt="SleepSwitch Android utility poster" width="100%">
</p>

**Download:** [SleepSwitch v1.1.0 APK](https://github.com/incognito-devraj/SleepSwitch/releases/download/v1.1.0-corrected/SleepSwitch-v1.1.0.apk)

### What's new in v1.1.0

- Setup now starts when you first turn reminders on. Notification access is requested as soon as the app opens on Android 13+.
- Required Android access is guided one step at a time. Optional pop-up access can be skipped, and Redmi/POCO background guidance appears only on Xiaomi-family phones.
- Settings are grouped into operating mode, reminder cycle, schedule, and access, with clearer permission status.
- Improved timer generation checks and reminder handling to avoid stale alarms and duplicate prompt/notification display.
- Unlocked reminders appear above the current app without opening a SleepSwitch activity or adding a SleepSwitch task to Recents. Locked reminders use a notification, and blocked overlays fall back to a notification.

See the [full v1.1.0 release notes](release-notes/v1.1.0.md).

GitHub marked the original v1.1.0 release immutable after publication, so its APK could not be replaced in place. The corrected release keeps the app at version 1.1.0 and uses a corrected release tag so Android can install it over the earlier build.

## I kept waking up to the same reel

I used to suddenly fall asleep while watching reels. When I woke up, my phone and earphones were still playing the same reel on repeat. It felt like reel number 10,001.

I wanted a small, simple way to notice I was done for the night—without tracking what I watched or monitoring my taps. So I built SleepSwitch. I made it for my own routine, and now relatives and friends use it too.

## A simple nighttime check-in

SleepSwitch is an Android Quick Settings tile. Choose how often it checks in and when it should be active. At the scheduled time, it gives you 30 seconds to tap **I'm using it** and start the next interval. The default schedule is 10:00 PM–7:00 AM; you can also choose all-day reminders.

If you miss a check-in, SleepSwitch requests Bluetooth shutdown where Android permits it. If Android or the device rejects the request, SleepSwitch opens Bluetooth controls. Locking the screen does not guarantee that media playback stops.

## Android Bluetooth restriction

This release targets SDK 32 to retain the Bluetooth shutdown behavior available to apps targeting Android 12L or lower. Android 13+ blocks the shutdown API for apps targeting SDK 33 or higher, and device or OS policy may still reject a shutdown request. When shutdown is unavailable, SleepSwitch opens Bluetooth controls and reports the result. Lock-screen control is optional and requires the user to enable SleepSwitch as a device administrator. Locking the screen does not guarantee that media playback stops.

## Requirements

- Add the SleepSwitch tile to Quick Settings.
- The first time reminders are started, SleepSwitch guides you through the Android access needed on your device, one step at a time.
- Redmi/POCO phones may need extra Xiaomi background settings for more reliable alarms. Other phones do not see these Xiaomi-specific steps.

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
