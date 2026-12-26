<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" alt="TwinSpace" width="92" height="92">
  <h1>TwinSpace</h1>
  <p>Run separate copies of Android apps and organize them into Spaces.</p>
  <p>
    <a href="https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/build.yml"><img alt="Release build" src="https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/build.yml/badge.svg?branch=main"></a>
    <a href="https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/android-lab.yml"><img alt="Android lab" src="https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/android-lab.yml/badge.svg?branch=main&amp;event=workflow_run"></a>
  </p>
  <p><b>Android 7.0+</b> &nbsp; · &nbsp; ARM64 / ARMv7 &nbsp; · &nbsp; One APK</p>
  <p>
    <a href="Docs.md"><b>বাংলা গাইড</b></a> &nbsp; · &nbsp;
    <a href="https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/build.yml"><b>APK builds</b></a> &nbsp; · &nbsp;
    <a href="CHANGELOG.md"><b>What's new</b></a> &nbsp; · &nbsp;
    <a href="docs/build.md"><b>Build from source</b></a>
  </p>
</div>

## Start with a Space

1. Open the [release builds](https://github.com/mahadi8e/twinspace-app-cloner/actions/workflows/build.yml). Choose a successful run on `main` and download **TwinSpace-release-apk** under **Artifacts**. Sign in to GitHub if needed.
2. Extract the ZIP and install the APK. For updates, keep the existing installation and use a build signed with the same key.
3. Open TwinSpace, tap **+**, choose a Space or **New Space**, then select an installed app. Tap its icon inside the Space to launch the copy.

| To do this | Open |
| --- | --- |
| Keep work and personal copies apart | **+ → New Space** |
| Find a system app | The second tab in the app picker |
| Rename a Space | **Space options → Rename Space** |
| Check Google components in a Space | **Setting → GMS Manager** |

> [!IMPORTANT]
> Google sign-in inside a cloned Play Store is experimental. Detecting Play services or opening the sign-in screen does not confirm a successful check-in. See the [Android lab](tools/android-lab/README.md) for what each result means.

## Before sharing logs

**Setting → Export log (debug)** creates a local file. Review it before sharing. Guest apps can write private text to Android logs. For [bug reports](https://github.com/mahadi8e/twinspace-app-cloner/issues/new/choose), include the version, device model, Android version and the step that failed. Keep account details, tokens, device identifiers and VPN configurations private.

## Project map

| Path | Purpose |
| --- | --- |
| [app](app/) | Space list, app picker, settings and on-device diagnostics |
| [Bcore](Bcore/) | Virtual processes, activities, services and native code |
| [black-reflection](black-reflection/) · [compiler](compiler/) | Reflection annotations and code generation |
| [tools/android-lab](tools/android-lab/) | Local regression checks and disposable emulator tests |
| [.github/workflows](.github/workflows/) | Signed release builds and Android lab jobs |

For a local build, use JDK 21 and the [pinned Android toolchain](docs/build.md). Run the fast checks from the project root.

```sh
python3 -B -m unittest discover -s tools/android-lab -v
```
