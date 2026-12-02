# 2ndCare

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
| Chiamata rapida ai familiari (foto grandi) | 1 | Rubrica curata dal caregiver |
| Promemoria farmaci e appuntamenti | 1 | Locali, con sveglia anche a schermo spento |
| Pulsante SOS | 1 | Chiamata + notifica ai contatti |
| Videochiamata semplificata | 2 | WebRTC, senza account |
| Pannello caregiver (web) | 2 | Stato dispositivo, configurazione remota |
| Rilevamento cadute | 3 | Solo se l'hardware lo consente |

---

## Hardware supportato

2ndCare è progettato **per l'hardware peggiore**, non per il migliore. Se gira su un Fire 7
da 1 GB di RAM, gira ovunque.

| Vincolo | Valore target |
|---|---|
| RAM | **1 GB** (minimo assoluto), 2 GB consigliati |
| Android | **7.0 (API 24)** e superiori |
| CPU | ARMv7 / ARM64, anche dual-core |
| Storage libero | ≥ 300 MB |
| Schermo | 7"–10", 1024×600 accettato |
| Google Play Services | **non richiesti** (assenti su Fire OS) |

### Matrice Amazon Fire OS

| Fire OS | Base Android | API | Supportato |
|---|---|---|---|
| Fire OS 5 | Android 5.1 | 22 | ❌ sotto `minSdk` (vedi nota) |
| Fire OS 6 | Android 7.1.2 | 25 | ✅ |
| Fire OS 7 | Android 9 | 28 | ✅ |
| Fire OS 8 | Android 11 | 30 | ✅ |

> **Nota di architettura.** Il target dichiarato è Android 7.0 (API 24), ma i tablet Fire più
> diffusi sul mercato dell'usato (Fire 7 5ª–7ª gen) montano **Fire OS 5 = Android 5.1 (API 22)**.
> Se la copertura di questi dispositivi diventa un requisito, valutare un `minSdk 21/22` con
> guardie runtime sulle API: è una decisione tracciata in `docs/adr/`, non da prendere in autonomia.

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

**Fase 0 — Bootstrap.** Il repository contiene la struttura, le linee guida tecniche e la
licenza. Nessun codice applicativo è ancora presente: le cartelle `android-launcher/` e
`caregiver-web/` sono segnaposto intenzionali.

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

- Leggi [`AGENTS.md`](AGENTS.md) prima di scrivere codice: contiene i vincoli tecnici.
- Apri una *issue* per proporre una funzione o segnalare un dispositivo non supportato.
- I test su hardware reale (soprattutto Fire OS) valgono più di cento righe di codice.

## Licenza

Distribuito sotto **GNU General Public License v3.0**. Vedi [`LICENSE`](LICENSE).

Chi ridistribuisce 2ndCare — anche preinstallato su un dispositivo venduto — deve
rilasciare il codice sorgente delle modifiche. Il software resta libero, per sempre.
