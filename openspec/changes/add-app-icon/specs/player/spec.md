# Spec Delta

## ADDED Requirements

### Requirement: The media notification carries Dewfall's mark
The media notification's small icon SHALL be Dewfall's drop with its moon, in one color that Android picks, wherever Android shows a notification's small icon. The download notifications SHALL keep Android's download icon.

#### Scenario: The status bar while a video plays
- **WHEN** a video plays and Android shows the media notification's small icon in the status bar
- **THEN** the icon is Dewfall's drop, not a generic play icon

#### Scenario: The notification shade
- **WHEN** a video plays or is paused and the user opens the notification shade, on a version of Android whose media notification shows a small icon
- **THEN** the media notification shows Dewfall's drop
