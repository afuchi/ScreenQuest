# ScreenQuest

**Earn your time. Unlock your world.**

ScreenQuest is a family screen-time management app where children earn access to selected mobile apps by completing everyday responsibilities. Parents configure missions, approve selected completions, set daily limits and manage device rules.

## Current status

The first Android UI foundation is an interactive Jetpack Compose prototype using local in-memory sample data. It is not yet connected to Supabase and does not enforce device restrictions.

### Included

- Dark navy interface with violet and mint accents.
- Child dashboard with screen-time wallet and daily missions.
- Mission completion and pending-approval states.
- Wallet and achievements screens.
- Parent overview, task library, approvals and device screens.
- Parent/child mode switch for design and interaction testing.

## Tech stack

- Kotlin
- Jetpack Compose
- Material 3
- Gradle version catalog
- Minimum Android SDK 26
- JDK 17

## Open the project

Open the repository root in Android Studio and allow Gradle sync. Use Android SDK 35.

## Planned implementation

1. Validate Android usage monitoring and selected-app enforcement.
2. Add Supabase authentication and family roles.
3. Implement persistent task assignments and approval workflow.
4. Implement an auditable reward ledger and daily reset.
5. Connect device sessions and restriction rules.
6. Add iOS support as a separate native client later.

## Design direction

Deep midnight background, elevated blue-charcoal cards, violet primary accents, mint reward states, rounded surfaces and compact typography. A friendly, polished family utility rather than a punitive parental-control interface.
