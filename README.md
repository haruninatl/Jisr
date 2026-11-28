# Jisr (جِسْر)

A personal Android app that reads my own speeches and writings aloud in Arabic and English.
Free, offline, no accounts. Texts stay on the device and are never stored in this repo.

## Plan

1. Saved texts (add, edit, delete) with room for three versions of each text:
   original, automatic تَشْكِيل, and a corrected version. The original is never rewritten.
2. Reader and player: language splitting, play / pause / stop, speed per language,
   voice picker, sentence highlighting, saved reading position.
3. Personal pronunciation dictionary and a toggle to strip تَشْكِيل before speaking.
4. Better voices (tested separately before anything is attached).

## Building the APK

GitHub → Actions → **Build APK** → **Run workflow**. Download the APK from the finished run.
Builds are signed with the fixed `debug.keystore` in this repo, so each new APK installs
over the previous one and keeps saved texts. Do not change the app id (`org.jisr.app`).
