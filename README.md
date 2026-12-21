# ScreenQuest

**Earn your time. Unlock your world.**

ScreenQuest is a family screen-time management app where children earn access to selected mobile apps by completing everyday responsibilities. Parents configure missions, approve selected completions, set daily limits and manage device rules.

## Current status

The Android client now has an interactive Jetpack Compose prototype plus an opt-in on-device app restriction prototype. It is still a single-device local prototype: family accounts, remote parent/child sync and a production reward ledger are not implemented.

### Included

- Dark navy interface with violet and mint accents.
- Child dashboard with screen-time wallet and daily missions.
- Mission completion and pending-approval states.
- Wallet and achievements screens.
- Parent overview, task library and approvals.
- Installed-app picker for choosing which apps are restricted.
- Optional Accessibility service that observes foreground app switches and blocks selected apps when the local minute balance reaches zero.
- Local persistence for wallet and mission state, with a daily reset when the app is opened on a new day.

## Android restriction setup

1. Install and open ScreenQuest on the child's Android device.
2. Switch to Parent mode and open **Devices**.
3. Select the apps that should consume earned minutes.
4. Open Android **Accessibility settings** from ScreenQuest.
5. Enable **ScreenQuest app restrictions** and accept Android's system confirmation.
6. Return to ScreenQuest and refresh the permission status.

The service observes foreground package changes only. It does not request access to window contents, messages, passwords or typed text. Android displays its own prominent warning when an Accessibility service is enabled; this is a powerful system permission and must be explicitly enabled by the device owner/parent.

The blocking prototype deducts one minute per minute while a selected app is in the foreground. When the balance reaches zero, ScreenQuest displays a full-screen accessibility overlay. The child can still use Android system navigation and open ScreenQuest to complete another task or request parent help.

**Prototype limitations:** time is charged in whole-minute increments; the timer is local to this device; force-stopping or disabling the Accessibility service stops enforcement; no tamper-proof parent lock, remote administration, cross-device sync or server-side audit trail exists yet. The local daily rollover is applied when ScreenQuest next opens, not by a server clock.

## Tech stack

- Kotlin
- Jetpack Compose
- Material 3
- Gradle version catalog
- Minimum Android SDK 26
- Compile/target Android SDK 35
- JDK 17

## Open the project

Open the repository root in Android Studio and allow Gradle sync. Use Android SDK 35.

## Next implementation milestones

1. Validate enforcement on physical Android devices and different OEM builds.
2. Add Supabase authentication and family roles.
3. Implement persistent task assignments and approval workflow.
4. Implement an auditable reward ledger and reliable daily reset.
5. Add parent-device management and tamper-resistance appropriate to Android's supported APIs.
6. Add iOS support as a separate native client later.

## Design direction

Deep midnight background, elevated blue-charcoal cards, violet primary accents, mint reward states, rounded surfaces and compact typography. A friendly, polished family utility rather than a punitive parental-control interface.
