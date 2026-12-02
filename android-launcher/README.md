# android-launcher

App Kotlin che trasforma il tablet in una postazione di assistenza dedicata.
È il cuore della Fase 1.

## Requisiti

| Strumento | Versione |
|---|---|
| JDK | **17** (obbligatorio per AGP 8.x) |
| Android SDK Platform | 34 |
| Android Studio | Ladybug o successivo (consigliato) |
| Gradle | **non serve installarlo**: c'è il wrapper (8.7) |

`compileSdk = 34`, `targetSdk = 34`, **`minSdk = 21`** (vedi
[`../docs/adr/001-minsdk-21.md`](../docs/adr/001-minsdk-21.md)).

## Build

```bash
cd android-launcher

# debug
./gradlew assembleDebug

# release (R8 full mode + shrinkResources)
./gradlew assembleRelease

# controlli
./gradlew lint
./gradlew test
```

Su Windows usare `gradlew.bat`.

L'APK finisce in `app/build/outputs/apk/<variante>/`.

## Installazione sul Fire 7

Il tablet non ha Play Store: si installa via ADB.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

La procedura completa (debugging, launcher predefinito, modalità chiosco) è in
[`../docs/provisioning.md`](../docs/provisioning.md).

## Struttura

```
app/src/main/java/org/secondcare/launcher/
├── SecondCareApp.kt   # Application: inizializza Graph
├── core/              # Graph (DI manuale), utility
└── ui/                # HomeActivity
```

Le cartelle `domain/`, `data/`, `service/` e `kiosk/` previste da `AGENTS.md` §7
verranno create quando ci sarà codice da metterci: non aggiungere package vuoti.

## Stato

Scheletro compilabile: una `HomeActivity` con tre azioni segnaposto, tema ad alto
contrasto, icone launcher PNG (obbligatorie sotto API 26). Nessuna funzionalità reale.
