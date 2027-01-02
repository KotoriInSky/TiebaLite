# Workspace Rules

## Android Build & Installation

- Always build and install the **release** variant (e.g. `.\gradlew.bat :app:installRelease` / `:app:assembleRelease`) when packaging or installing APKs for the user.
- Do **not** build or install `debug` APKs (`:app:installDebug` / `:app:assembleDebug`) unless the user explicitly asks for a debug build.

## UI & Modal Conventions

- Bottom-presented modals, dialogs, and pickers on phones (`Compact` width) — including photo/video pickers, poll/score editors, `@` mention, topic/question-tag/publish-options/drafts dialogs, and generic `Dialog`s — must use a **full-width, bottom-anchored sheet** style (0dp horizontal outer margin, flush to the bottom edge with `navigationBarsPadding()` inside the surface, top `24.dp` rounded corners, centered drag handle, sliding up from the bottom). Avoid centered floating cards with left/right gaps on phones.
