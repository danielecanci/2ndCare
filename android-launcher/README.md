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
├── core/              # Graph, Result, Limits, TapCounter, SOS, audio chiamata
├── domain/            # Contact, EmergencyContacts (modelli puri)
├── data/              # repository JSON, foto, PIN, preferenze
├── kiosk/             # Home Guard, chiusura tendina
└── ui/                # HomeActivity, CaregiverActivity, PhotoCache
```

Il package `service/` previsto da `AGENTS.md` §7 verrà creato quando ci sarà codice da
metterci: non aggiungere package vuoti.

## Stato

Fase 1 in corso. La home mostra una griglia con la tessera SOS e al massimo 5 contatti, con
foto o iniziale, e chiama con un tocco tramite `ACTION_DIAL` solo se il dispositivo dichiara
`FEATURE_TELEPHONY`. L'SOS richiede una pressione di 2 secondi e un countdown di 3 secondi
annullabile; senza modulo telefonico o SIM mostra nome e numero in grande, con beep e annuncio
per TalkBack, invece di aprire Skype (vedi `docs/adr/003-dialer-solo-con-telefonia.md`). La
schermata del caregiver si apre con 5 tap nell'angolo in basso a destra e un PIN, e permette di
aggiungere o rimuovere contatti con foto, scegliere i contatti di emergenza e concedere
`CALL_PHONE`. Se il contatto ha un indirizzo SIP e il client **Linphone 4.3.1** è installato,
il tocco avvia la chiamata Wi-Fi anche senza modulo telefonico; altrimenti resta il fallback
con nome e numero (vedi `docs/adr/005-chiamate-wifi-senza-sim.md`). Prima di ogni chiamata
l'app porta al massimo i flussi audio di sistema. La modalità kiosk di base usa 2ndCare come
launcher dedicato: Indietro non chiude la home, **2ndCare Home Guard** intercetta il tasto
Home tramite accessibilità e il caregiver ha un'uscita temporanea (vedi
`docs/adr/004-kiosk-fire-os-5-senza-root.md`). I promemoria non esistono ancora. Griglia,
PIN, persistenza e SOS sono verificati sul Fire 7 reale (PR #10 e #11); anche Home Guard e il
kiosk sono verificati sullo stesso dispositivo (PR #13), con il ritorno in primo piano dopo
il tasto Home in ~2–3 s (ritardo standard di Android 5.1). Le chiamate e videochiamate Wi-Fi
sono verificate sul Fire 7 (PR #14).
