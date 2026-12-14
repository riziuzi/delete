# CLAUDE.md

Two Android apps in one Gradle build (Kotlin, Jetpack Compose):
- `:app`: Utho, `com.riziuzi.utho`
- `:bamboo`: Bamboo, `com.riziuzi.bamboo`

Always scope Gradle tasks to the module being changed (`:bamboo:...` or `:app:...`), never the bare root task.

## Compose previews
- Every new or edited `@Composable` screen or component gets a `@Preview` composable in the same file,
  named `<Component>Preview` and marked `private`. Give it sample data inline. Don't call ViewModels,
  repositories, sensors, or `Context`-dependent APIs from a preview.
- The modules don't have preview tooling yet. Before adding the first preview to a module, add these to its
  `build.gradle.kts` (they are covered by the existing Compose BOM):
  `implementation("androidx.compose.ui:ui-tooling-preview")` and
  `debugImplementation("androidx.compose.ui:ui-tooling")`.

## Verify every code change
1. Build: `./gradlew :<module>:assembleDebug`. If the change touches `core/` or other tested logic, also run
   `./gradlew :<module>:testDebugUnitTest`.
2. If the build or tests fail, fix the errors and run them again until they pass. Don't report a change as done
   while it fails to build.
3. If `adb devices` lists an authorized device, install it with `./gradlew :<module>:installDebug` and launch it with
   `adb shell monkey -p com.riziuzi.<utho|bamboo> -c android.intent.category.LAUNCHER 1`.

## Local environment (Windows)
- Gradle needs JDK 17 (CI uses Temurin 17). The user-level `JAVA_HOME` points to Temurin 17 under
  `C:\Program Files\Eclipse Adoptium\`. The `java` on PATH is still Java 8, so a shell that started before these
  variables were set must load `JAVA_HOME` from the user environment before running `gradlew`.
- The user-level `ANDROID_HOME` is `%LOCALAPPDATA%\Android\Sdk`, and its `platform-tools` (adb) is on the user PATH.
  Don't commit a `local.properties` (it isn't gitignored).
- The first full build takes about 6 minutes; incremental builds are much faster.
- Phone mirror: `scrcpy --always-on-top --stay-awake`. Run it with `Start-Process` so it doesn't block.
