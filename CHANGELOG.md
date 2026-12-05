# Changelog

Tutti i cambiamenti rilevanti del progetto sono documentati qui.

Il formato segue [Keep a Changelog](https://keepachangelog.com/it/1.1.0/)
e il progetto aderisce a [Semantic Versioning](https://semver.org/lang/it/).

Il progetto è in **alpha**: l'API e il formato dei dati possono cambiare senza preavviso.

## [Unreleased]

### Verified

- Installazione, avvio, rotazione schermo, font di sistema al 200%, VoiceView e riavvio su
  **Amazon Fire 7 7ª generazione (Fire OS 5 / Android 5.1)**. Avvio a freddo 1623 ms in
  build debug, nessun crash. `minSdk 21` confermato sul dispositivo di riferimento.
- Griglia contatti, foto ridimensionate, accesso caregiver con PIN e persistenza dopo il
  riavvio verificati sul Fire 7 reale (PR #10): nessun crash.
- SOS verificato sul Fire 7 reale (PR #11, APK della run CI `47002287408`): pressione di 2 s,
  countdown annullabile, scadenza senza SIM con nome e numero in grande e beep, nessuna
  apertura di Skype; con VoiceView attivo l'hold viene saltato e parte il countdown.
- Modalità kiosk e **2ndCare Home Guard** verificate sul Fire 7 reale (PR #13, APK della run CI
  `47131290758`): tutti gli 8 punti della checklist passano, nessun crash. Premendo Home il
  launcher Amazon resta visibile per **circa 2–3 secondi**, poi 2ndCare torna in primo piano
  da solo: è il ritardo standard di Android 5.1 per il rilancio dopo il tasto Home, non
  un'attesa di 2ndCare. Anche la pausa del caregiver scade correttamente e il tablet rientra
  nel kiosk da solo.
- Build **release** (R8 full mode + `shrinkResources`) firmata con la chiave di debug e
  installata sul Fire 7 reale: APK **998 963 byte**, avvio a freddo **473–925 ms** e PSS
  **20,2 MB** con rubrica vuota. Tutti i budget di `AGENTS.md` §6 sono rispettati.
- **Chiamate e videochiamate Wi-Fi** verificate sul Fire 7 reale (PR #14) con **Linphone
  4.3.1** installato a parte: avvio diretto da un contatto e dalla scadenza dell'SOS, audio
  e video bidirezionali stabili su 1 GB di RAM, Home Guard che non interrompe la
  conversazione e ritorno pulito a 2ndCare a fine chiamata, con il kiosk ancora attivo.
  Per evitare l'errore **SIP 488** servono trasporto, cifratura media e codec allineati tra
  i due client; per l'altoparlante debole del tablet il guadagno di riproduzione di Linphone
  va a **+10/+15 dB**. Dettagli in `docs/adr/005-chiamate-wifi-senza-sim.md`.

### Added

- **Promemoria Medicine**: avvisi ricorrenti a un'ora fissa nei giorni scelti, con elenco
  nel pannello caregiver, interruttore attivo/spento, modifica ed eliminazione con conferma.
- **Appuntamenti e Visite**: avvisi una tantum con data, ora e preavviso (all'orario,
  30 minuti, 1 ora o 2 ore prima), ordinati cronologicamente e con conferma che li chiude
  definitivamente.
- **Schermata di allarme a tutto schermo** sopra il blocco: badge e colore distinti per
  medicina e appuntamento, testo grande ad alto contrasto, un solo pulsante "HO FATTO",
  voce TTS e, se richiesto, tono sul canale sveglia al 100% per l'ipoacusia. Senza conferma
  l'allarme tace dopo 2 minuti e si ripete dopo 5, al massimo 3 volte.
- **Persistenza separata e atomica** in `medications.json` e `appointments.json`, con
  schema versionato e rifiuto dei file corrotti. Le sveglie vengono ricalcolate dopo
  riavvio, cambio ora, cambio fuso e aggiornamento dell'APK.
- **Kiosk**: `ReminderAlarmActivity` è esplicitamente esclusa da Home Guard, così la home
  non può coprire un allarme attivo.
- `docs/adr/007-promemoria-medicine-e-appuntamenti.md`: scelte su `AlarmManager`, snooze,
  persistenza e comportamento sopra il keyguard.
- **Ritorno automatico a 2ndCare a fine chiamata Linphone**: `HomeGuardService` riconosce
  `org.linphone.call.*` e, quando il client passa al dialer (o a un'altra schermata non di
  chiamata), riapre la home dopo un debounce di 300 ms cancellabile. La pausa caregiver
  continua a impedire qualsiasi rientro forzato.
- **Rinforzo suoneria per ipoacusia**: flag nella schermata caregiver, spento di default e
  salvato subito. Con il flag attivo, una chiamata in arrivo su Linphone avvia un segnale
  acuto sul canale sveglia al massimo volume, ripetuto ogni 1,5 s e fermato subito su
  risposta, fine chiamata, rientro in 2ndCare o dopo un timeout di sicurezza di 45 s.
- `docs/adr/006-ritorno-chiamata-e-rinforzo-suoneria.md`: comportamento, alternative
  scartate e limiti dell'osservazione delle Activity di Linphone 4.3.1.
- Chiamate Wi-Fi senza SIM tramite **Linphone 4.3.1**: indirizzo SIP opzionale per contatto,
  compatibile con il JSON esistente, modificabile dalla schermata caregiver. Il piano di
  chiamata preferisce la SIM e usa il client solo con rete connessa, indirizzo valido e
  versione `4310` installata; altrimenti mostra nome e numero.
- `core/CallAudio.kt`: prima di ogni chiamata 2ndCare porta al massimo
  `STREAM_VOICE_CALL`, `STREAM_MUSIC` e `STREAM_RING`. Permesso normale
  `MODIFY_AUDIO_SETTINGS`, nessun prompt e nessun accesso a dati.
- `docs/adr/005-chiamate-wifi-senza-sim.md`: scelta del client esterno, limiti di sicurezza,
  configurazione verificata e checklist per un nuovo dispositivo.
- Rubrica contatti: griglia a 2 colonne (max 5 contatti + SOS), foto ridotte a 512 px con
  fallback sull'iniziale, nome a 24 sp, TalkBack "Chiama &lt;nome&gt;" (o "Mostra il numero
  di &lt;nome&gt;" su tablet senza telefono), chiamata con `ACTION_DIAL` solo se il
  dispositivo ha un modulo telefonico.
- Schermata caregiver protetta da PIN (PBKDF2-HMAC-SHA1, salt casuale, blocco dopo 5
  tentativi), raggiungibile con 5 tap nell'angolo; aggiunta e rimozione contatti con foto.
- Modello `Contact` e `ContactRepository`: rubrica persistita in `filesDir/contacts/contacts.json`,
  con scritture atomiche, versione dello schema e rifiuto esplicito dei file corrotti.
- SOS con doppia conferma: pressione di 2 secondi, countdown di 3 secondi annullabile e
  annuncio per TalkBack. Contatti di emergenza in ordine di preferenza, con fallback al
  primo contatto completo.
- Fallback senza telefonia: se il dispositivo non ha modulo telefonico, l'SOS e il tocco su
  un contatto mostrano nome e numero in grande, con beep e annuncio per TalkBack.
- Permesso `CALL_PHONE` richiesto dalla schermata caregiver; se manca, l'SOS apre il dialer
  (solo con modulo telefonico) o mostra il numero.
- Test unitari JVM su modello, codec, repository, PIN, campionamento foto, 5 tap, sequenza
  SOS, piano di chiamata, indirizzo SIP e Home Guard (90 test).
- Modalità kiosk di base: `HomeActivity` è il launcher dedicato (`singleTask`), il tasto
  Indietro non chiude la home, la tendina di sistema viene chiusa al ritorno del focus
  (best effort su API 21–30) e il caregiver ha un'uscita temporanea protetta dal PIN.
- **2ndCare Home Guard**: `AccessibilityService` minimale che osserva solo il package in
  primo piano e riporta 2ndCare davanti quando compare il launcher di sistema. Su Fire OS 5
  è l'unico modo senza root, perché il launcher Amazon non si può disabilitare via ADB. Dopo
  il tasto Home il ritorno in primo piano richiede ~2–3 s (comportamento standard di
  Android 5.1 / Fire OS 5).
- Schermata caregiver: stato di Home Guard, pulsante che apre le Impostazioni di
  Accessibilità e pausa quando si esce temporaneamente. La pausa finisce quando si rientra
  nella home o dopo 5 minuti; allo scadere, se il tablet è ancora sul launcher, Home Guard
  riporta 2ndCare davanti da solo.
- Permesso normale `EXPAND_STATUS_BAR`, usato solo per chiudere la tendina di sistema:
  nessun prompt e nessun accesso a dati.
- `ADR-002`: preferenze con `SharedPreferences` dietro wrapper, DataStore escluso.
- `ADR-003`: il dialer si apre solo sui dispositivi con `FEATURE_TELEPHONY`.
- `ADR-004`: kiosk su Fire OS 5 senza root, con launcher unico, Home Guard e uscita caregiver.

### Fixed

- Su Fire OS 5 un intent `tel:` veniva consegnato a Skype, preinstallato e dismesso, che si
  fermava sul login Microsoft. Ora senza modulo telefonico il dialer non viene aperto.

## [0.1.0] - 2026-12-02

Prima versione pubblica. Non è un'app utilizzabile: è lo scheletro verificabile su cui
costruire la Fase 1.

### Added

- Licenza GNU GPL v3.0.
- `AGENTS.md`: vincoli hardware, architettura, regole UI per anziani, budget di prestazioni.
- `docs/adr/001-minsdk-21.md`: motivazione del target Android 5.0 (Fire OS 5).
- `docs/provisioning.md`: procedura ADB e modalità chiosco per il Fire 7.
- Progetto Gradle 8.7 + AGP 8.5.2 + Kotlin 1.9.24, con wrapper incluso.
- `minSdk 21`, `targetSdk 34`, core library desugaring.
- R8 full mode e `shrinkResources` nella build di release.
- ViewBinding e dependency injection manuale tramite `object Graph`.
- `HomeActivity` come launcher, con tre azioni segnaposto.
- Palette ad alto contrasto (WCAG AAA) e touch target da 120 dp.
- Icone launcher PNG su cinque densità.
- Localizzazione italiano e inglese.
- CI GitHub Actions: build, lint, test e APK come artefatto.
- Workflow di release: APK allegato alle GitHub Releases.

### Known issues

- Le tre azioni della home non fanno nulla: mostrano "Funzione in arrivo".
- L'APK è firmato con la chiave di debug generata in CI: aggiornare un'installazione
  esistente richiede prima `adb uninstall org.secondcare.launcher`.
- Nessun test automatico oltre alla compilazione.

[Unreleased]: https://github.com/danielecanci/2ndCare/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/danielecanci/2ndCare/releases/tag/v0.1.0
