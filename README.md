# VoltGuard

Offline native Android charger alarm for Android 11 and later. This is a development build. Validate it on the actual handset before relying on it. A thief can turn a phone off, change audio settings or terminate the service. This app cannot prevent theft.

[Architecture, state chart and platform review](DESIGN.md) · [Physical test matrix](DEVICE-TESTS.md)

## Build and install

Use JDK 17, Android SDK Platform 35, Build Tools 35.0.0 and Platform Tools. Set JAVA_HOME and ANDROID_HOME or open the root folder in Android Studio and let it configure the SDK. Gradle 8.11.1 is pinned in the wrapper. The first build needs access to Google Maven, Maven Central and Gradle downloads. The installed app operates offline.

On Windows PowerShell run

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
adb devices
adb install -r app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:connectedDebugAndroidTest
```

Use ./gradlew on macOS or Linux. Installation and connected tests require an authorized USB debugging device or emulator. Disconnect USB debugging and use a wall charger for power tests. For wireless debugging, verify the phone is actually running on battery when unplugged. The debug APK uses a development key. For distribution generate a signed release using a private signing key, review current target SDK rules and declare the special-use foreground service for Play review.

## First use

1. Set a secure Android screen lock. Choose an arming delay and sound. Enable flashlight only if comfortable with intermittent light. It requires camera access and can be unavailable when locked, in the background, during camera use or due to heat.
2. Disconnect headphones and keep the phone away from ears. The three-second preview slider affects only the test, which uses the current alarm level. Arming raises the shared Android alarm stream to maximum, including other alarms. VoltGuard checks it periodically and on unplug, reversing reductions where permitted. Disarming restores the previous level. If the process is killed or the phone shuts down, check the alarm level manually.
3. Plug in, tap Arm Protection and grant notifications if requested. Wait for Protection Active. The optional delay can be cancelled without authentication. Never assume protection while counting down.
4. Lock the phone. If Android reports removal or a power cut, the alarm latches. Reconnecting will not stop it. Unlock, return via the notification or app icon, tap Authenticate to Stop Alarm and complete the system challenge. Use Disarm Protection before an intentional unplug. If power disappears during a disarm prompt, authenticate again for the new alarm state.

## Implementation notes

Kotlin and Compose use an in-process StateFlow. GuardService owns the live power receiver and prepared static PCM AudioTrack. Power monitoring is event-driven. No scheduled alarms, server, boot receiver or stored armed flag. Alarm-only partial wake lock and repeating vibration end on teardown. Android credentials and strong enrolled biometrics remain with the OS. There is no separate application PIN. Private SharedPreferences stores only non-secret switches and levels. No custom key material is required.

A high-visibility screen is shown inside the app. The service does not take over the lock screen. A notification is the return path and swiping it away where permitted does not request disarm. Failure to set maximum alarm volume, restrictive DND, missing credentials, active calls and disabled notifications block arming. Android retains control of sound and shutdown. If available, enable your manufacturer's option to require unlocking before power off. Speaker preference is advisory. Neither successful playback initialization nor a green screen measures actual loudness. Process loss, force stop, OS service termination and reboot require manual re-arming.
