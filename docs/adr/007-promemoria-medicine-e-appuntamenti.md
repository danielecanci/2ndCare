# ADR-007 - Promemoria medicine e appuntamenti

- **Stato:** accettata
- **Data:** 2026-12-05
- **Contesto:** Fase 1, Fire OS 5 (API 22) e Android moderno fino ad API 34

## Contesto

L'anziano deve ricevere due tipi di avviso, entrambi affidabili anche a schermo bloccato:

1. **Medicine**: un promemoria ricorrente a un'ora fissa, in uno o più giorni della
   settimana, ripetuto ogni settimana.
2. **Appuntamenti e visite**: un avviso una tantum legato a una data e un'ora, con
   preavviso configurabile (all'orario, 30 minuti, 1 ora o 2 ore prima).

Il dispositivo di riferimento è un Fire 7 con Fire OS 5 (Android 5.1, API 22), senza Google
Play Services, con un altoparlante debole e un solo GB di RAM. Molti anziani hanno un lieve
deficit uditivo e possono non sentire una suoneria normale.

I vincoli di progetto escludono WorkManager, Jetpack Compose e qualunque SDK di terze parti.
Le sveglie devono sopravvivere a riavvio, cambio ora e cambio di fuso orario.

## Decisione

1. **Allarmi con `AlarmManager`.** `ReminderScheduler` usa `setExact(RTC_WAKEUP)` su API
   21–22, `setExactAndAllowWhileIdle` da API 23 e, da API 31, verifica
   `canScheduleExactAlarms()`. Se il permesso manca o viene revocato, ripiega su
   `setAndAllowWhileIdle`: meglio un avviso inesatto che un avviso perso. I `PendingIntent`
   usano `FLAG_IMMUTABLE` solo da API 23, perché su API 21–22 il flag non esiste.
2. **Un solo `BroadcastReceiver` per gli allarmi.** `ReminderAlarmReceiver` apre
   `ReminderAlarmActivity`; per una medicina riprogramma subito la prossima occorrenza,
   perché il `PendingIntent` consumato non si ripete da solo. Gli appuntamenti sono una
   tantum.
3. **Ricalcolo esplicito dopo gli eventi di sistema.** `ReminderBootReceiver` reagisce a
   `BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED` e `MY_PACKAGE_REPLACED`. `AlarmManager`
   non conserva le sveglie al riavvio e non ricalcola l'ora dopo un cambio di fuso.
4. **Calcolo puro e testabile in JVM.** `ReminderTimeCalculator` non importa Android:
   riceve `nowMillis` e `ZoneId`, restituisce il prossimo istante o `null`. Gli
   appuntamenti confermati o già passati non producono alcun allarme.
5. **Persistenza separata e atomica.** `MedicationRepository` e `AppointmentRepository`
   scrivono due file distinti, `medications.json` e `appointments.json`, con `.tmp` +
   rename e un `Mutex` per serializzare le scritture. Un file corrotto non viene mai
   sovrascritto e non rende illeggibile l'altro tipo di promemoria.
6. **Un'unica schermata di allarme.** `ReminderAlarmActivity` è a tutto schermo, sopra il
   keyguard, con badge e colore diversi per medicina e appuntamento, testo ≥ 28 sp e un solo
   pulsante "HO FATTO". Se il dispositivo ha una voce TTS utilizzabile legge il promemoria;
   altrimenti resta visibile e silenzioso, senza crash. Con `highVolumeAlarm` riusa
   `IncomingCallAlarmPlayer` sul canale sveglia al 100%.
7. **Timeout e snooze.** Senza conferma entro **2 minuti** il suono tace e l'allarme viene
   riproposto dopo **5 minuti**, per un massimo di **3 riproposte automatiche**. Dopo la
   terza l'avviso si ferma: continuare a suonare senza risposta non aiuta e consuma batteria.
8. **Kiosk trasparente all'allarme.** `KioskExemptions` elenca esplicitamente
   `ReminderAlarmActivity`; `HomeGuardService` non riporta `HomeActivity` davanti a
   un'allarme attivo. L'unico modo per fermare il suono deve restare il pulsante visibile.
9. **Codici e dati distinti.** I `requestCode` sono divisi in intervalli per medicina,
   appuntamenti, snooze medicina e snooze appuntamenti. Inoltre ogni `PendingIntent` porta
   un `data` URI con tipo e id: due promemoria non possono sovrascriversi anche in caso di
   hash uguale.

## Alternative scartate

- **WorkManager o notifiche periodiche**: pesanti su 1 GB, latenza non garantita e
  dipendenti dal sistema di notifiche; non adatti a un avviso che deve suonare a un'ora
  precisa.
- **Un solo file JSON per medicine e appuntamenti**: un formato corrotto renderebbe muti
  entrambi i tipi di allarme.
- **Calcolo degli orari dentro l'Activity o dentro il receiver**: non testabile in JVM e
  duplicato tra programmazione, riavvio e conferma.
- **Suoneria di sistema**: su Fire OS 5 i file possono mancare e il volume è basso; il
  `ToneGenerator` sul canale sveglia è più affidabile.
- **Notifica a schermo intero con `POST_NOTIFICATIONS`**: richiede un canale e un permesso
  runtime su Android 13+, mentre il target primario è API 22; l'Activity diretta copre già
  il caso d'uso e non aggiunge dipendenze.

## Conseguenze

- Su Android 12+ senza autorizzazione alle sveglie esatte l'avviso può arrivare con qualche
  minuto di ritardo, ma non viene perso.
- Il caregiver deve poter provare l'allarme senza aspettare l'ora reale: la schermata
  caregiver apre `ReminderAlarmActivity` con `isTest = true`, che non modifica i dati.
- I test JVM coprono calcolo degli orari, repository, policy di snooze e whitelist del kiosk;
  la verifica su Fire 7 reale resta necessaria per audio, TTS e comportamento sopra il
  keyguard.
