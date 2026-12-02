# android-app-blocker

The phone works normally when a "key" is in the USB-C port. The key is any plug that makes the phone the USB host, for example a bare USB-C OTG adapter. When the key is not in the port, the phone becomes a "dumb phone":

- The app suspends all apps that are not on the allowlist. A suspended app does not open, does not show notifications and does not show in the recent-apps screen.
- A minimal launcher replaces the normal launcher.

The allowlist is resolved on the device: the default phone app, contacts, the default SMS app, the clock, the camera, maps, and Settings. If you did not select a default app for a function, only the preinstalled apps for it are allowed. Sleep as Android (`com.urbandroid.sleep`) is also allowed. Launchers, keyboards and this app are never suspended.

Some apps are allowed but are not on the home screen of dumb mode. You use them from Quick Settings, from notifications, or they work in the background. A suspended app cannot do this: for example, its Quick Settings tile does nothing. These apps are Google Wallet, Digital Wellbeing (Bedtime mode and its dark theme), Personal Safety, WireGuard and Amnezia VPN. The list is `Apps.hiddenPackages`.

The app uses the Device Owner API. It does not need root.

## Development environment

All tools come from the Nix flake: JDK 17, Gradle, the Android SDK, `adb` and the emulator.

```sh
nix develop
gradle testDebugUnitTest      # unit tests of the pure logic (Policy)
gradle assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
```

## Test on the emulator

A new emulator has no accounts, so the device owner command works immediately.

```sh
nix develop
export ANDROID_AVD_HOME=$PWD/.avd
echo no | avdmanager create avd -n blocker -k "system-images;android-35;google_apis;x86_64" -d pixel_6
emulator -avd blocker &        # add -no-window for a headless emulator
adb wait-for-device
gradle installDebug
adb shell dpm set-device-owner dev.volhovm.appblocker/.AdminReceiver
```

The emulator has no USB-C port, so the phone goes to dumb mode at once. Debug builds have a receiver that replaces the USB check:

```sh
R=dev.volhovm.appblocker/.DebugReceiver
adb shell am broadcast -n $R --es key present   # full mode
adb shell am broadcast -n $R --es key absent    # dumb mode
adb shell am broadcast -n $R --es key real      # use the real USB state
adb shell am broadcast -n $R --es cmd release   # undo all changes and remove the device owner
adb shell am broadcast -n $R --es cmd status    # log USB devices, the allowlist and the apps that dumb mode suspends. No changes.
adb logcat -s AppBlocker
```

Only `adb shell` can send to this receiver: it needs the `DUMP` permission.

## Install on the phone

1. Enable USB debugging on the phone.
2. Sync your data and make a backup.
3. Do a force stop on messenger apps. These apps can add their account again automatically.
4. Remove all accounts in Settings → Passwords & accounts. Remove all extra users, work profiles and the Private Space.
5. Run these commands:
   ```sh
   nix develop
   gradle installDebug
   adb shell dpm set-device-owner dev.volhovm.appblocker/.AdminReceiver
   ```
6. Add the accounts again.

Android accepts the device owner command only if the phone has no accounts and only one user.

Some apps add their account again at once when you remove it. On the Fairphone 5, WhatsApp, Airbnb and imo did this. This method worked on Android 15:

```sh
adb shell dumpsys account | grep 'Account {'        # find the account types that remain
adb shell pm disable-user --user 0 com.whatsapp      # for each app that owns a remaining account. The app data stays.
# Restart the phone. After the restart, Android does not count the accounts of disabled apps.
adb shell dpm set-device-owner dev.volhovm.appblocker/.AdminReceiver
adb shell pm enable --user 0 com.whatsapp
```

To start in full mode, send `--es key present` to the debug receiver before the device owner command. Send `--es key real` when you are ready to test with the key.

## Remove the app

Use the `release` command above. Then uninstall the app with `adb uninstall dev.volhovm.appblocker`.

The manifest has `android:testOnly="true"`. Thus, `adb shell dpm remove-active-admin dev.volhovm.appblocker/.AdminReceiver` also works. Use it if the debug receiver is not available. That command does not unsuspend the apps.

## Event log

The app writes each event and each mode decision to a file on the phone. The file keeps about 1 MB, so it keeps the events of the last days. Logcat often loses them after a few hours. Read the file after a failed switch:

```sh
adb shell run-as dev.volhovm.appblocker cat files/events.log.1 files/events.log
```

The first part (`events.log.1`) does not exist until the log is 512 KB. Each sync line shows the event, the USB host state, the USB devices that Android reports, and the mode that the app selected. Use these lines to find the cause of a failed switch:

| Log after you put in the key | Cause |
|---|---|
| No line | The service did not run. The next `Process start` line shows why the previous process stopped. |
| No `Sync (USB_STATE): USB host true` line | The USB-C port did not detect the key. This is a contact or hardware problem. |
| `Sync (...): ..., key override false` | A debug key override is set. Send `--es key real`. |
| `Crash in thread ...` | The app crashed. The line has the stack trace. |

## How it works

| File | Function |
|---|---|
| `Policy.kt` | Pure decisions: which apps to suspend, which launcher is the full launcher |
| `UsbHost.kt` | The key check: is the phone the USB host |
| `ModeController.kt` | Applies the mode: suspends apps, sets the launcher, opens the home screen |
| `KeyMonitorService.kt` | Foreground service. It receives USB state, screen-on, unlock and new-app events. |
| `EventLog.kt` | Writes the event log to logcat and to `files/events.log` |
| `App.kt` | Logs each process start, the exit reason of the previous process, and crashes |
| `MinimalLauncherActivity.kt` | The home screen in dumb mode |
| `Apps.kt` | Package manager queries and the allowlist |
| `BootReceiver.kt` | Starts the service after a reboot and after an update |
| `src/debug/.../DebugReceiver.kt` | Debug commands |

The key check reads the hidden sticky broadcast `android.hardware.usb.action.USB_STATE` and its extra `host_connected`. Android has no public API for the USB role. The extra is true for any plug that makes the phone the USB host: an OTG adapter, a hub, a flash drive, a keyboard. A charger or a computer does not make the phone the host. The adapter has no identity, so the check is not a security boundary. Android sends the broadcast about 1 second after you put in the key or remove it.

When the key goes out, the app does these steps in this order: suspend the apps, set the minimal launcher, open the home screen. The launcher is set with `addPersistentPreferredActivity()`, so Settings cannot change it.
