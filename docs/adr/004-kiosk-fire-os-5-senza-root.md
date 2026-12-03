# ADR-004 — Kiosk su Fire OS 5 senza root: launcher unico e blocco del launcher Amazon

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

Il launcher Amazon (`com.amazon.firelauncher`) è invece disabilitabile per l'utente tramite
ADB, **senza root**. Una volta disabilitato, l'unico handler dell'intent `HOME` resta
2ndCare, che è già dichiarato come launcher e `singleTask`.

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
4. **Il caregiver ha un'uscita esplicita** nella schermata di gestione: *Esci temporaneamente
   da 2ndCare* apre il launcher Amazon se disponibile, altrimenti le Impostazioni. L'azione
   è protetta dal PIN e chiede conferma.
5. **Il provisioning usa ADB**, non root: `pm disable-user --user 0 com.amazon.firelauncher`
   con fallback `pm hide`, e i comandi di ripristino sono documentati in
   `docs/provisioning.md` §5.1.
6. **Device owner e lock task restano la strada futura** per i dispositivi nuovi o dopo un
   factory reset. Il receiver richiesto non esiste ancora e non viene simulato.

## Conseguenze

### Positive

- Funziona sul dispositivo di riferimento **senza root e senza factory reset**.
- Home e Indietro non portano più al launcher Amazon: il tablet resta su 2ndCare.
- L'uscita per manutenzione è esplicita, protetta e reversibile: il kiosk non è una gabbia.
- Il provisioning è una sequenza ADB copiabile, ripetibile e documentata.
- Nessuna nuova dipendenza e nessun SDK di terze parti; un solo permesso **normale**,
  `EXPAND_STATUS_BAR`, che non dà accesso a dati e non richiede prompt.

### Negative / costi

- **Non è un kiosk completo.** Su API 22, senza device owner, la barra di stato, le
  Impostazioni e il pannello notifiche restano raggiungibili con gesti di sistema. La
  chiusura della tendina è un *best effort*, non un blocco.
- **La chiusura della tendina usa un'API nascosta** (`StatusBarManager.collapsePanels()`)
  via reflection. Su Android 12+ le API nascoste sono limitate: lì la chiamata è un no-op
  e il codice non deve contare su di essa per la sicurezza.
- Disabilitare il launcher Amazon è una modifica **fuori dall'app**: un aggiornamento di
  Fire OS può riabilitarla e va riapplicata.
- Se il tablet resta senza un handler `HOME` (per esempio 2ndCare disinstallata), serve ADB
  per riabilitare il launcher Amazon.
- L'uscita temporanea apre il launcher di sistema: finché il caregiver non riapre 2ndCare,
  l'anziano vede un'interfaccia che non conosce. È un'operazione da fare a dispositivo
  sotto controllo.
- La verifica sul Fire 7 reale è ancora da fare: questa ADR descrive il comportamento
  implementato, non un esito misurato.

## Alternative scartate

- **Device owner come unica via** — richiede factory reset e un tablet senza account:
  esclude proprio gli utenti che hanno già un Fire in casa.
- **`startLockTask()` senza allowlist** — su Fire OS il sistema lo rifiuta o lo trasforma in
  un lock task non persistente; non è affidabile.
- **Disabilitare la barra di stato o le Impostazioni via ADB** — su Fire OS 5 richiede
  permessi che lo shell non ha o hack fragili, e rende il ripristino più difficile.
- **Un watchdog che rilancia la home** — utile in futuro, ma da solo non impedisce l'uscita
  e consuma batteria/CPU su un dispositivo da 1 GB.
- **Filtrare per nome del launcher nel codice** — il comportamento deve dipendere
  dall'intent `HOME`, non dal package Amazon: la stessa logica vale su altri tablet.

## Riferimenti

- `AGENTS.md` §9 (modalità chiosco e ciclo di vita)
- `docs/provisioning.md` §3 e §5.1
- `ui/HomeActivity.kt` (back, `onNewIntent`, `onWindowFocusChanged`)
- `kiosk/SystemPanels.kt` (chiusura best effort della tendina)
- `ui/CaregiverActivity.kt` (uscita temporanea)
- `memory.md` §7 (sessione 9), §8 (prossimi passi)
