# Experimental HOME compatibility (draft, not released)
On some OEM Android TVs the selected HOME role and actual remote-key route differ. See [AOSP Android 11 package shell](https://android.googlesource.com/platform/frameworks/base/+/android11-release/services/core/java/com/android/server/pm/PackageManagerShellCommand.java), [reported Xiaomi MOSR1 behavior](https://github.com/Gathin23/cleanyourtv/blob/main/docs/devices/xiaomi-mitv-mosr1.md), and [Android accessibility service configuration](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo).
 
This branch prototypes the already-selected-RFTV case only. The optional helper is not a new HOME grant; the viewer chooses an actual separate system HOME component and independently enables the Android service. It subscribes to window state changes from that package only and matches the exact activity class, never reads window content, never filters keys, never changes packages or launches at startup. When another app becomes default, redirects stop. Shared TV viewers and setup/settings/fallback homes are excluded. Frequent redirection stops the helper. No brand-specific fallback or automatic permission grants.
 
Acceptance gates before release:
- normal Home with helper off, fresh install and upgrade; no permission prompts until the viewer chooses the option;
- exact stock activity event opens RFTV, other activities in the same package cannot; no redirection when Android changed default or selected candidacy vanished;
- disable inside RFTV and Android settings; reboot, wake, app launches, long-volume press, HDMI, live TV, settings, stock rollback;
- confirm actual physical Home on both Xiaomi hermano/3796 and TCL BeyondTV4/AR04, including cases with a distinct physical-key route. A missing event or shared stock/tuner component is unsupported, not a reason to indiscriminately redirect or disable.
- If Android's actual default is not RFTV, the normal system chooser remains the first path. A separate verified local-ADB assignment may be considered with readback and explicit restore; no broad package changes.
