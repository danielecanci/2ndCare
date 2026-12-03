# ADR-004 — Kiosk su Fire OS 5 senza root: launcher unico e Home Guard

- **Stato:** accettato
- **Data:** 2026-12-03
- **Decisori:** maintainer del progetto
- **Nasce da:** Sprint 1, punto 7 (kiosk) sul dispositivo di riferimento Fire 7 7ª gen

## Contesto

Il dispositivo deve essere mono-funzione: l'anziano non deve poter uscire per errore.
`AGENTS.md` §9 indica tre livelli, in ordine di preferenza:

1. **device owner** (`DevicePolicyManager`) con `setLockTaskPackages()`;
2. **lock task allowlisted** con `startLockTask()`;
3. **launcher predefinito** con intent `HOME`.

Sul Fire 7 7ª gen (Fire OS 5 / API 22) i primi due livelli non sono disponibili senza
intervento invasivo:

- il **device owner** richiede un factory reset e un dispositivo senza account; è la via più
  solida ma costosa per chi ha già configurato il tablet;
- **lock task** funziona solo se il package è nella allowlist di sistema, e su Fire OS
  normalmente non lo è.

Il livello 3 da solo non basta: 2ndCare è il launcher predefinito, ma il tasto Home continua
a poter aprire il launcher Amazon. Il test hardware della PR #13 ha provato a disabilitare
`com.amazon.firelauncher` da ADB **senza root**, con questi esiti:

- `pm disable-user --user 0 com.amazon.firelauncher` → `SecurityException: Permission Denial`;
- `pm hide com.amazon.firelauncher` → `new hidden state: false`;
- `pm set-home-activity` → non esiste su API 22.

Il pacchetto è protetto: non è un problema di sintassi e non esiste un comando ADB affidabile
per sostituire il launcher su questa versione di Fire OS.

## Decisione

1. **HomeActivity è il launcher predefinito** e resta `singleTask`, `clearTaskOnLaunch`,
   `stateNotNeeded` e `excludeFromRecents`. Non viene creato un secondo task.
2. **Il tasto Indietro non chiude la home.** Un `OnBackPressedCallback` sempre attivo
   intercetta il gesto: chiude l'overlay del numero o annulla il countdown SOS, altrimenti
   non fa nulla. L'unica uscita è la sequenza a 5 tap più PIN.
3. **`onNewIntent` e `onWindowFocusChanged` sono usati come rete di sicurezza.** Quando la
   home torna in primo piano chiude la schermata del numero rimasta aperta e, tramite
   `SystemPanels`, richiama `StatusBarManager.collapsePanels()` per chiudere la tendina di
   sistema. Non esiste un'API pubblica: la chiamata passa da reflection, richiede il
   permesso **normale** `EXPAND_STATUS_BAR` (nessun prompt, nessun accesso a dati) e sotto
   API 31 è best effort. Viene tentata **solo se 2ndCare è davvero il launcher predefinito**:
   durante la scelta del launcher il dialogo di sistema deve restare visibile.
4. **Il tasto Home è intercettato da `HomeGuardService`**, un `AccessibilityService`
   minimale:
   - ascolta solo `TYPE_WINDOW_STATE_CHANGED`;
   - `canRetrieveWindowContent=false`: legge soltanto il package in primo piano, mai il
     contenuto delle schermate;
   - se il package è un launcher di sistema (Fire launcher o un altro launcher installato)
     riapre `HomeActivity` con `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_REORDER_TO_FRONT`;
   - ha un debounce di 500 ms per non avviare più activity sullo stesso evento;
   - non fa rete e non usa Google Play Services.
5. **Il caregiver può uscire temporaneamente.** Il pulsante *Esci temporaneamente da
   2ndCare* mette Home Guard in pausa per **5 minuti** e apre il launcher Amazon o le
   Impostazioni. La pausa è un timestamp in `SharedPreferences`, quindi sopravvive anche a
   un riavvio; finisce quando si rientra nella home o dopo 5 minuti. Allo scadere, se il
   tablet è ancora su un launcher, Home Guard riporta 2ndCare davanti da solo.
6. **La configurazione è sul tablet.** La schermata caregiver mostra lo stato di Home Guard
   e un pulsante che apre `Settings.ACTION_ACCESSIBILITY_SETTINGS`; non serve ADB né PC.
7. **Device owner e lock task restano la strada futura** per i dispositivi nuovi o dopo un
   factory reset. Il receiver richiesto non esiste ancora e non viene simulato.

## Conseguenze

### Positive

- Funziona sul dispositivo di riferimento **senza root e senza factory reset**.
- Home e Indietro non portano più al launcher Amazon: il tablet resta su 2ndCare.
- La configurazione iniziale è di pochi tocchi e non richiede un PC.
- L'uscita per manutenzione è esplicita, protetta e reversibile: il kiosk non è una gabbia.
- Il servizio non legge il contenuto delle schermate e non ha accesso alla rete.
- Nessuna nuova dipendenza e nessun SDK di terze parti; un solo permesso **normale**,
  `EXPAND_STATUS_BAR`, che non dà accesso a dati e non richiede prompt.

### Negative / costi

- **Il servizio va attivato a mano** in Accessibilità. Se il caregiver lo disattiva, il tasto
  Home torna al launcher Amazon: lo stato nella schermata caregiver serve proprio a
  accorgersene.
- **Non è un kiosk completo.** Su API 22, senza device owner, la barra di stato, le
  Impostazioni e il pannello notifiche restano raggiungibili con gesti di sistema. La
  chiusura della tendina è un *best effort*, non un blocco.
- **La chiusura della tendina usa un'API nascosta** (`StatusBarManager.collapsePanels()`)
  via reflection. Su Android 12+ le API nascoste sono limitate: lì la chiamata è un no-op
  e il codice non deve contare su di essa per la sicurezza.
- **Home Guard dipende dall'accessibilità di sistema.** Se Fire OS termina o disabilita il
  servizio, il blocco del tasto Home decade; non c'è modo di auto-riattivarlo senza root.
- **La pausa di 5 minuti è un compromesso.** Se il caregiver esce e non rientra, dopo la
  scadenza il tablet può restare sul launcher Amazon finché qualcuno non preme Home.
- **Il ritorno in primo piano non è istantaneo.** Premendo Home il launcher Amazon resta
  visibile per **circa 2–3 secondi**, poi Home Guard riporta 2ndCare davanti. È il ritardo
  standard di Android 5.1 per il rilancio di un'activity dopo la pressione del tasto Home,
  non un'attesa introdotta da 2ndCare; il debounce del servizio aggiunge al massimo 500 ms.
  Su Android più recenti il comportamento può essere più rapido.

## Verifica sul dispositivo

Tutti gli 8 punti della checklist della PR #13 sono stati provati sul **Fire 7 7ª gen reale**
(Fire OS 5.6 / Android 5.1 / API 22, senza root), con l'APK della run CI `47131290758`:

| # | Verifica | Esito |
|---|---|---|
| 1 | Caregiver → **Apri Accessibilità** → attivazione di *2ndCare Home Guard* | ✅ |
| 2 | Stato **2ndCare Home Guard: attivo** nella schermata caregiver | ✅ |
| 3 | Tasto Home: 2ndCare torna in primo piano da solo (launcher Amazon visibile ~2–3 s) | ✅ |
| 4 | Indietro sulla griglia principale: bloccato, non esce dall'app | ✅ |
| 5 | Indietro durante countdown SOS o schermata numero: annulla/chiude, non esce | ✅ |
| 6 | Tendina di sistema: si chiude tornando sulla home | ✅ |
| 7 | *Esci temporaneamente*: apre il launcher Amazon / Impostazioni senza rientrare subito | ✅ |
| 8 | Pausa: rientro prima dei 5 minuti la termina subito; alla scadenza 2ndCare torna davanti. Disattivando Home Guard da Accessibilità il tasto Home torna al launcher Amazon | ✅ |

Nessun crash. Il comportamento del punto 8 conferma che la pausa non è una via di fuga
permanente: allo scadere il dispositivo rientra da solo nel kiosk.

## Alternative scartate

- **Disabilitare il launcher Amazon via ADB** — provato sul Fire 7: `pm disable-user` viene
  respinto con `SecurityException`, `pm hide` non cambia lo stato e `pm set-home-activity`
  non esiste su API 22. Non è una via percorribile senza root.
- **Device owner come unica via** — richiede factory reset e un tablet senza account:
  esclude proprio gli utenti che hanno già un Fire in casa.
- **`startLockTask()` senza allowlist** — su Fire OS il sistema lo rifiuta o lo trasforma in
  un lock task non persistente; non è affidabile.
- **Disabilitare la barra di stato o le Impostazioni via ADB** — su Fire OS 5 richiede
  permessi che lo shell non ha o hack fragili, e rende il ripristino più difficile.
- **Un watchdog che rilancia la home a intervalli** — consuma batteria/CPU su un dispositivo
  da 1 GB e non reagisce al singolo evento di Home; l'`AccessibilityService` è più preciso.
- **Filtrare per nome del launcher nel codice** — il comportamento dipende dall'elenco dei
  launcher installati, non solo dal package Amazon: la stessa logica vale su altri tablet.

## Riferimenti

- `AGENTS.md` §9 (modalità chiosco e ciclo di vita)
- `docs/provisioning.md` §3 e §5.1
- `ui/HomeActivity.kt` (back, `onNewIntent`, `onWindowFocusChanged`)
- `kiosk/HomeGuardService.kt` (servizio di accessibilità)
- `kiosk/HomeGuardPolicy.kt` (decisione pura, coperta da test)
- `kiosk/SystemPanels.kt` (chiusura best effort della tendina)
- `ui/CaregiverActivity.kt` (stato Home Guard, Accessibilità, uscita temporanea)
- `memory.md` §7 (sessioni 9 e 10), §8 (prossimi passi)
