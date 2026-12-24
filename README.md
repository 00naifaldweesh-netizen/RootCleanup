# Root Cleanup for Meta Quest

**Beta 4 · 1.0.0-beta.4 · Android version code 4**

Root Cleanup is a 2D Kotlin app that runs offline. It checks for specific apps and file paths, explains the findings and lets you request an uninstall through Android. It never conceals root, changes a game, deletes system files or resets a device. It cannot guarantee that a game will accept the headset.

## Start here

**Guided cleanup requires existing root access.** If you already removed your root tools, leave them uninstalled. Use **Scan without root**, or **Scan and compare** if you saved a scan. Never root a headset just to make an unknown result disappear.

On first launch or a change to the terms revision, read the [Beta Terms of Service](BETA-TERMS.md). Check the box and press **Agree and continue**, or decline to exit. This happens before scanning. Accepting the terms never requests root. The app remembers the accepted revision in private storage on this Android profile. **Review beta terms** lets you read them again or withdraw and erase the agreement, saved comparison and in-memory log. This leaves exported logs and external root grants for you to manage separately.

## Install the test APK

**Already have the supplied Beta 2 or Beta 3?** This test APK has the same package and signing certificate. Install it as an update. Beta 4 is still a test build. Its signing key is temporary. Builds signed with other keys cannot update it in place.

**Already have Beta 1?** Uninstall only **Root Cleanup** (`org.questtools.rootcleanup`) from the headset before installing this APK. This build has a different temporary signing key, so an in-place update will fail. Removing the scanner deletes its local app data and does not undo root. Do not remove any other app just to update this one. This beta has no physical headset validation yet.

1. Download **RootCleanup-beta.4.apk**. You can use the same trusted APK installer you used for Beta 1. If using a PC, compare the first command’s output below to the APK entry in **RootCleanup-beta.4-SHA256SUMS.txt**. Stop if they differ.
2. For USB installation, enable developer mode, get [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools), place the APK beside adb.exe and open PowerShell there. Connect a USB data cable. Approve USB debugging only for your trusted PC.
3. Check that one headset shows `device` before running the last two commands. You can also launch the app from Unknown Sources where available.

```powershell
Get-FileHash .\RootCleanup-beta.4.apk -Algorithm SHA256
.\adb.exe devices
.\adb.exe install -r .\RootCleanup-beta.4.apk
.\adb.exe shell am start -n org.questtools.rootcleanup/.MainActivity
```

## Guided cleanup on an already rooted headset

1. Choose **Request root scan** and read the confirmation. Only allow a trusted existing manager. Prefer a one-time grant. If access is refused, missing, malformed or timed out, the guide stays locked. Reviewing the limited scan and Android app settings remains possible.
2. When the current scan verifies UID 0, select **Start guided cleanup**. Select **Save for comparison** before removing apps. You decide whether to save. This keeps one fixed set of results locally until you clear, replace or withdraw it. A scan does not silently replace it.
3. In **Prepare**, open recognized managers as needed. Disable **Root on Boot** where available, follow the removal instructions for your exact tool and version, and revoke saved permissions. Check the preparation box when done. The checkbox records your confirmation. Root Cleanup cannot inspect those switches itself.
4. Select a recognized app for removal, review the package and confirm. Android controls removal. Returning prompts a limited rescan, which does not ask for root again. Finishing the guide, starting a new scan or recreating the activity ends this session. A saved comparison never grants access to cleanup.
5. Save work and logs before restarting. Prefer the headset power menu. **Request restart with root** is a separate, optional action. Confirming asks su for a new UID check and only on a successful root check requests an ordinary Android reboot. Unsaved work may be lost. If blocked, use the power menu. The app never retries automatically, powers off without approval or initiates a reset.
6. After a full restart, reopen the app and use **Scan and compare**. Open **Compare scans** to see earlier and current results. No root access is required for this check. You may clear the snapshot on that page.

### Reading a comparison

The private snapshot contains Android’s boot count when available plus one status per fixed check. It excludes file contents, custom PATH entries, identifiers, log text and dates. An increased Android boot count indicates a later boot. The same count indicates the same boot. A missing or decreasing count leaves the restart unverified. This cannot distinguish a cold power cycle from a normal reboot, or prove which action caused the restart. The comparison covers the time since you saved the scan.

- **Found → Could not check** means the old match could still exist. Access to protected locations can change when root goes away.
- **Found → Not found** means the entry was no longer visible at that check. It cannot prove every part of a tool is gone.
- **Found → Found** on a later boot needs investigation. A component may have stayed or been recreated. The app cannot tell those cases apart.

For example, six findings may mean one root grant, two managers, one su entry and two ksud entries. Removing both apps can still leave four findings in that boot. The Tiramisu project describes a running-kernel method of providing su. The standard SukiSU Nova daemon and its link can point to the same program. Beta 4 distinguishes regular files and symbolic links where metadata allows, without reading link targets. A system path may be temporary and a data path can survive reboot. The scanner never infers permanence from a pathname.

### Why there is no bulk file deletion

A normal app cannot delete system files without root. Even a root grant cannot establish that an entry is safe to delete. The scanner never erases /data/adb, removes binaries by name, invokes an unverified uninstaller, unloads kernel modules or flashes a partition. The [SukiSU Nova implementation reviewed for this release](https://github.com/SukiSU-Nova/SukiSU-Nova/blob/4d2be92086794b33afad813e7e032dab99a97623/userspace/ksud/src/utils.rs#L279-L308) includes a boot-image restore in its uninstall routine. Do not assume that procedure is appropriate for a Quest using a temporary root method.

## If a game still says the headset is rooted

1. Start with the ordinary scan. **Request root scan** is required only for the guided workflow. An app or file match alone cannot confirm active root. **Could not check** means the answer remains unknown. A normal Android app cannot delete system files without root.
2. If you used Tiramisu, review both **Tiramisu** and **SukiSU Nova**. If the tool is still installed, switch off **Root on Boot** in Tiramisu or Singularity if enabled. Follow the developer’s removal instructions for your exact tool and headset version before uninstalling managers. If the tools are gone, leave them uninstalled. Do not root again just to check.
3. Use uninstall only for apps you recognize. The scanner asks first, then requests Android’s uninstall screen or app settings. Uninstalling can erase the selected app’s data. If blocked, look in the app menu under Unknown Sources. For standard Magisk, use its built-in uninstall process if supported by your setup. Avoid generic phone flashing procedures on a Quest.
4. Fully power off, turn the headset on again and rescan. The app shows time since boot at the time of the scan, including sleep. If you already restarted after removal, there is no need to keep restarting.
5. If no match appears and a game still blocks you, ask the game developer to review the error. Include the exact error code, game version and build, headset model, what you removed and whether you restarted. If a positive finding persists after restart, seek device-specific support from the tool maintainer or Meta. Never delete a file based only on its name.

**A factory reset erases local data.** This includes apps, local files, account information on the headset and unsynced saves. It may leave modified firmware unchanged. An uncertain scan alone is no reason to reset. Ask Meta Support first. If a reset is necessary, verify backups before proceeding. Charge to at least 50%. Power off, then hold Power and Volume Down until the boot menu appears. Highlight Factory Reset with the volume buttons and use Power to select. Confirm only if ready to erase the data. See [Meta’s reset guide](https://www.meta.com/help/quest/149134797159340/). The app offers instructions only.

## Permissions and logs in Beta 4

The app waits for you to choose a scan after accepting the terms. It never asks for root on launch, when returning from an uninstall request, or when saving a log. The ordinary scan checks five declared package IDs and file metadata. Android's app sandbox can limit visibility of protected files.

**Request root scan** asks for confirmation on each run. Use it only with an existing, trusted root manager. Prefer a one-time grant. Revoke any saved grant afterwards. Do not reinstall root tools to use this feature. A manager can record a decision or remember it without showing another prompt.

If approved, the scanner makes one request to the installed su program. It runs a fixed, read-only check that verifies the user ID with Android’s id command. When that command returns UID 0, stat checks the following four paths without opening their contents.

- `/data/adb/ksud`
- `/data/adb/ksu/bin/ksud`
- `/data/adb/magisk/su`
- `/data/adb/magisk/magisk`

The privileged command never accepts typed text, package names or PATH entries. The scanner accepts only the expected output format, with a 64-byte cap and a 15-second wait for the response. For the extra file probes, only a recognized missing-file response means **Not found**. Permission failures, unexpected responses, a timeout and a missing su remain uncertain. If either scan sees a file, the combined report keeps that finding. The log shows both observations when available. A new ordinary scan replaces the displayed results. A separate saved comparison stays in place.

**Permissions & log** shows the root result, whether the app can request an uninstall, and the eight most recent scan, guide, comparison-save and removal or restart events in the current session. An uninstall request does not show whether the user confirmed it in Android. Check the subsequent scan. The Android permission `REQUEST_DELETE_PACKAGES` permits an uninstall request. The user and headset still control removal. If permission is unavailable the app offers system app settings. There is no Android permission that turns an ordinary APK into a root manager. The app cannot root a device. The only privileged operation beyond the read-only scan is the separately confirmed restart request.

**Save log** asks before writing the visible log to a UTF-8 text file named `RootCleanup-<timestamp>.txt`. Find it under Downloads on Android 10 or newer. If Downloads is unavailable or the device is older, use the Android file picker when available. Choose local storage to keep the file on the headset. If both options are blocked, use the on-screen preview. Review a saved log before sharing it. Anyone with access to the file may see your scan times, durations, permission status, app matches, root results, known paths, uptime and comparison details.

**Clear log** asks before clearing session events. It leaves current scan results and previously saved files in place. Delete exported files yourself in Files if you no longer need them. The session log is lost when Android destroys the activity, including during some window changes. Save first if you need a record after restart.

There is no internet permission, device-wide log access, broad storage permission, analytics or automatic upload. Logs omit device identifiers, raw command output, other apps, and the names of additional paths supplied through PATH. Those extra checks are counted by result.

## Scope and uncertainty

| Check | Found | Not found | Could not check |
| --- | --- | --- | --- |
| Exact app ID | Android returns that installed package, including disabled apps | No match returned in this profile | Package query failed |
| File or link | An entry exists, including a dangling symlink | No entry visible at this path (ENOENT) | Access denied or another error |
| Root access now | App or successful test returned UID 0 | A successful test returned a nonzero UID | Skipped, missing, denied, timed out or unclear |

| Tool | Standard package checked |
| --- | --- |
| Tiramisu | `tir.am.isu` |
| SukiSU Nova | `com.sukisu.nova` |
| Singularity | `com.lumi.singularity` |
| Singularity-Magisk | `com.singularity.magisk` |
| Magisk | `com.topjohnwu.magisk` |

Changing a label alone does not change the ID. Magisk and other managers can be renamed or repackaged with different IDs. Review installed apps you recognize. Package names do not authenticate publishers. Other profiles, vendor filters, alternate installations, the Android sandbox and mount namespaces limit visibility. The scanner uses lstat on su and magisk under the directories in src/Result.kt and absolute PATH entries, plus the two ksud paths. It cannot inspect a game’s checks, nor prove root is gone.

A standard scan with no su request often shows **Could not check** for root and for protected paths, even on stock devices. The presence of a manager, permission to use su, and evidence of a particular file are separate observations. An authorized command can still face Android security restrictions.

## Build from source

Use Linux or WSL with Linux tools. Install a JDK 17 or 21, Bash, zip, [Kotlin CLI 1.9.24](https://github.com/JetBrains/kotlin/releases/tag/v1.9.24) and [Android command-line tools](https://developer.android.com/tools/sdkmanager). Set the paths below to match your folders. Run from the repository root. This small project uses the SDK tools directly without Gradle.

```sh
export ANDROID_HOME="$HOME/Android/Sdk"
export KOTLIN_HOME="$HOME/kotlinc"
export PATH="$ANDROID_HOME/cmdline-tools/latest/bin:$ANDROID_HOME/platform-tools:$PATH"
sdkmanager --sdk_root="$ANDROID_HOME" "platforms;android-35" "build-tools;35.0.0" "platform-tools"
bash build.sh
adb install build/RootCleanup-test.apk
```

The build compiles Kotlin, packages resources with AAPT2, converts classes and Kotlin stdlib with D8, aligns and signs the APK, then verifies signing and alignment. The default test key lives in build/test.p12. Never distribute it. Advanced overrides BT and PLATFORM point directly at the build-tools directory and android.jar. COMPILER_DIR selects a directory of Kotlin compiler-embeddable dependencies including kotlin-stdlib.jar.

## Tests

From the repository root after building, with Python 3 and the same environment variables, run the test script.

```sh
bash tests/run.sh build/RootCleanup-test.apk
```

The JVM suite simulates successful, refused, missing, timed-out and malformed responses without requesting root. It exercises the fixed probe command with simulated id and stat functions and tests path merging, incomplete reports, log redaction, clearing and capacity. The APK test checks the manifest, permission, version, DEX and packaged queries. The build checks signing and alignment.

The tests also simulate a typical change from six to four findings, rejected root grants, a symbolic link, a restart and unreadable data after reboot. The power test replaces the Android power command with a harmless stub.

For the optional Android UI suite, use JDK 21, curl and Python 3. The first run fetches roughly 520 MiB of test-only dependencies from Google and Maven Central and checks the hashes in tests/ui.lock. The installed APK contains none of these test libraries. Run from a trusted checkout with a fresh build/ui directory.

```sh
bash tests/ui.sh
```

Six Robolectric tests simulate the Android 14 activity, agreement, withdrawal, changed terms, denied root, a limited scan, before-and-after comparison, the guide and cancellation. The Android UI uses simulated results for privileged paths. It never requests real root during the tests.

Hardware tests still needed include Quest window sizing, controller clicks, current-profile visibility, all confirmation dialogs, log preview, Downloads and file picker export, cancelled and permitted uninstalls, blocked requests, time since boot, root manager responses, restarting, boot count reporting and a full power cycle. Do not root or erase a headset to test. Passing these tests does not predict how any particular game will respond.

## Sign and publish from Windows using WSL

Use the Linux tools above inside WSL. For a permanent key, create it only once, use a strong password, keep it outside the repository and make an encrypted backup. Reuse that key and increment versionCode and versionName for future builds. This repository contains no signing key.

```sh
keytool -genkeypair -keystore "$HOME/rootcleanup.p12" -storetype PKCS12 -alias rootcleanup -keyalg RSA -keysize 3072 -validity 10000
KEYSTORE="$HOME/rootcleanup.p12" bash build.sh
bash tests/run.sh build/RootCleanup.apk
cp build/RootCleanup.apk build/RootCleanup-beta.4.apk

```

For a public release, use a clone of your repository. Copy the project files into it, confirm the license and review the changes. Update the install notes and regenerate checksums for the actual APK you intend to distribute. A locally signed build has a different certificate and hash from the supplied test APK. Test the exact file first. Use [GitHub CLI](https://cli.github.com/manual/gh_release_create) from the repository, adjusting the branch if necessary. Never push keystores, passwords or build directories.

```sh
gh auth login
git add .gitignore AndroidManifest.xml build.sh src res tests LICENSE README.md BETA-TERMS.md Apache-2.0.txt
git diff --cached --stat
git commit -m "Root Cleanup Beta 4"
git push origin HEAD
git tag -a v1.0.0-beta.4 -m "Root Cleanup Beta 4"
git push origin v1.0.0-beta.4
git archive --format=zip --prefix=RootCleanup-1.0.0-beta.4/ -o build/RootCleanup-beta.4-source.zip v1.0.0-beta.4
(cd build && sha256sum RootCleanup-beta.4.apk RootCleanup-beta.4-source.zip > RootCleanup-beta.4-SHA256SUMS.txt)
gh release create v1.0.0-beta.4 build/RootCleanup-beta.4.apk build/RootCleanup-beta.4-source.zip build/RootCleanup-beta.4-SHA256SUMS.txt --verify-tag --draft --prerelease --title "Root Cleanup Beta 4" --notes "Adds beta terms, guided cleanup requiring existing root, and restart comparisons. Review the README for signing and scan limits."
```

Review the draft on GitHub. Include hardware testing status and any signing-key change in the release notes. Keep **Set as a pre-release** selected and choose **Publish release** when ready. GitHub supplies source archives for the tag.

## References and license

- [Android boot count](https://developer.android.com/reference/android/provider/Settings.Global#BOOT_COUNT), [elapsed time](https://developer.android.com/reference/android/os/SystemClock#elapsedRealtime()) and [Android power service](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/cmds/svc/src/com/android/commands/svc/PowerCommand.java)

- [Android app sandbox](https://source.android.com/docs/security/app-sandbox), [SELinux restrictions](https://source.android.com/docs/security/features/selinux) and [uninstall request permission](https://developer.android.com/reference/android/Manifest.permission#REQUEST_DELETE_PACKAGES)
- [Downloads](https://developer.android.com/training/data-storage/shared/media) and [Android file picker](https://developer.android.com/training/data-storage/shared/documents-files)

- [Tiramisu project](https://github.com/justbytee/tiramisu) and [release notes](https://github.com/justbytee/tiramisu/releases). The package ID was checked against the Android manifests of the releases tagged `v.01.3` and `releaselol`.
- [SukiSU Nova manager package](https://github.com/SukiSU-Nova/SukiSU-Nova/blob/4d2be92086794b33afad813e7e032dab99a97623/manager/app/build.gradle.kts) and [daemon paths](https://github.com/SukiSU-Nova/SukiSU-Nova/blob/4d2be92086794b33afad813e7e032dab99a97623/userspace/ksud/src/defs.rs). Custom builds can change the package.
- [Singularity README and Quest package IDs](https://github.com/Lumince/singularity/tree/1804a1271ed5d415d863dbe095971b4b969f1ad2) and [Singularity-Magisk releases](https://github.com/Lumince/singularity-Magisk/releases)
- [Magisk removal](https://topjohnwu.github.io/Magisk/install.html), [file layout](https://topjohnwu.github.io/Magisk/details.html) and [su command](https://topjohnwu.github.io/Magisk/tools.html)
- [Android package visibility](https://developer.android.com/training/package-visibility/declaring) and [ADB](https://developer.android.com/tools/adb)

Original code is MIT licensed. The APK includes Kotlin standard library by JetBrains and contributors under Apache License 2.0. Retain Apache-2.0.txt with distributions.
