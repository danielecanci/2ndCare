# Provisioning del dispositivo

Procedura per preparare un tablet Fire (o qualsiasi Android 5.0+) come postazione 2ndCare.

> **Stato:** la parte di installazione e launcher predefinito è valida oggi.
> La sezione *device owner* descrive il comportamento previsto in Fase 1: il componente
> `SecondCareDeviceAdminReceiver` **non esiste ancora** e va implementato in `kiosk/`.

---

## 1. Abilitare la debug USB

Su Fire OS 5 (Fire 7 7ª gen):

1. **Impostazioni → Dispositivo → Opzioni sviluppatore**
   (se assente: **Impostazioni → Dispositivo → Informazioni sul dispositivo**, tocca
   *Numero di serie* sette volte).
2. Attiva **Debug USB**.
3. Collega il tablet al PC e verifica:

```bash
adb devices
# List of devices attached
# G000XXXXXXX    device
```

Se compare `unauthorized`, accetta il prompt RSA sul tablet.

> Su Windows può servire il driver ADB generico. Su Linux aggiungere una regola `udev`
> per l'ID Amazon (`0x1949`).

## 2. Installare l'APK

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Il package è `org.secondcare.launcher` (debug: `org.secondcare.launcher.debug`).
Per disinstallare: `adb uninstall org.secondcare.launcher`.

## 3. Impostare 2ndCare come launcher predefinito

Alla prima pressione del tasto Home, Fire OS chiede quale launcher usare: scegli
**2ndCare** e conferma *Sempre*.

Su Android 7 e superiori la scelta si può forzare da ADB:

```bash
adb shell cmd package set-home-activity org.secondcare.launcher/.ui.HomeActivity
```

> Su **Fire OS 5 / API 22** il comando `cmd package` non esiste e il launcher Amazon non si
> può disabilitare via ADB. Il tasto Home si blocca con **Home Guard**, il servizio di
> accessibilità descritto nel §5.1: la selezione manuale del launcher non basta.

> **Attenzione:** impostando 2ndCare come launcher predefinito l'utente non vede più
> l'interfaccia Amazon. Per la manutenzione usa l'uscita temporanea dal caregiver
> (*Gestione contatti → Esci temporaneamente da 2ndCare*).

## 4. Disattivare le ottimizzazioni della batteria

Fire OS termina i servizi in background in modo aggressivo.

```bash
adb shell dumpsys deviceidle whitelist +org.secondcare.launcher
```

Ripetere dopo ogni aggiornamento importante del sistema.

## 5. Modalità chiosco

Il kiosk di 2ndCare ha tre livelli. Sul **Fire 7 7ª gen (Fire OS 5, senza root)** il livello
operativo è il **5.1**; device owner e lock task restano opzioni per dispositivi nuovi o con
factory reset disponibile.

### 5.1 Fire OS 5 senza root: Home Guard

Su Fire OS 5 il launcher Amazon è un pacchetto protetto. I tentativi di disabilitarlo da ADB
**non funzionano**: `pm disable-user` restituisce `SecurityException: Permission Denial`,
`pm hide` lascia lo stato nascosto a `false` e `pm set-home-activity` non esiste su API 22.
Non è un problema di sintassi: il sistema non permette di sostituire il launcher senza root
o device owner.

2ndCare usa quindi un **servizio di accessibilità** minimale, `2ndCare Home Guard`:

- ascolta solo `TYPE_WINDOW_STATE_CHANGED`;
- legge solo il package in primo piano (`canRetrieveWindowContent=false`, nessun testo);
- quando vede un launcher di sistema (Fire launcher o un altro launcher installato) riapre
  `HomeActivity` con `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_REORDER_TO_FRONT`;
- non fa rete, non registra schermate e non usa Google Play Services.

Configurazione sul tablet, senza PC:

1. Apri la schermata caregiver (5 tap nell'angolo + PIN).
2. Tocca **Apri Accessibilità** nella sezione *Blocco del tasto Home*.
3. Attiva **2ndCare Home Guard** e conferma il dialogo di sistema.
4. Torna indietro: lo stato deve dire **2ndCare Home Guard: attivo**.
5. Premi Home: per **2–3 secondi** compare il launcher Amazon, poi 2ndCare torna in primo
   piano da solo. È il ritardo standard di Android 5.1 per il rilancio dopo il tasto Home,
   non un blocco: attendere senza premere altro.

**Uscita temporanea:** *Esci temporaneamente da 2ndCare* mette Home Guard in pausa e apre
il launcher Amazon o le Impostazioni. La pausa finisce quando si rientra nella home oppure
dopo 5 minuti; allo scadere, se il tablet è ancora sul launcher, Home Guard riporta 2ndCare
davanti da solo. Non è un interruttore permanente: per disattivare Home Guard usa
Accessibilità.

**Ripristino:** disattiva *2ndCare Home Guard* da Accessibilità. Non serve ADB.

> **Cosa copre e cosa non copre.** Home Guard impedisce al tasto Home di uscire da 2ndCare
> e l'app chiude la tendina quando riprende il focus. Non è un kiosk completo: su API 22,
> senza device owner, barra di stato e Impostazioni restano raggiungibili. Per la chiusura
> totale serve il §5.2.

### 5.2 Device owner — il più solido

Richiede un **factory reset** e nessun account configurato.

```bash
# 1. Ripristino di fabbrica, salta la configurazione account
# 2. Abilita Debug USB, collega il cavo
adb shell dpm set-device-owner org.secondcare.launcher/.kiosk.SecondCareDeviceAdminReceiver
```

Se risponde `Success`, il dispositivo è in modalità gestita e l'app può usare
`setLockTaskPackages()` per impedire l'uscita.

> Il comando **fallisce** se sul dispositivo esiste già un account o un profilo di lavoro.
> È l'errore più comune: rifai il factory reset.
>
> Il componente `SecondCareDeviceAdminReceiver` **non esiste ancora**: va implementato in
> `kiosk/` prima di usare questo comando.

### 5.3 Lock task senza device owner

Funziona solo se il package è nella allowlist di sistema: su Fire OS normalmente non lo è.
È il fallback per i dispositivi dove il device owner non è ottenibile.

## 6. Nota di campo: Skype su Fire OS 5

Sul Fire 7 7ª gen (solo Wi-Fi) un `Intent.ACTION_DIAL` con `tel:` **non** apre un dialer:
Fire OS lo consegna a Skype, preinstallato e dismesso, che si ferma sul login Microsoft.
`resolveActivity` restituisce Skype, quindi la sola presenza di un handler non basta.

2ndCare evita il problema: se il dispositivo non dichiara `FEATURE_TELEPHONY`, non lancia
mai `ACTION_DIAL` e mostra nome e numero in grande, sia per l'SOS sia per i contatti
(vedi ADR-003). Quando provi a mano su Fire 7, non aspettarti il dialer: è il
comportamento corretto.

## 7. Chiamate Wi-Fi con Linphone 4.3.1

Sul Fire 7 senza modulo telefonico 2ndCare può avviare una chiamata audio/video a un
contatto che ha un **indirizzo SIP**, usando un client esterno. L'integrazione è
sperimentale: leggi [`docs/adr/005-chiamate-wifi-senza-sim.md`](adr/005-chiamate-wifi-senza-sim.md)
prima di usarla con una persona reale.

### 7.1 Installare il client

Serve **Linphone 4.3.1** (`org.linphone`, versionCode `4310`), una versione compatibile
con API 22 e senza Google Play Services. Non è sul Play Store del Fire e non si aggiorna da
sola.

```bash
adb install linphone-4.3.1.apk
adb shell dumpsys package org.linphone | findstr versionCode
```

Verifica provenienza e firma dell'APK prima dell'installazione: è una versione legacy e non
mantenuta. Non installare build da fonti non identificate e non abilitare OpenH264 se la
licenza non è stata valutata (vedi ADR-005).

### 7.2 Configurare account, trasporto e codec

Nel client del tablet e in quello del familiare, con lo stesso server SIP:

1. **Transport**: TLS; se il server non lo supporta, TCP o UDP — ma **uguale sui due client**.
2. **Cifratura media**: Nessuna oppure SRTP, **la stessa su entrambi i lati**.
3. **Codec audio**: PCMU, PCMA, Opus. **Codec video**: VP8, H264. Disattiva quello che
   l'altro client non supporta.
4. Verifica squillo e risposta reali sul dispositivo del familiare, anche con l'app in
   background.

Una discordanza tra trasporto, cifratura o codec produce l'errore **SIP 488 ("Parametri
multimediali incompatibili")**: la chiamata parte ma non si stabilisce. Non è un problema di
2ndCare.

### 7.3 Audio per l'anziano ipoacusico

L'altoparlante interno del Fire 7 è debole in VoIP. In **Linphone → Impostazioni → Audio**
porta **Guadagno riproduzione (Playback gain)** a **+10 dB** e, solo se serve, a **+15 dB**;
durante la chiamata alza il volume con i tasti fisici fino al massimo. 2ndCare porta già al
massimo i flussi `STREAM_VOICE_CALL`, `STREAM_MUSIC` e `STREAM_RING` prima di ogni chiamata,
ma il guadagno di Linphone è la regolazione che conta davvero. Tieni il tablet in modalità
suoneria normale, non silenziosa.

### 7.4 Configurare il contatto in 2ndCare

1. Apri la schermata caregiver (5 tap nell'angolo + PIN).
2. In **Aggiungi un contatto** compila nome, numero di telefono e, se vuoi, **Indirizzo
   Wi-Fi** nel formato `sip:nome@dominio` (porta opzionale, nessuna password).
3. Per un contatto esistente usa **Modifica Wi-Fi** nella sua riga.
4. Senza indirizzo SIP, o senza client/rete, 2ndCare mostra nome e numero in grande: il
   fallback resta sempre disponibile.

2ndCare non chiede permessi di microfono o fotocamera: li chiede Linphone al primo uso.
L'SOS resta una chiamata a un familiare, **non** un servizio di emergenza garantito.

### 7.5 Verifica sul dispositivo

- Tocco su un contatto → Linphone parte direttamente, senza Skype.
- SOS fino alla scadenza del countdown → stessa chiamata.
- Durante la conversazione Home Guard **non** deve riportare 2ndCare davanti.
- A fine chiamata — anche se chiude l'interlocutore remoto — il tablet torna su 2ndCare
  entro circa un secondo e il kiosk resta attivo.
- Prova anche il video bidirezionale se configurato.

### 7.6 Chiamate in arrivo e rinforzo suoneria

2ndCare **non** risponde alle chiamate: squillo e risposta restano di Linphone. Con Home
Guard attivo, 2ndCare osserva le Activity del client e, quando la chiamata finisce, riporta
la home davanti. La pausa caregiver di 5 minuti sospende questo ritorno.

Nella schermata caregiver, sotto **Blocco del tasto Home**, c'è l'interruttore **Rinforzo
suoneria per ipoacusia** (spento di default). Quando è attivo, all'arrivo di una chiamata
Linphone 2ndCare:

1. porta al massimo i flussi `STREAM_ALARM`, `STREAM_MUSIC`, `STREAM_RING` e
   `STREAM_VOICE_CALL`;
2. ripete un tono acuto sul canale sveglia ogni 1,5 secondi;
3. ferma il tono appena la chiamata viene risposta, rifiutata o termina, e comunque dopo
   45 secondi.

Verifica sul Fire 7:

- Chiama il tablet da un altro client con lo schermo acceso e con lo schermo bloccato.
- Il segnale acuto deve partire in entrambi i casi e fermarsi subito quando rispondi.
- Rifiuta una chiamata e verifica che il tono si fermi e che 2ndCare torni davanti.
- Lascia squillare senza rispondere: dopo 45 secondi il tono deve fermarsi da solo.
- Con il flag spento non deve esserci alcun segnale aggiuntivo.

Il tono può essere attenuato da **Non disturbare** o da una policy del dispositivo: non è
un sostituto della suoneria di Linphone né di un servizio di emergenza.

## 8. Checklist finale

- [ ] Wi-Fi configurato e stabile
- [ ] 2ndCare impostato come launcher predefinito
- [ ] Home Guard attivo in Accessibilità: Home resta dentro 2ndCare (§5.1)
- [ ] Esenzione batteria attiva
- [ ] Luminosità fissa e blocco schermo disattivato
- [ ] Volume al massimo e modalità suoneria normale (il feedback sonoro è parte
      dell'accessibilità)
- [ ] Contatti di emergenza inseriti dal caregiver
- [ ] Linphone 4.3.1 installato e configurato, se si usano le chiamate Wi-Fi (§7)
- [ ] Trasporto, cifratura media e codec allineati con il client del familiare (§7.2)
- [ ] Guadagno di riproduzione di Linphone a +10/+15 dB per l'anziano ipoacusico (§7.3)
- [ ] Prova di chiamata reale da contatto e da SOS, con ritorno a 2ndCare (§7.5)
- [ ] Prova di chiamata in arrivo con e senza **Rinforzo suoneria per ipoacusia**, e
      verifica che il tono si fermi su risposta, rifiuto e timeout (§7.6)
- [ ] Prova di riavvio: l'app deve tornare su da sola entro pochi secondi
