# MO.EL NET

A lightweight Android network monitor and traffic dashboard for Android 6.0 (API 23) and newer.

## First version
- Device-wide received, sent, and combined traffic counters (since boot).
- Live download and upload speed.
- Today's per-UID usage summary through Android NetworkStatsManager, after the user grants Usage Access.
- Optional floating speed chip showing download and upload simultaneously.
- Dark interface with red accents.

## Android limitations
- Android does not let ordinary apps rewrite the system status bar clock. The optional speed chip is a separate overlay and requires the user's explicit "Display over other apps" permission.
- Per-app network history depends on Android's NetworkStatsManager and the special Usage Access permission. Results may vary by Android release, network type, carrier, and device vendor.
- Device-wide TrafficStats counters are cumulative since boot and can be unavailable on some devices.
- The app does not require root access.

## Build
Run `gradle assembleDebug` with JDK 17 and Android SDK installed. The APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
