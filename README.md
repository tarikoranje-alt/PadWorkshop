# Pad Workshop

Make and play light-and-sound songs on a Novation Launchpad (X, Mini MK3, Pro MK3, MK2) — or on screen with the mouse.

- Play UniPack `.zip` packs: free play, autoplay, step by step
- Build your own songs: sounds per key, frame-by-frame light animations
- Ready-made instruments (piano, drums, guitar, kalimba, chords…), song slicing on the beat, effect/loop bars
- English, Türkçe, Deutsch, Español, Français, Português

## Build and run (Linux)

Needs JDK 21.

    ./build.sh
    ./run.sh

## Flatpak

    flathub/hazirla.sh <github-user> --yerel     # local test manifest
    flatpak run org.flatpak.Builder --user --install --force-clean build-dir flathub/io.github.<github-user>.PadWorkshop.yerel.yml

## Translations

UI text is written in Turkish in the code and translated with `src/com/tarik/pad/i18n/<lang>.tsv`
(`turkish<TAB>translation` per line). To add a language, add a table and a line in `Tr.LANGS`.

Launchpad is a trademark of Focusrite Audio Engineering Ltd. This project is not affiliated with Novation or Focusrite.
