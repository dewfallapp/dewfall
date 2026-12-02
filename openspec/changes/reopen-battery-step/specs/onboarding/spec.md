# Spec Delta

## ADDED Requirements

### Requirement: The battery step opens again from Settings
The battery step SHALL also open from Settings' "Battery setting" row, with the same heading, text, cards, "Open battery setting" button and check of the setting as onboarding's step. Opening it from Settings SHALL NOT end or restart onboarding.

#### Scenario: Onboarding unchanged
- **WHEN** onboarding has ended and the user opens the battery step from Settings and leaves it
- **THEN** the next launch shows the inbox, not onboarding

### Requirement: The battery step from Settings has a back arrow
Opened from Settings, the battery step SHALL show a back arrow at its top left, with no step counter, in place of "Skip for now" and "Finish", and no button once Dewfall can run overnight. The back arrow and the back gesture SHALL return to Settings.

#### Scenario: From Settings while optimized
- **WHEN** Dewfall's battery use is optimized and the user taps "Battery setting" in Settings
- **THEN** the step shows the back arrow, the card of steps and "Open battery setting", and no "Skip for now"

#### Scenario: From Settings once unrestricted
- **WHEN** the user taps "Battery setting" in Settings, opens the battery setting, chooses Unrestricted and comes back
- **THEN** the step shows "Dewfall can run overnight" with the version's line, and no button

#### Scenario: Going back
- **WHEN** the battery step opened from Settings shows and the user taps the back arrow or makes the back gesture
- **THEN** Settings shows, with "Settings" selected in the navigation bar

#### Scenario: With a screen reader
- **WHEN** TalkBack moves to the back arrow
- **THEN** it reads "Back" as a button
