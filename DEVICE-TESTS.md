# Physical verification · all rows pending

Record phone, Android build, battery policy, app version, power source, audio route, alarm volume and DND. For each row record pass/fail, observed latency and speaker audibility. Repeat on a stock Android device and a vendor with aggressive background restrictions. Test in a controlled space at a safe distance. Use a second device to record elapsed time from unplug to sound. No latency or reliability measurement has been made here.

| Check | Expected app behavior | Android capability and limit |
|---|---|---|
| No power, then AC/USB/fast/slow/wireless | Arm disabled until power is reported | Battery sticky broadcast reports source, not connector or watts |
| Full battery, 80% limit, thermal pause, optimized charging | Stay armed through current changes, alarm on actual loss | Depends on vendor keeping plugged flag set |
| Disconnect during 3/5/10 s delay | Cancel, no siren, reconnect requires a fresh tap | Event delivery may straddle the deadline |
| Unplug immediately after active, including delay off | Alarm on first delivered loss | Receiver registered before green state, OEM latency varies |
| Reconnect instantly, bounce repeatedly | One latched siren continues after reconnection | Explicit unplug edge retained when delivered, coalesced events may hide very short losses |
| Switch off wall supply with cable attached | Alarm after output falls | Supply failure is indistinguishable from removal |
| Lock screen and wait 30 minutes, unplug | Sound while locked, unlock and authenticate to stop | Foreground receiver can run while locked, no automatic activity launch guarantee |
| Home screen, another app, swipe notification | Remain armed, unplug triggers alarm | Notification dismissal does not stop service, system Stop does |
| Remove recent task | Unplug should still trigger on standard Android | Service independent of task, some vendors kill both |
| Battery saver and restricted app battery policy | Test after extended idle, verify visible monitoring | Background restrictions may delay delivery or kill service |
| Silent mode and media volume zero | Sound via nonzero alarm stream | Vendor policy can suppress or attenuate sound |
| Alarm at 0, midrange and max | Preview and cancelled countdown leave original level intact. Arm raises to max or fails visibly. Disarm restores original | Fixed volume or restrictive device policy may prevent changes |
| Lower alarm via Sound settings while protected, during siren, after reconnect and after failed auth | Expect maximum to be reapplied. Verify media and call levels are unchanged. Disarm and verify normal control resumes | Brief reductions possible. Android may delay or deny writes |
| DND before and during session | Block restrictive DND at arm, remain latched on later loss | Priority-only blocked conservatively. Policy changes after arm can silence output |
| Open power menu from lock screen | Normal OS controls remain available. Check for vendor unlock requirement | Shutdown ends monitoring and may leave alarm level at max |
| Incoming and answered call | Alarm state latches. Check sound during and after call | Calls can take audio priority or change routing |
| Bluetooth headset and wired headset separately, connect before and after arming with headsets unworn and away from ears | Prefer handset speaker. Test both actual unplug and preview | Android may ignore preferred device. Treat headset-only output as a failed handset test |
| Wrong fingerprint, wrong credential, cancel and retry | Alarm and protection persist until system success | System controls lockout, biometric strength and fallback |
| Start disarm then unplug during prompt | Alarm requires fresh authentication | Callback is bound to service and expected phase |
| Kill process, force stop, Android active apps Stop | Protection ends, reopening shows inactive | No restart guarantee or recovery of missed events |
| Reboot phone | No automatic rearm | No boot component, verify user restarts session |
| Deny notifications or revoke permissions mid-session | Block arming on missing prerequisites, recheck on return | Revocation can kill process or hide alerts. Verify manually and rearm |
| Flash and vibration on/off, camera busy, screen locked | Test sound and optional outputs, confirm teardown | Camera restrictions and vibration policy can block feedback independently |
| Test button, rotate and leave settings | Three-second maximum preview, no protected state | Verify audio, vibration, torch and wake lock stop |
| Airplane mode and no SIM | All local operations work | No internet or account dependency |

Before release repeat long sessions, measure idle drain, inspect service and wake-lock teardown, test large fonts and TalkBack, and reject any device configuration showing false protection or missed alerts.
