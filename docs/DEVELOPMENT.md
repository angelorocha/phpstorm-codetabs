# Development and releases

## Requirements

- Gradle 8.14.3
- JDK 17 for Gradle and JDK 8 for Java 6 target compilation
- An extracted PhpStorm 7.1.x SDK (build 133)
- Python 3 and Bash for the optional validation and SDK-fetch scripts

The IDE SDK is used for compilation only. It is never bundled into the plugin or distributed as a release asset. The build uses Gradle's standard Java plugin instead of a contemporary IntelliJ Gradle integration, allowing the historic SDK and bytecode target to be selected directly.

## Build locally

On Linux or macOS, obtain the baseline SDK from JetBrains or run:

```sh
export PHPSTORM_SDK_HOME="$(bash scripts/fetch-sdk.sh)"
gradle clean check buildPlugin
```

If the historical archive is unavailable, provide a local extracted build-133 SDK:

```sh
gradle -PideHome=/path/to/phpstorm clean check buildPlugin
```

On Windows (PowerShell):

```powershell
$env:PHPSTORM_SDK_HOME = 'C:\SDKs\PhpStorm'
gradle clean check buildPlugin
```

Gradle discovers JDK 8 through its toolchain configuration; if necessary, pass `-Dorg.gradle.java.installations.paths=/path/to/jdk8`.

The distribution is written to `build/distributions/CodeTabs-<version>.zip`.

To run the dependency-free core, semantic provider, headless Swing toolbar, Git range/overlay and acquisition state tests without the IDE SDK or Gradle:

```sh
bash scripts/test-core.sh
```

The semantic provider tests use synthetic syntax nodes to exercise rule selection, density and coordinates. They do not validate the IDE parser or the PSI adapter. The Git component tests use validated synthetic ranges, normalized text pairs and a fake clock; they do not validate native Git acquisition or IDE event delivery. Use the language fixtures and compatibility checklist for runtime acceptance.

To validate a compiled installation archive:

```sh
python3 scripts/verify-package.py build/distributions/CodeTabs-1.3.0.zip 1.3.0
```

## GitHub Actions

- Pull requests run the reusable **Build** workflow without write permissions.
- Pushes to `main`, or manual runs of **Release** on `main`, invoke that workflow and publish only after compilation, core tests and package validation succeed.
- The release job obtains write access only to create the version tag and release. Existing releases are not overwritten.
- GitHub generates source archives; the installation asset is `CodeTabs-<version>.zip` with a matching `SHA256SUMS.txt` file.

For a new repository, copy the contents of the source archive to its root (including `.github`), push to `main`, and check the Actions tab. The repository must permit Actions and allow the release job's `contents: write` permission. No personal access token is required for the normal workflow.

## Cutting a release

1. Complete the relevant runtime acceptance checks in `COMPATIBILITY.md`.
2. Change `pluginVersion` in `gradle.properties` and add a matching `## [x.y.z]` section to `CHANGELOG.md`.
3. Merge the changes into `main` or run **Release** manually on `main`.
4. Confirm the generated tag, release assets and checksum. Never reuse a released version for changed source code.

The Gradle resource processing step inserts the version into `plugin.xml`; the same value determines the package filename, tag and release title.

## Modern SDK contract

The separate **Modern SDK contract** workflow is read-only and does not create a release. It obtains the PhpStorm 2026.1.4 distribution, verifies its archive checksum and checks its build identifier (PS-261.26222.71). It records public JVM signatures and compiles a separate Java contract for native VCS access. The contract is not part of the plugin JAR and does not alter the historical SDK or Java 6 target.

To run it against an extracted matching IDE with JDK 21 and Python 3.9 or later:

```sh
python3 scripts/verify-modern-sdk.py /path/to/phpstorm build/modern-contract
```

A successful contract compilation verifies API availability only. It does not verify plugin classloader visibility, receiver behavior, automatic acquisition, Git semantics, rendering or event delivery. Runtime acceptance remains required before release.
