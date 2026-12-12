# Folder feature plan

Goal: add 1-level folders to Olauncher. A folder sits in a home slot like an app;
tapping it shows the names of the apps inside; tapping outside returns to the main page.

## Design

- Home screen has 8 slots; a folder is a new slot type next to apps and shortcuts.
  The folder name shows in the home list like any app name.
- Tap folder: overlay lists the app names inside, same text style.
  Tap an app to launch it. Tap outside the folder card or press back to dismiss.
- Create: long-press an empty slot, choose Create folder.
- Edit: long-press the folder for rename, add apps (from app drawer),
  remove apps, delete folder.
- One level only: folders contain apps, never other folders.

## Build loop

GitHub Actions builds a debug APK on every push to master;
the debug build installs side-by-side with the Play Store Olauncher.
