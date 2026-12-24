# NBD Root Cleanup Beta for Meta Quest

**2.0 Beta 6 · 2.0.0-beta.6 · Android version code 6**

An offline Kotlin app for reviewing root access, installed managers and leftover files on your own Quest. It does not install or hide root, change games, delete system files or reset the headset. A scan cannot guarantee full removal or game access.

## Start here

1. Read the [Beta Terms of Service](BETA-TERMS.md), check the box and choose **Agree and continue**, or decline to exit. Beta 6 has shorter terms and asks everyone to review revision 3. Accepting does not start a scan or grant permission.
2. Choose **Scan headset**. It checks the apps Android shows in this profile, specific paths and 13 system folders. Root and shared storage are off by default. If you already removed root, leave it uninstalled.
3. Read the first recommendation. Tap any of the four result rows for details. An installer in Downloads can remain after an app is uninstalled. Several paths can belong to a single tool.
4. To compare before and after a restart, choose **Details & log** → **Save for comparison**. After restarting, choose **Scan and compare** and open **Compare scans**. A previous comparison is preserved across updates. Older snapshots show unknown for checks added later.

| Result row | How to read it |
| --- | --- |
| Root access | The scan checks whether this app ran as root. A skipped or blocked test is **Could not check**. |
| Known apps | Exact IDs identify known tools. Names and declared permissions are separate clues. A renamed Magisk can be missed. |
| System files | Each matching path appears once in the overview, even when two checks found it. Blocked paths and incomplete folders are shown separately. |
| Shared files | Optional. Repeated installer IDs are grouped with a count. Deleting an APK cannot uninstall an installed app or switch off root. |

The app remembers the terms revision in this profile. **Help & beta terms** → **Review beta terms** lets you withdraw and clear the agreement, saved comparison and in-memory log. Manage exported logs and external grants separately.

## Install the test APK

**Already have the supplied Beta 2, 3, 4 or 5?** This test APK has the same package and signing certificate. Install it as an update. Beta 6 is still a test build. Its signing key is temporary. Builds signed with other keys cannot update it in place.

**Already have Beta 1?** Uninstall only **Root Cleanup** (`org.questtools.rootcleanup`) from the headset before installing this APK. This build has a different temporary signing key, so an in-place update will fail. Removing the scanner deletes its local app data and does not undo root. Do not remove any other app just to update this one. This beta has no physical headset validation yet.

1. Download **NBD-RootCleanup-beta.6.apk** from the [2.0 Beta 6 pre-release](https://github.com/00naifaldweesh-netizen/RootCleanup/releases/tag/v2.0.0-beta.6). You can use the same trusted APK installer you used for Beta 1. If using a PC, compare the first command’s output below to the APK entry in **NBD-RootCleanup-beta.6-SHA256SUMS.txt**. Stop if they differ.
2. For USB installation, enable developer mode, get [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools), place the APK beside adb.exe and open PowerShell there. Connect a USB data cable. Approve USB debugging only for your trusted PC.
3. Check that one headset shows `device` before running the last two commands. Look for **NBD Root Cleanup Beta** in Unknown Sources where available. The package remains `org.questtools.rootcleanup`.

```powershell
Get-FileHash .\NBD-RootCleanup-beta.6.apk -Algorithm SHA256
.\adb.exe devices
.\adb.exe install -r .\NBD-RootCleanup-beta.6.apk
.\adb.exe shell am start -n org.questtools.rootcleanup/.MainActivity
```

## Scan options and next steps

- **Scan options** lets you add shared files, existing root, or both. Both options start unchecked each time. Review the scope and confirm. You can cancel without scanning. A scan makes no changes.
- For shared files on Android 11 or later, choose **Allow files access**. Approve All files access only if you accept broad read/write access to shared storage. Return, select **Check shared files & APKs**, and choose **Scan headset**. If Quest blocks settings, check Downloads manually. Return to **Manage files access** to turn off the grant after use. Android can retain it across launches.
- Leave **Use existing root** off unless you already have a trusted manager and want a protected search. The app asks before using root and can fall back to an ordinary folder search. An incomplete check leaves the answer unknown.
- **Known apps** shows installed tools or possible matches. The possible matches list is read-only. A file manager can declare a superuser permission. **Details & log** → **Browse all apps** lets you search visible names and package IDs and change the list. If you recognize a renamed tool, verify it before requesting removal. Each uninstall needs confirmation and Android controls the final decision. Returning rechecks apps and folders without root or shared storage.
- **System files** shows matched paths, advice, names searched and folder coverage. Never delete a system entry by name. **Details & log** → **View all checks** gives the full fixed checklist.
- **Shared files** shows possible names and recognized installers. Only eligible, directly downloaded APKs in the primary Download folder matching a known ID offer **Delete installer**. You must confirm each permanent deletion. A matching ID alone does not prove who signed a file.

### What it can see

- The app declares [QUERY_ALL_PACKAGES](https://developer.android.com/training/package-visibility/declaring) and seven exact package queries. Android grants broad visibility at install time on supported devices. The scan starts only after you choose it. The app asks PackageManager for current-profile packages, including system, disabled and sideloaded apps. The scanner excludes itself. It checks IDs, labels and declared ACCESS_SUPERUSER usage. A name hint or a permission can flag a harmless app, and a renamed tool can be missed. Results do not authenticate a publisher. The list is paginated and searched locally. System and updated system apps stay read-only in this list.
- A fixed read-only find command checks 13 starting folders. See [the exact lists and parser](src/Deep.kt). It searches names such as su, magisk, ksud and apd. It does not follow links, cross nested filesystems or open file contents. Missing roots, skipped links at starting paths, command failures, malformed responses, blocked reads and timeouts can leave coverage incomplete. The app waits up to 30 seconds per attempt, caps replies at 128 KiB and accepts up to 256 matches per folder. Some Android implementations can silently restrict results. No external value enters this command. The optional root search adds this step to the UID-gated fixed probe, using one manager request.
- [MANAGE_EXTERNAL_STORAGE](https://developer.android.com/training/data-storage/manage-all-files) grants broad access to shared storage. It cannot unlock protected system files. The optional search checks primary shared storage, omitting links and app-private Android/data and Android/obb. It matches file names and reads APK metadata, including APKs with renamed files. It limits work to 100,000 entries, 400 APKs, 128 MiB per APK and 300 results. It checks a 25-second budget between entries. Slow filesystem operations may take longer. Missing access, unreadable APKs and limits can leave an incomplete scan.
- Eligible downloaded APKs are hashed locally. Before deleting, the app checks the canonical path, regular-file type, package ID, size, timestamp and SHA-256 again. It refuses changed files and links. Do not modify files concurrently. There is a small interval between verification and filesystem deletion. No root command ever removes files. Keep a backup if you need the installer.
- The scan excludes other users and profiles, app-private user data, firmware images and unmounted locations. Neither granting every option nor seeing zero matches establishes that all root changes are gone. There is no universal permission to see every file.

## Guided cleanup on an already rooted headset

1. Choose **Scan options** → **Use existing root** → **Review root request** and read the confirmation. Only allow a trusted existing manager. Prefer a one-time grant. If access is refused, missing, malformed or timed out, the guide stays locked. You can still review visible apps and use Android app settings.
2. When the current scan verifies UID 0, select **Start guided cleanup**. Select **Save for comparison** before removing apps. You decide whether to save. This keeps one fixed set of results locally until you clear, replace or withdraw it. A scan does not silently replace it.
3. In **Turn off Root on Boot**, open recognized managers as needed. Disable **Root on Boot** where available, follow the removal instructions for your exact tool and version, and revoke saved permissions. Check the preparation box and select **Next – review apps** when done. The checkbox records your confirmation. Root Cleanup cannot inspect those switches itself.
4. Select a recognized app for removal, review the package and confirm. Android controls removal. Returning runs another scan without root or shared files. Select **Next – restart instructions** for the final step. Finishing the guide, starting a new scan or recreating the activity ends this session. A saved comparison never grants access to cleanup.
5. Save work and logs before restarting. Prefer the headset power menu. **Request restart with root** is optional and available only while the current result still confirms root. It disappears after a rescan without root. Confirming asks su for a new UID check and only on a successful root check requests an ordinary Android reboot. Unsaved work may be lost. If blocked, use the power menu. The app never retries automatically, powers off without approval or initiates a reset.
6. After a full restart, reopen the app and use **Scan and compare**. Open **Compare scans** to see earlier and current results. No root access is required for this check. You may clear the snapshot on that page.

### Reading a comparison

The private snapshot contains Android’s boot count when available plus one status per fixed check. It excludes file contents, custom PATH entries, identifiers, log text and dates. An increased Android boot count indicates a later boot. The same count indicates the same boot. A missing or decreasing count leaves the restart unverified. This cannot distinguish a cold power cycle from a normal reboot, or prove which action caused the restart. The comparison covers the time since you saved the scan.

- **Found → Could not check** means the old match could still exist. Access to protected locations can change when root goes away.
- **Found → Not found** means the entry was no longer visible at that check. It cannot prove every part of a tool is gone.
- **Found → Found** on a later boot needs investigation. A component may have stayed or been recreated. The app cannot tell those cases apart.

For example, six findings may mean one root grant, two managers, one su entry and two ksud entries. Removing both apps can still leave four findings in that boot. The Tiramisu project describes a running-kernel method of providing su. The standard SukiSU Nova daemon and its link can point to the same program. Beta 6 distinguishes regular files and symbolic links where metadata allows, without reading link targets. A system path may be temporary and a data path can survive reboot. The scanner never infers permanence from a pathname.

### Why there is no bulk file deletion

A normal app cannot delete system files without root. Even a root grant cannot establish that an entry is safe to delete. The scanner never erases /data/adb, removes binaries by name, invokes an unverified uninstaller, unloads kernel modules or flashes a partition. The [SukiSU Nova implementation reviewed for this release](https://github.com/SukiSU-Nova/SukiSU-Nova/blob/4d2be92086794b33afad813e7e032dab99a97623/userspace/ksud/src/utils.rs#L279-L308) includes a boot-image restore in its uninstall routine. Do not assume that procedure is appropriate for a Quest using a temporary root method.

## If a game still says the headset is rooted

1. Start with the ordinary scan. Only the root guide and privileged operations need existing root. An app or file match alone cannot confirm active root. **Could not check** means the answer remains unknown. A normal Android app cannot delete system files without root.
2. If you used Tiramisu, review both **Tiramisu** and **SukiSU Nova**. If the tool is still installed, switch off **Root on Boot** in Tiramisu or Singularity if enabled. Follow the developer’s removal instructions for your exact tool and headset version before uninstalling managers. If the tools are gone, leave them uninstalled. Do not root again just to check.
3. Use uninstall only for apps you recognize. The scanner asks first, then requests Android’s uninstall screen or app settings. Uninstalling can erase the selected app’s data. If blocked, look in the app menu under Unknown Sources. For standard Magisk, use its built-in uninstall process if supported by your setup. Avoid generic phone flashing procedures on a Quest.
4. Fully power off, turn the headset on again and rescan. **Details & log** shows time since boot at the scan, including sleep. If you already restarted after removal, there is no need to keep restarting.
5. If no match appears and a game still blocks you, ask the game developer to review the error. Include the exact error code, game version and build, headset model, what you removed and whether you restarted. If a positive finding persists after restart, seek device-specific support from the tool maintainer or Meta. Never delete a file based only on its name.

**A factory reset erases local data.** This includes apps, local files, account information on the headset and unsynced saves. It may leave modified firmware unchanged. An uncertain scan alone is no reason to reset. Ask Meta Support first. If a reset is necessary, verify backups before proceeding. Charge to at least 50%. Power off, then hold Power and Volume Down until the boot menu appears. Highlight Factory Reset with the volume buttons and use Power to select. Confirm only if ready to erase the data. See [Meta’s reset guide](https://www.meta.com/help/quest/149134797159340/). The app offers instructions only.

## Permissions and logs in Beta 6

The app waits for you to choose a scan after accepting the terms. It never asks for root on launch, when returning from an uninstall request, or when saving a log. The ordinary scan checks seven declared package IDs and file metadata. Android's app sandbox can limit visibility of protected files.

**Review root request** asks for confirmation on each run. Use it only with an existing, trusted root manager. Prefer a one-time grant. Revoke any saved grant afterwards. Do not reinstall root tools to use this feature. A manager can record a decision or remember it without showing another prompt.

If approved, the scanner makes one request to the installed su program. It runs a fixed, read-only check that verifies the user ID with Android’s id command. When that command returns UID 0, stat checks the following four paths without opening their contents.

- `/data/adb/ksud`
- `/data/adb/ksu/bin/ksud`
- `/data/adb/magisk/su`
- `/data/adb/magisk/magisk`

The privileged command never accepts typed text, package names or PATH entries. The scan combines the fixed checks and folder search in one request with the time and size limits above. For the extra file probes, only a recognized missing-file response means **Not found**. Permission failures, unexpected responses, a timeout and a missing su remain uncertain. If either scan sees a file, the combined report keeps that finding. The log shows both observations when available. A new ordinary scan replaces the displayed results. A separate saved comparison stays in place.

**Details & log** → **Permissions & log** shows the root result, whether the app can request an uninstall, and the eight most recent scan, guide, comparison-save and removal or restart events in the current session. An uninstall request does not show whether the user confirmed it in Android. Check the subsequent scan. The Android permission `REQUEST_DELETE_PACKAGES` permits an uninstall request. The user and headset still control removal. If permission is unavailable the app offers system app settings. There is no Android permission that turns an ordinary APK into a root manager. The app cannot root a device. The only privileged operation beyond the read-only scan is the separately confirmed restart request.

**Save log** asks before writing the visible log to a UTF-8 text file named `NBD-RootCleanup-<timestamp>.txt`. Find it under Downloads on Android 10 or newer. If Downloads is unavailable or the device is older, use the Android file picker when available. Choose local storage to keep the file on the headset. If both options are blocked, use the on-screen preview. Review a saved log before sharing it. Anyone with access to the file may see your scan times, durations, permission status, app matches, root results, known paths, uptime and comparison details.

**Clear log** asks before clearing session events. It leaves current scan results and previously saved files in place. Delete exported files yourself in Files if you no longer need them. The session log is lost when Android destroys the activity, including during some window changes. Save first if you need a record after restart.

There is no internet permission, device-wide log access, analytics or automatic upload. The optional storage permission is described above. Inventory and shared-file names stay in memory. The log includes counts, fixed folder coverage and known checks. The private comparison excludes deep search results. Logs omit device identifiers, raw command output, other apps, and the names of additional paths supplied through PATH. Those extra checks are counted by result.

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
| KernelSU | `me.weishu.kernelsu` |
| APatch | `me.bmax.apatch` |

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

The tests also simulate a typical change from six to four findings, rejected root grants, a symbolic link, a restart and unreadable data after reboot. A disposable directory test checks the folder search, blocked areas and a link outside the search tree. Other tests cover old snapshot migration, APK deletion eligibility and log privacy. The power test replaces the Android power command with a harmless stub.

For the optional Android UI suite, use JDK 21, curl and Python 3. The first run fetches roughly 520 MiB of test-only dependencies from Google and Maven Central and checks the hashes in tests/ui.lock. The installed APK contains none of these test libraries. Run from a trusted checkout with a fresh build/ui directory.

```sh
bash tests/ui.sh
```

Twelve Robolectric tests simulate the Android 14 activity, agreement, withdrawal, changed terms, denied root, a scan without root, before-and-after comparison, the guide, optional scan consent, denied storage, system-app protection, changed app identity, downloaded installers without an installed manager, permission-only clues and cancellation. The Android UI uses simulated results for privileged paths. It never requests real root during the tests.

Hardware tests still needed include special storage access, actual installer deletion and protected traversal, Quest window sizing, controller clicks, current-profile visibility, all confirmation dialogs, log preview, Downloads and file picker export, cancelled and permitted uninstalls, blocked requests, time since boot, root manager responses, restarting, boot count reporting and a full power cycle. Do not root or erase a headset to test. Passing these tests does not predict how any particular game will respond.

## Sign and publish from Windows using WSL

Use the Linux tools above inside WSL. For a permanent key, create it only once, use a strong password, keep it outside the repository and make an encrypted backup. Reuse that key and increment versionCode and versionName for future builds. This repository contains no signing key.

```sh
keytool -genkeypair -keystore "$HOME/rootcleanup.p12" -storetype PKCS12 -alias rootcleanup -keyalg RSA -keysize 3072 -validity 10000
KEYSTORE="$HOME/rootcleanup.p12" bash build.sh
bash tests/run.sh build/RootCleanup.apk
cp build/RootCleanup.apk build/NBD-RootCleanup-beta.6.apk

```

For your own release, choose a fresh tag and version code if these are already published. Use a clone of your repository. Copy the project files into it, confirm the license and review the changes. Update the install notes and regenerate checksums for the actual APK you intend to distribute. A locally signed build has a different certificate and hash from the supplied test APK. Test the exact file first. Use [GitHub CLI](https://cli.github.com/manual/gh_release_create) from the repository, adjusting the branch if necessary. Never push keystores, passwords or build directories.

```sh
gh auth login
git add .gitignore AndroidManifest.xml build.sh src res tests LICENSE README.md BETA-TERMS.md Apache-2.0.txt
git diff --cached --stat
git commit -m "NBD Root Cleanup 2.0 Beta 6"
git push origin HEAD
git tag -a v2.0.0-beta.6 -m "NBD Root Cleanup 2.0 Beta 6"
git push origin v2.0.0-beta.6
git archive --format=zip --prefix=RootCleanup-2.0.0-beta.6/ -o build/NBD-RootCleanup-beta.6-source.zip v2.0.0-beta.6
(cd build && sha256sum NBD-RootCleanup-beta.6.apk NBD-RootCleanup-beta.6-source.zip > NBD-RootCleanup-beta.6-SHA256SUMS.txt)
gh release create v2.0.0-beta.6 build/NBD-RootCleanup-beta.6.apk build/NBD-RootCleanup-beta.6-source.zip build/NBD-RootCleanup-beta.6-SHA256SUMS.txt --verify-tag --draft --prerelease --title "NBD Root Cleanup 2.0 Beta 6" --notes "One main scan, separate app and APK results, and a three-step guide. Review the README for signing and scan limits."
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
- [KernelSU default manager IDs](https://github.com/tiann/KernelSU/blob/main/manager/app/build.gradle.kts), [APatch app namespace](https://github.com/bmax121/APatch/blob/main/app/build.gradle.kts) and [Toybox find](https://github.com/landley/toybox/blob/master/toys/posix/find.c)
- [Android package visibility](https://developer.android.com/training/package-visibility/declaring) and [ADB](https://developer.android.com/tools/adb)

Original code is MIT licensed. The APK includes Kotlin standard library by JetBrains and contributors under Apache License 2.0. Retain Apache-2.0.txt with distributions.
