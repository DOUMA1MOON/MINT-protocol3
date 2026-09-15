# MIND Protocol v24

Update of v23, not a new project.

## v24 changes
- Keeps the existing 100-level offline task bank and local persistence.
- Fixes the timer callback that could crash `MainActivity` when opening a timed level.
- Reworks the visual layer toward the supplied MIND Protocol reference: dark navy/violet background, translucent glass panels, neon cyan/purple accents, rounded controls, and a consistent portrait layout.
- Adds local visual assets for the night-mountain background and neon brain illustration.
- Adds six playable mini-games: Focus, Memory, Odd One, Reaction, Number Chain, and 3D Rotate.
- Keeps RU/EN/UZ selection and all existing game data/settings storage.
- Keeps the GitHub Actions build flow and APK artifact.
- Uses JVM 17 and contains no INTERNET permission.

## GitHub
Upload the contents of this folder to the repository root. Do not nest the project inside another folder.

Run **Actions -> Build APK**. Structural QA runs before Gradle.
