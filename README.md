# AirConnect

AirConnect brings earbud and case battery readings, charging history and listening controls to Android. I built this version around the AirPods Pro 3 and a Samsung Galaxy S24 FE. It is an independent adaptation of [CAPod](https://github.com/d4rken-org/capod).

**Kotlin · Jetpack Compose · Coroutines and Flow · Bluetooth LE · Android 8.0+**

## What changed in AirConnect

| Area | Implementation |
| --- | --- |
| Device dashboard | [ProDashboard](app/src/main/java/eu/darken/capod/main/ui/overview/cards/ProDashboard.kt) presents device status alongside controls. [Pearl](tools/Pearl.java) renders the case and earbud sprite sheets offline. |
| Battery history | [ChargeLog](app/src/main/java/eu/darken/capod/reaction/ui/popup/ChargeLog.kt) groups readings by session and estimates runtime from past discharge. Estimates depend on available samples. |
| Listening preferences | [ListeningRules](app/src/main/java/eu/darken/capod/reaction/ui/popup/ListeningRules.kt) evaluates wear state and session changes. Available commands depend on the earbuds and Android Bluetooth stack. |
| Background reliability | [PopupCoordinator](app/src/main/java/eu/darken/capod/reaction/ui/popup/PopupCoordinator.kt) collects history, listening rules and popup updates independently. |

## A failure worth testing

If a long-running collector fails, the battery history can silently stop updating while the rest of the app still looks healthy. [recoverWhileCollected](app/src/main/java/eu/darken/capod/common/flow/RecoverWhileCollected.kt) restarts the affected flow after 500 ms and doubles the delay up to 30 seconds. Cancellation stops retries. One-shot Bluetooth commands stay outside the retry loop to avoid sending a command twice.

See the [flow tests](app/src/test/java/eu/darken/capod/common/flow/RecoverWhileCollectedTest.kt) and [worker isolation tests](app/src/test/java/eu/darken/capod/reaction/ui/popup/PopupWorkerRecoveryTest.kt).

## Build and test

Install JDK 17 and Android SDK Platform 36. Set ANDROID_HOME or configure the SDK path in Android Studio. From the repository root run

~~~sh
./gradlew :app:assembleFossDebug
./gradlew :app:testFossDebugUnitTest
~~~

On Windows use .\gradlew.bat in place of ./gradlew. Find the debug build under app/build/outputs/apk/foss/debug/. Use a physical Android device to check Bluetooth behavior, permissions and background operation. Unit tests cannot establish compatibility with a specific firmware.

## Scope and credit

This source edition is based on AirConnect 5.7.0-rc33. It uses English resources and simplified device illustrations. No signed release or installation key is included.

CAPod by darken and contributors provides the underlying Bluetooth implementation, device profiles, monitoring architecture, widgets and much of the test suite. See the [upstream revision](https://github.com/d4rken-org/capod/tree/da103053cc0d239cfcb0ba1332f804d5446a498d) and its [resource exclusions](https://github.com/d4rken-org/capod/blob/da103053cc0d239cfcb0ba1332f804d5446a498d/README.md#license).

AirConnect modifications by Paremik, 22 December 2026. Source code is distributed under [GNU GPL v3](LICENSE). Third-party components retain their own licenses. AirConnect is independent of Apple and the CAPod maintainers.
