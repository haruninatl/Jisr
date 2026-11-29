# Jisr (جِسْر)

A personal Android app that reads my own speeches and writings aloud in Arabic and English.
Free, offline, no accounts. Texts stay on the device and are never stored in this repo.

## Status

1. Saved texts (add, edit, delete) with room for three versions of each text:
   original, automatic تَشْكِيل, and a corrected version. The original is never rewritten. (done)
2. Reader and player using Android's built-in voices: language splitting, play / pause / stop,
   previous / next sentence, tap-to-start-here, speed per language, voice picker, sentence
   highlighting, saved reading position. (in testing)
3. Personal pronunciation dictionary. (next; its database table already exists)
4. Better voices, tested separately before anything is attached.

## How the reading works

Text is split into sentences, then into chunks wherever the script changes between Arabic and
Latin letters. Each chunk is spoken by the voice for its language. Digits and punctuation stay
with their neighbours. The speech engine sits behind a small interface (`SpeechEngine`), so a
better voice can replace Android's later without changing the player.

## Building the APK

GitHub → Actions → **Build APK** → **Run workflow**. Download the APK from the finished run.
Builds are signed with the fixed `debug.keystore` in this repo, so each new APK installs
over the previous one and keeps saved texts. Do not change the app id (`org.jisr.app`).
