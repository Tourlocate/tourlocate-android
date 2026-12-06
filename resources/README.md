# App-Icon-Quellen

Aus diesen Quelldateien werden die Android-Launcher-Icons (alle mipmap-Dichten,
inkl. adaptivem Icon) generiert — **nicht** die einzelnen PNGs in `android/.../res/`
von Hand bearbeiten.

## Dateien

- `icon.png` — Quell-Logo, **1024×1024 px**, quadratisch. Hintergrund wird beim
  Generieren weiß hinterlegt (`--iconBackgroundColor`), damit das adaptive Icon
  auf jedem Launcher sauber aussieht.

## Neu generieren

```bash
npm run assets          # ruft capacitor-assets generate --android
npx cap sync android    # übernimmt die Icons ins android-Projekt
```

`npm run assets` holt `@capacitor/assets` bei Bedarf über npx; es muss nicht fest
installiert sein.

## Hinweis adaptives Icon

Android maskiert das Icon (Kreis/Squircle) und beschneidet die Ecken. Motive
sollten daher nicht bis in die Ecken reichen — rund 15–20 % Rand einplanen.
Der Generator skaliert das Logo für den adaptiven Vordergrund automatisch leicht
ein; reicht das Motiv trotzdem zu weit nach außen, `icon.png` mit mehr Rand
exportieren.
