# ADR-006 — Ritorno a 2ndCare a fine chiamata e rinforzo suoneria per ipoacusia

- **Stato:** accettata
- **Data:** 2026-12-04
- **Contesto:** Fase 1, integrazione con Linphone 4.3.1 su Fire OS 5 (API 22)

## Contesto

L'ispezione con `dumpsys window windows` sul Fire 7 reale ha mostrato che:

- durante una chiamata Linphone mostra `org.linphone.call.CallActivity`, preceduta da
  `CallIncomingActivity` o `CallOutgoingActivity` nelle fasi di arrivo e uscita;
- quando la chiamata termina — anche se chiude l'interlocutore remoto — Linphone chiude
  `CallActivity` e passa a `org.linphone.dialer.DialerActivity`, dove resta bloccato;
- Home Guard non può riportare 2ndCare davanti in quel momento, perché la regola attuale
  reagisce solo ai launcher e deve continuare a ignorare Linphone durante la chiamata.

Inoltre l'altoparlante del Fire 7 è debole e la suoneria di sistema può mancare o essere
quasi inudibile. Un anziano ipoacusico può non accorgersi di una chiamata in arrivo.

## Decisione

1. **Ritorno automatico.** `HomeGuardService` osserva anche le finestre di `org.linphone`.
   Una macchina a stati pura (`PostCallNavigator`) riconosce il passaggio
   `org.linphone.call.*` → schermata Linphone non di chiamata (tipicamente
   `DialerActivity`) e chiede il ritorno a `HomeActivity` dopo un debounce di **300 ms**.
   Se durante il debounce ricompare `org.linphone.call.*`, il ritorno viene annullato: evita
   falsi rientri nelle transizioni interne del client. Con la pausa caregiver attiva
   (`kioskPausedUntil`) il ritorno non avviene mai.
2. **Rinforzo suoneria.** Un flag caregiver, spento di default e salvato subito in
   `SharedPreferences` dietro `AppPreferences`, abilita `HearingBoostController`. Alla
   comparsa di `CallIncomingActivity` (o di un nome che contiene `Incoming`) oppure di una
   notifica di `org.linphone` quando non si è già in `CallActivity`, il servizio avvia
   `IncomingCallAlarmPlayer`: porta al massimo `STREAM_ALARM`, `STREAM_MUSIC`,
   `STREAM_RING` e `STREAM_VOICE_CALL`, poi ripete un tono acuto con
   `ToneGenerator(STREAM_ALARM, 100)` ogni 1,5 s. Il segnale si ferma subito su
   `CallActivity`, sul dialer, al rientro in 2ndCare, alla disattivazione del flag e alla
   distruzione del servizio; un timeout di sicurezza di **45 s** lo interrompe comunque.
   Per 10 s dopo la fine di una chiamata le notifiche di Linphone sono ignorate: la
   notifica di "chiamata persa" non deve far ripartire il segnale mentre l'anziano è già
   tornato in 2ndCare.

## Perché questa forma

- **Logica pura e testabile.** `PostCallNavigator` e `HearingBoostController` non importano
  Android: il tempo entra come parametro e i test JVM coprono transizioni, debounce, pausa
  caregiver, notifica, risposta, fine chiamata e timeout senza device.
- **Nessuna nuova dipendenza.** Solo `AccessibilityService`, `Handler`, `ToneGenerator` e
  `AudioManager`, già nel framework. L'APK resta sotto budget.
- **Privacy invariata.** Il servizio continua a non leggere il contenuto delle finestre
  (`canRetrieveWindowContent=false`); delle notifiche usa solo il package, non il testo.
- **Nessun controllo sul client.** 2ndCare non risponde né riaggancia: osserva le Activity
  pubbliche di Linphone. Se una versione futura cambia i nomi, il comportamento peggiora in
  modo sicuro (nessun ritorno forzato) invece di causare un crash.

## Alternative scartate

- **Ritorno immediato al primo evento non-call.** Interrompe le transizioni interne
  `CallIncomingActivity` → `CallActivity`; per questo serve il debounce cancellabile.
- **`ActivityManager.getRunningTasks` o polling.** Richiede permessi/API deprecate, consuma
  batteria e non è più affidabile sulle versioni moderne.
- **Suoneria con `Ringtone` o file audio.** Su Fire OS 5 i file di sistema possono mancare;
  `ToneGenerator` sul canale sveglia è più prevedibile e non aggiunge asset all'APK.
- **Notifica persistente di Linphone come unico innesco.** Non arriva in tutti i casi e non
  copre lo schermo acceso; la finestra `CallIncomingActivity` resta il segnale principale.

## Limiti noti

- I nomi delle Activity sono quelli di **Linphone 4.3.1** (`org.linphone`, versionCode 4310).
  Un aggiornamento del client può richiedere un ritocco a `LinphoneScreens`.
- Il tono sul canale sveglia può essere attenuato da Non disturbare o da una policy del
  dispositivo; 2ndCare non può garantirlo.
- Il flag è locale e non sincronizzato: è una scelta offline-first coerente con ADR-002.
- Il ritorno automatico non distingue una chiamata persa da una rifiutata: in entrambi i
  casi Linphone mostra il dialer e 2ndCare torna davanti. È il comportamento desiderato.
