# 2ndCare

[![CI](https://github.com/danielecanci/2ndCare/actions/workflows/ci.yml/badge.svg)](https://github.com/danielecanci/2ndCare/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/license-GPLv3-blue.svg)](LICENSE)
[![minSdk 21](https://img.shields.io/badge/minSdk-21-informational.svg)](docs/adr/001-minsdk-21.md)
[![Status: alpha](https://img.shields.io/badge/status-alpha-orange.svg)](#stato-del-progetto)

> **Un secondo sguardo. Una seconda vita.**
> Trasformiamo smartphone e tablet dismessi in dispositivi di assistenza per anziani.

2ndCare è un progetto **no-profit e open source** che dà una seconda vita all'hardware che
tutti abbiamo in un cassetto: vecchi telefoni Android, tablet economici e — soprattutto —
i tablet **Amazon Fire**, spesso abbandonati perché lenti o privi di aggiornamenti.

Il risultato è una postazione fissa, semplice e a prova di errore che permette a una persona
anziana di **chiamare, farsi chiamare, ricevere promemoria e chiedere aiuto con un solo tocco**,
e a un familiare di **sapere che tutto funziona** senza dover configurare nulla ogni giorno.

Nessun abbonamento. Nessun account obbligatorio. Nessun dato venduto.
Solo software libero su hardware che altrimenti diventerebbe rifiuto elettronico.

---

## Il problema

- In Italia ci sono **oltre 14 milioni di persone over 65** e una quota crescente vive sola.
- Un telefono moderno è, per molte di loro, **troppo complesso**: notifiche, gesture, account, aggiornamenti.
- I tablet Fire e gli smartphone di 5–8 anni fa sono **perfettamente in grado** di fare videochiamate e promemoria,
  ma il software attuale li rende inutilizzabili.
- Le soluzioni commerciali di teleassistenza costano **30–60 €/mese** e chiudono i dati in un silo proprietario.

## La soluzione

Un'app Android (**launcher dedicato**) che prende il controllo del dispositivo e lo riduce
all'essenziale: pochi pulsanti enormi, nessuna via d'uscita accidentale, riavvio automatico,
funzionamento anche offline per le funzioni locali.

| Funzione | Fase | Note |
|---|---|---|
| Chiamata rapida ai familiari (foto grandi) | 1 | Rubrica curata dal caregiver; su Wi-Fi tramite client SIP esterno |
| Promemoria farmaci e appuntamenti | 1 | Locali, con sveglia anche a schermo spento |
| Pulsante SOS | 1 | Chiamata + notifica ai contatti |
| Videochiamata semplificata | 2 | WebRTC integrato, senza account; oggi possibile via client SIP esterno |
| Pannello caregiver (web) | 2 | Stato dispositivo, configurazione remota |
| Rilevamento cadute | 3 | Solo se l'hardware lo consente |

---

## Hardware supportato

2ndCare è progettato **per l'hardware peggiore**, non per il migliore. Se gira su un Fire 7
da 1 GB di RAM, gira ovunque.

| Vincolo | Valore target |
|---|---|
| RAM | **1 GB** (minimo assoluto), 2 GB consigliati |
| Android | **5.0 (API 21)** e superiori |
| CPU | ARMv7 / ARM64, anche dual-core |
| Storage libero | ≥ 300 MB |
| Schermo | 7"–10", 1024×600 accettato |
| Google Play Services | **non richiesti** (assenti su Fire OS) |

### Matrice Amazon Fire OS

| Fire OS | Base Android | API | Supportato |
|---|---|---|---|
| Fire OS 5 | Android 5.1 | 22 | ✅ **dispositivo di test** |
| Fire OS 6 | Android 7.1.2 | 25 | ✅ |
| Fire OS 7 | Android 9 | 28 | ✅ |
| Fire OS 8 | Android 11 | 30 | ✅ |

> **Dispositivo di riferimento:** Amazon **Fire 7 (7ª generazione, 2017)** — 1 GB di RAM,
> 1024×600, Fire OS 5.6 su Android 5.1. È il banco di prova reale del progetto: se una
> funzione gira lì, gira ovunque. La scelta di `minSdk 21` che lo rende possibile è
> documentata in [`docs/adr/001-minsdk-21.md`](docs/adr/001-minsdk-21.md).

---

## Struttura del repository

```
2ndCare/
├── AGENTS.md            # Regole operative per gli agenti AI (OpenCode)
├── android-launcher/    # App Kotlin per il dispositivo dell'anziano
├── caregiver-web/       # Pannello web per familiari e caregiver (Fase 2)
├── docs/                # Diagrammi, ADR e documentazione
├── LICENSE              # GNU General Public License v3.0
└── README.md
```

## Stato del progetto

**Fase 1 — avviata.** Il repository contiene:

- lo scheletro Gradle/Kotlin compilabile di `android-launcher/` (Kotlin 1.9, AGP 8.5,
  `minSdk 21`, R8 full mode, desugaring, ViewBinding, DI manuale);
- una home ad alto contrasto con griglia di contatti (foto o iniziale, massimo 5) più la
  tessera SOS, e chiamata a un tocco tramite `ACTION_DIAL` **solo se il dispositivo ha un
  modulo telefonico**; senza modulo telefonico (Fire 7 solo Wi-Fi) mostra il numero in grande
  invece di aprire Skype;
- un SOS con doppia conferma (pressione 2 s + countdown 3 s annullabile) che chiama il
  contatto di emergenza scelto; senza telefono o SIM mostra nome e numero in grande, con
  beep e annuncio per TalkBack;
- una schermata caregiver raggiungibile con 5 tap nell'angolo e protetta da PIN, per
  aggiungere e rimuovere contatti con foto, scegliere i contatti di emergenza e concedere
  `CALL_PHONE`;
- una modalità kiosk di base: il tasto Indietro non chiude la home, il tasto Home viene
  intercettato da **2ndCare Home Guard** (servizio di accessibilità che osserva solo il
  package in primo piano) e il caregiver ha un'uscita temporanea protetta dal PIN;
- le **chiamate Wi-Fi senza SIM** tramite Linphone 4.3.1 installato a parte: indirizzo SIP
  opzionale per contatto, avvio diretto da contatto e da SOS, con fallback a nome e numero
  quando client, rete o indirizzo non sono disponibili (integrazione sperimentale, vedi
  [`docs/adr/005-chiamate-wifi-senza-sim.md`](docs/adr/005-chiamate-wifi-senza-sim.md));
- il **ritorno automatico a 2ndCare** quando una chiamata Linphone termina e il client
  resta sul dialer, più il **rinforzo suoneria per ipoacusia** attivabile dal caregiver:
  segnale acuto sul canale sveglia, fermato su risposta o fine chiamata e comunque dopo
  45 secondi (vedi
  [`docs/adr/006-ritorno-chiamata-e-rinforzo-suoneria.md`](docs/adr/006-ritorno-chiamata-e-rinforzo-suoneria.md));
- la documentazione di provisioning per il Fire 7 7ª gen, incluse le impostazioni audio,
  trasporto e codec del client SIP.

`caregiver-web/` resta un segnaposto intenzionale fino alla Fase 2.

**Verificato su hardware reale:** installazione, avvio, rotazione, font al 200%, VoiceView
e riavvio su **Amazon Fire 7 7ª gen con Fire OS 5** — nessun crash, avvio a freddo 1623 ms
in build debug e **473–925 ms in build release** (R8 full mode, APK da circa 1 MB, PSS 20 MB
con rubrica vuota). Il dispositivo di riferimento è supportato davvero, non solo sulla carta.
Griglia contatti, foto, PIN caregiver e persistenza dopo il riavvio sono stati verificati sul
Fire 7 reale (PR #10). Anche l'SOS è stato verificato sullo stesso dispositivo (PR #11):
pressione di 2 secondi, countdown annullabile e, senza modulo telefonico, nome e numero in
grande con beep al posto del dialer. La modalità kiosk è verificata sullo stesso Fire 7
(PR #13): tutti gli 8 punti della checklist passano; premendo Home il launcher Amazon resta
visibile per **circa 2–3 secondi**, poi 2ndCare torna in primo piano da solo (ritardo standard
di Android 5.1, non dell'app). Anche le **chiamate Wi-Fi** sono state verificate sullo stesso
Fire 7 (PR #14) con Linphone 4.3.1: audio e video bidirezionali, avvio diretto da contatto e
da SOS, Home Guard che non interrompe la conversazione e ritorno pulito a 2ndCare. Servono
trasporto, cifratura media e codec allineati tra i due client per evitare l'errore SIP 488;
per l'altoparlante debole del tablet il guadagno di riproduzione di Linphone va a +10/+15 dB
(dettagli in `docs/adr/005-chiamate-wifi-senza-sim.md`).

### Build rapida

```bash
cd android-launcher
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Serve **JDK 17** e Android SDK 34. Dettagli in [`android-launcher/README.md`](android-launcher/README.md)
e [`docs/provisioning.md`](docs/provisioning.md).

## Principi non negoziabili

1. **Semplicità prima di tutto.** Ogni schermata deve essere comprensibile senza spiegazioni.
2. **Nessuna dipendenza da Google Play Services.** Su Fire OS non esistono.
3. **Offline-first.** Le funzioni di base devono funzionare senza rete.
4. **Privacy by design.** I dati restano sul dispositivo o su un server scelto dalla famiglia.
5. **Leggerezza misurabile.** Ogni megabyte e ogni millisecondo vanno giustificati.
6. **Nessun hardware nuovo.** Se serve comprare qualcosa, il progetto ha fallito.

## Come contribuire

Il progetto è aperto a sviluppatori Android, designer dell'accessibilità, geriatri,
assistenti sociali e familiari che vogliono raccontare un caso d'uso reale.

- Leggi [`CONTRIBUTING.md`](CONTRIBUTING.md) per setup, build e stile del codice.
- Leggi [`AGENTS.md`](AGENTS.md) prima di scrivere codice: contiene i vincoli tecnici.
- Apri una *issue* per proporre una funzione o segnalare un dispositivo non supportato.
  Se hai provato l'app su un dispositivo, usa il template **Rapporto hardware**: anche un
  "non si installa" è un dato utile.
- I test su hardware reale (soprattutto Fire OS) valgono più di cento righe di codice.

Per problemi di sicurezza **non** aprire una issue pubblica: vedi [`SECURITY.md`](SECURITY.md).

## Licenza

Distribuito sotto **GNU General Public License v3.0**. Vedi [`LICENSE`](LICENSE).

Chi ridistribuisce 2ndCare — anche preinstallato su un dispositivo venduto — deve
rilasciare il codice sorgente delle modifiche. Il software resta libero, per sempre.
