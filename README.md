# Root Cleanup

An offline, 2D Android utility for Meta Quest. It helps you investigate leftover root tools and request app removal. It never changes a game, conceals root, deletes system files or resets your headset. A game may still report root after these checks.

## Beta 1

[Download the beta APK](https://github.com/00naifaldweesh-netizen/RootCleanup/releases/download/v1.0.0-beta.1/RootCleanup-beta.apk) · [Release notes and SHA-256 checksum](https://github.com/00naifaldweesh-netizen/RootCleanup/releases/tag/v1.0.0-beta.1)

**Testing build for Meta Quest.** No physical headset testing yet. Android shows version 1.0.0. This beta uses a temporary test signing key. When switching to a release signed with a new key, uninstall **Root Cleanup** first. That removes this utility’s local app data.

## Install the beta

Download **RootCleanup-beta.apk** and **SHA256SUMS.txt** from the same release. In Windows PowerShell run `Get-FileHash .\RootCleanup-beta.apk -Algorithm SHA256` and compare the value with the checksum. Stop if they differ.

Enable developer mode for the headset and install [Android Platform Tools](https://developer.android.com/tools/releases/platform-tools) on your computer. Connect a USB data cable, put on the headset and approve USB debugging for your trusted computer. Run in the folder containing the APK. On Windows PowerShell use .\adb.exe if it is in that folder and absent from PATH.

```sh
adb devices
adb install RootCleanup-beta.apk
adb shell am start -n org.questtools.rootcleanup/.MainActivity
```

Wait for the device status to say device before installing. You can also launch from Unknown Sources where available. For a same-key update use `adb install -r RootCleanup-beta.apk`. If you already have the original RootCleanup-test.apk, this beta contains the same code and test signature.

## First run

1. Review the app and file results. Use **Test root and check again** only if you trust the installed su program. A manager may remember your decision. Prefer a one-time grant and revoke any saved grant afterward.
2. In Singularity, turn off **Root on Boot** if enabled. Undo changes using instructions for your exact tool and headset version before removing the manager. For standard Magisk, use its built-in uninstaller when supported. Do not apply generic phone flashing instructions to a Quest.
3. Uninstall the root apps. Each button asks first and opens the system uninstall flow or app settings where available. Verify the name and package before confirming. Uninstall can erase that app's local data. If blocked, try the app menu under Unknown Sources. Removing a manager alone can leave root active.
4. Power off completely, turn the headset back on, reopen Root Cleanup and scan again. Sleep and a soft restart may leave the same session running.
5. If a positive result remains, review the specific finding and contact Meta Support. A normal app cannot delete system files without root. Never manually remove a file just because its name matches.

**Factory reset is a last resort. It irreversibly erases local data**, including installed apps, account information on the headset, files and unsynced saves. Verify backups first. It may leave modified boot or system software unchanged. An inconclusive result alone is no reason to reset. If you decide to proceed, power off and hold Power + Volume Down for 10–15 seconds. Navigate with volume and select with Power. Choose Factory Reset and confirm erase only if ready. See [Meta's reset guide](https://www.meta.com/help/quest/149134797159340/).

## What the results mean

| Check | Found | Not found | Could not check |
| --- | --- | --- | --- |
| Exact app ID | Android returned an installed app, including disabled apps | No matching app returned for this profile | Query failed |
| File path | An entry exists, possibly a dangling link | No entry visible at this path (ENOENT) | Permission denied or other error |
| Root access now | App UID or successful test UID is 0 | Successful test returned a nonzero UID | Skipped, unavailable, refused, timed out or unexpected response |

The default scan makes no su request. The optional check runs only `su -c '/system/bin/id -u'` and waits up to 15 seconds for the process. The external su program controls its own behavior. Missing su often gives **Could not check**, even on stock devices. The ordinary scan replaces the prior active test result. Results are snapshots. A different app can have different access.

Android manifest queries cover exactly these package IDs.

- Singularity — `com.lumi.singularity`
- Singularity-Magisk — `com.singularity.magisk`
- Magisk — `com.topjohnwu.magisk`

Changing the display label alone does not change the ID. Magisk can be renamed and repackaged under another ID. Review your own installed apps for any alternate manager you recognize. Vendor filtering, other profiles and modified operating systems can also obscure results. Package names do not authenticate publishers.

The scanner uses lstat for su and magisk under the directories in src/Scan.kt and absolute PATH entries. Android sandboxing, mount namespaces, inaccessible directories, alternate names and other root methods limit coverage. No boot image, integrity service, game data or system-wide process inspection. No scan proves the headset is unrooted.

No internet permission, analytics, ads, saved scan history or data uploads. The only requested permission is REQUEST_DELETE_PACKAGES for user-mediated uninstall. The system and your root manager may record their own events.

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

```sh
"$KOTLIN_HOME/bin/kotlinc" src/Result.kt tests/Results.kt -include-runtime -d build/tests.jar
java -jar build/tests.jar
python3 tests/check.py build/RootCleanup-test.apk
```

The tests cover UID parsing and packaged manifest/DEX checks. Before publishing, test on real hardware. Check scrolling and controller clicks, compare known installed apps in the current profile, cancel both prompts, verify a permitted uninstall and a blocked one, try denial and one-time access on a trusted test setup, and recheck after a full power cycle. Do not root or erase a device for testing. Initial build has no on-headset validation.

## Maintainers — publish a signed stable release

For a stable release, update the beta instructions and use your own signing key for publication. Store it outside the repository with a secure backup. Keep the same key and increase versionCode and versionName in AndroidManifest.xml for subsequent releases. Generate the key only once. Enter passwords interactively.

```sh
keytool -genkeypair -keystore "$HOME/rootcleanup.p12" -storetype PKCS12 -alias rootcleanup -keyalg RSA -keysize 3072 -validity 10000
KEYSTORE="$HOME/rootcleanup.p12" bash build.sh
python3 tests/check.py build/RootCleanup.apk
(cd build && sha256sum RootCleanup.apk > SHA256SUMS)
```

Install and test that APK. Review LICENSE and confirm the copyright name before publishing. With Git and [GitHub CLI](https://cli.github.com/manual/gh_release_create) installed, run the following for a new public repository. Review staged files before committing. Never commit credentials or signing keys.

```sh
gh auth login
git init -b main
git add .gitignore AndroidManifest.xml build.sh src res tests LICENSE README.md Apache-2.0.txt
git diff --cached --stat
git commit -m "Root Cleanup 1.0.0"
gh repo create RootCleanup --public --source=. --remote=origin --push
git tag -a v1.0.0 -m "Root Cleanup 1.0.0"
git push origin v1.0.0
gh release create v1.0.0 build/RootCleanup.apk build/SHA256SUMS --verify-tag --draft --title "Root Cleanup 1.0.0" --notes "Offline Quest root checks and guided removal. See README for limitations and backup warnings."
```

Review the draft and attach headset and OS test details, then choose Publish release on GitHub. For an existing repository skip initialization and creation, commit and push your reviewed changes before tagging.

## References and license

- [Singularity README and Quest package IDs](https://github.com/Lumince/singularity/tree/1804a1271ed5d415d863dbe095971b4b969f1ad2) and [Singularity-Magisk releases](https://github.com/Lumince/singularity-Magisk/releases)
- [Magisk removal](https://topjohnwu.github.io/Magisk/install.html), [file layout](https://topjohnwu.github.io/Magisk/details.html) and [su command](https://topjohnwu.github.io/Magisk/tools.html)
- [Android package visibility](https://developer.android.com/training/package-visibility/declaring) and [ADB](https://developer.android.com/tools/adb)

Original code is MIT licensed. The APK includes Kotlin standard library by JetBrains and contributors under Apache License 2.0. Retain Apache-2.0.txt with distributions.
