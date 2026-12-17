# VoltGuard · Phase 1 design

## Feasibility and boundaries

Target Android 11+ for a single native BiometricPrompt implementation with device credential fallback. Use a visible, user-started [special-use foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use) for the ongoing guard session. Its purpose requires declaration and Play review. An ongoing notification returns to the app. No background activity launch or lock bypass. A foreground service improves survival but does not guarantee uninterrupted execution or bounded broadcast latency. A killed process loses the session. Never restore a green indicator from disk.

Observe [BatteryManager.EXTRA_PLUGGED](https://developer.android.com/reference/android/os/BatteryManager#EXTRA_PLUGGED) and explicit power edges. This covers any OS-reported supply regardless of current or charge limit. Grid failure and removal are indistinguishable. Rapid reconnects can be missed if Android coalesces all loss signals. Use looping alarm audio with a [preferred speaker](https://developer.android.com/reference/android/media/AudioRouting), subject to system routing, DND, volume and call policy.

iOS feasibility is limited. [Battery state](https://developer.apple.com/documentation/uikit/uidevice/batterystate) has coarse charging/full/unplugged semantics. [Background suspension](https://developer.apple.com/documentation/uikit/preparing-your-ui-to-run-in-the-background) precludes relying on arbitrary unplug callbacks. [AlarmKit](https://developer.apple.com/documentation/alarmkit) schedules alerts and timers, without an unplug trigger. Background audio cannot justify keeping an idle listener alive. Investigate [External Accessory](https://developer.apple.com/documentation/externalaccessory) with a compatible MFi partner or an appropriate BLE design and measure locked wakeup and alarm delivery before proposing a port.

## Flow and state model

Connect → check battery and test sound → tap Arm → resolve any missing prerequisites → optional delay → lock phone. Open from launcher or notification and authenticate to disarm. Use only system authentication, leaving all secrets with Android. No separate PIN database.

```mermaid
stateDiagram-v2
    Disconnected --> Ready: powered
    Ready --> Disconnected: unplug
    Ready --> Arming: tap and start service
    Arming --> Disconnected: power lost
    Arming --> Ready: cancel
    Arming --> Protected: delay elapsed and checks pass
    Protected --> Alarm: power lost
    Alarm --> Alarm: reconnect or auth fails
    Protected --> Protected: auth fails
    Protected --> Ready: authenticated
    Alarm --> Ready: authenticated while powered
    Alarm --> Disconnected: authenticated on battery
    Arming --> Unavailable: failed preflight or startup
    Protected --> Unavailable: monitoring interrupted
    Unavailable --> Ready: recover while powered
    Unavailable --> Disconnected: recover on battery
```

## Project layout and ownership

- Root Gradle project, app/src/main/AndroidManifest.xml and res for platform configuration and identity.
- app/src/main/java/dev/voltguard/ contains a pure state machine, replaceable connection source, service-owned monitoring and alarm controller, device checks, local preferences, and a single Compose activity observing in-process state. Serialize events on the main thread. Prepare audio before reporting protection. Fail visibly if startup fails.
- app/src/test and app/src/androidTest cover logic and Android integration. Manual matrix covers physical risks.

## Permissions

MODIFY_AUDIO_SETTINGS enables [alarm stream adjustment](https://developer.android.com/reference/android/media/AudioManager#setStreamVolume(int,%20int,%20int)). The service saves the pre-arm level in memory, verifies maximum before activation and reapplies it on settings notifications and unplug. A non-waking Handler checks every 3 seconds while protected and every 500 ms while sounding. Checks may be delayed. Normal teardown restores the saved level. Android policy may reject a change, and abrupt termination can prevent restoration. Other streams are left alone. A consumer app cannot veto shutdown. Global actions restrictions belong to [managed dedicated devices](https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode).

FOREGROUND_SERVICE and FOREGROUND_SERVICE_SPECIAL_USE keep user-requested monitoring visible. POST_NOTIFICATIONS on Android 13+ is an app prerequisite for visibility. USE_BIOMETRIC enables the system prompt. VIBRATE drives alarm feedback. Optional CAMERA grants torch access only when requested. WAKE_LOCK supports active alarm playback only. No network, boot, file, tracking, full-screen intent or DND override access.

## Visual system

Near-black #090D10 canvas, graphite raised panels, white headings, cool muted supporting text. Mint #60F6BE for ready actions and active rings, amber #FFC16B for caution, coral #FF525E for a latched alarm. Rounded cards, 24 dp gutters, 48 dp minimum touch areas, 30 sp state headings, 16 sp controls. Shield with changing center glyph and slow rings, redundant text and color cues. Keep settings separate and freeze session settings while armed.

## Phase 2 boundary

Introduce an AccessoryConnectionMonitor implementing the same source contract. Report independent power and presence (unknown, present, absent, communication fault). Change the policy to latch on confirmed removal, retain monitoring on attached power loss, and surface faults without claiming protection. Validate USB host/accessory role conflicts, simultaneous PD passthrough, low-power identity during grid loss, isolation, heat, spoof resistance and vendor compatibility. BLE alone proves proximity, insufficient to establish attachment. Bench test brownouts vs unplug before enabling any physical mode.
