# ADR-005 — Chiamate Wi-Fi senza SIM

- **Stato:** accettata e verificata su hardware reale; integrazione con client esterno
- **Data:** 2026-12-03 (proposta), 2026-12-04 (esito sul Fire 7)
- **Decisori:** maintainer del progetto
- **Deroga:** il maintainer autorizza ad anticipare la valutazione WebRTC della Fase 2.

## Contesto

Il Fire 7 di riferimento non ha telefonia. Il fallback di ADR-003 mostra un numero,
ma non chiama nessuno. Serve una chiamata audio/video a un familiare con un tocco,
senza Google Play Services, con `minSdk 21`, su Fire OS 5 e 1 GB di RAM. L'SOS non
deve essere presentato come un servizio di emergenza garantito.

## Alternative

| Opzione | Vantaggi | Limiti |
|---|---|---|
| Client SIP open-source esterno | Nessuna libreria VoIP nell'APK; audio/video e squillo verso un altro client SIP; server SIP anche auto-ospitabile. | Richiede client, account, rete e configurazione; le app recenti possono escludere API 22. Una chiamata verso un numero telefonico ordinario richiede un gateway PSTN, spesso a pagamento. |
| Stanza WebRTC nel browser | Un link per contatto; nessun SDK nell'APK e possibile server auto-ospitato. | Browser/WebView Fire OS 5, TLS, microfono, camera e versioni dei server non sono stati verificati; entrare in una stanza non garantisce lo squillo del familiare. |
| SDK Jitsi integrato | UI integrabile nell'app. | L'[SDK Android attuale](https://jitsi.github.io/handbook/docs/dev-guide/dev-guide-android-sdk/) richiede almeno API 24; incompatibile con API 22. Peso e memoria non misurati. |

## Decisione sperimentale

Integrazione con **Linphone 4.3.1**, package `org.linphone`, versionCode `4310`,
APK F-Droid archiviato, da installare separatamente e configurare prima dell'uso.
Il [build upstream](https://github.com/BelledonneCommunications/linphone-android/blob/4.3.1/app/build.gradle)
dichiara minSdk 21 e disabilita Firebase se non è presente `google-services.json`;
la configurazione dell'APK effettivamente installato va verificata. La
[scheda F-Droid storica](https://huftis.gitlab.io/fdroid-website/en/packages/org.linphone/)
segnala anche il possibile download di OpenH264 non libero. Non abilitarlo senza
valutazione della licenza. [Archivio APK](https://f-droid.org/archive/org.linphone_4310.apk).

La versione è vecchia e **non va considerata sicura o mantenuta** solo perché
installabile. Prima di un uso con dati reali il maintainer deve ancora valutare rischio,
provenienza e firma dell'APK, permessi, aggiornamenti di sicurezza, alternative mantenute
e accettabilità per dati reali. Se non è accettabile, non distribuire questa integrazione
come soluzione definitiva: cercare un client mantenuto e ripetere le prove.

Il [manifest upstream](https://github.com/BelledonneCommunications/linphone-android/blob/4.3.1/app/src/main/AndroidManifest.xml)
espone l'azione `org.linphone.intent.action.CallLaunched`. Il
[codice del dialer](https://github.com/BelledonneCommunications/linphone-android/blob/4.3.1/app/src/main/java/org/linphone/dialer/DialerActivity.java)
usa `NumberToCall` per avviare la chiamata: `ACTION_CALL` con `sip:` invece riempie
solo il dialer. L'integrazione è specifica di questa versione, non è un contratto SIP
Android generale; versioni diverse non vengono avviate. Non si apre mai un handler
implicito come Skype. Indirizzi accettati: `sip:utente@dominio` con porta opzionale,
senza password o parametri; il numero telefonico rimane obbligatorio per il fallback.

Con SIM pronta si conserva la priorità telefonica; senza SIM, indirizzo valido, rete
connessa e client rilevato si tenta la chiamata SIP. Altrimenti si mostra il numero
con beep. Il controllo della rete indica solo una connessione attiva, **non** che
Internet, il server SIP o il familiare siano raggiungibili. Dopo il passaggio a
Linphone, 2ndCare non riceve conferma di squillo, risposta o errore: non può garantire
il fallback automatico se il client parte ma la chiamata fallisce. Non usare l'SOS come
unica misura di sicurezza.

`ACCESS_NETWORK_STATE` è un permesso normale necessario per il controllo preliminare.
La rubrica resta locale e compatibile con il JSON precedente; l'indirizzo SIP è
memorizzato in chiaro come i contatti esistenti, quindi non inserire credenziali.
Il caregiver sceglie volontariamente un server: verificare informative, conservazione
e trattamento dei metadati, log del client, autenticazione e TLS/SRTP effettivi sul
server e su entrambi i client; non presumere cifratura end-to-end. Nessuna nuova
dipendenza in 2ndCare: misurare comunque APK e memoria dei **due processi**.
Home Guard reagisce solo ai launcher, non al package del client; premere Home può
comunque riportare la home davanti mentre la chiamata resta nel client.

## Esito della prova sul Fire 7 (2026-12-04)

Tablet: **Fire 7 7ª gen, Fire OS 5 / API 22, 1 GB di RAM**. Client **Linphone 4.3.1**
(`org.linphone`, versionCode `4310`) installato a parte e configurato dal maintainer.

| Prova | Esito |
|---|---|
| Tocco su un contatto dalla home | ✅ Avvia direttamente Linphone: nessun passaggio da Skype o dal dialer |
| Scadenza del countdown SOS | ✅ Stessa chiamata diretta, senza altri tocchi |
| Audio bidirezionale | ✅ Voce chiara e udibile in entrambe le direzioni |
| Video bidirezionale | ✅ Fluido e stabile con 1 GB di RAM |
| Home Guard durante la chiamata | ✅ Non riporta 2ndCare davanti: la conversazione resta visibile |
| Fine della chiamata | ✅ Il tablet torna pulito su 2ndCare e il blocco kiosk resta attivo |

La funzione è quindi **verificata sul dispositivo di riferimento** per il percorso in uscita
(home e SOS). Restano fuori da questa prova i punti di sicurezza e di misura elencati più
sotto: il maintainer li accetta come debiti tracciati e ha deciso di mergiare
l'integrazione come **sperimentale**, non come soluzione definitiva.

### Configurazione necessaria

Sono impostazioni del **client Linphone**, non di 2ndCare. Vanno allineate su entrambi i
client (anziano e familiare) e sul server.

- **Errore SIP 488 ("Parametri multimediali incompatibili")**: compare quando i due client
  non concordano su trasporto, cifratura media o codec. Impostare **Transport = TLS**
  (in alternativa TCP o UDP, purché uguale sui due lati), la stessa **cifratura media**
  (Nessuna oppure SRTP) e codec audio/video compatibili: **PCMU, PCMA, Opus** per l'audio,
  **VP8, H264** per il video. Togliere i codec che uno dei due client non supporta.
- **Audio basso per anziani ipoacusici**: l'altoparlante interno del Fire 7 è debole e in
  VoIP il volume di `STREAM_VOICE_CALL` parte molto basso. In Linphone → **Impostazioni →
  Audio** portare **Guadagno riproduzione (Playback gain)** a **+10 dB**, fino a **+15 dB**
  se serve; durante la conversazione alzare il volume chiamata con i tasti fisici fino al
  massimo. Il guadagno eccessivo può distorcere: fermarsi al valore più basso che rende la
  voce comprensibile.
- **Volume lato 2ndCare**: prima di ogni chiamata `core/CallAudio.kt` porta al massimo
  `STREAM_VOICE_CALL`, `STREAM_MUSIC` e `STREAM_RING` (permesso normale
  `MODIFY_AUDIO_SETTINGS`). È un aiuto, non sostituisce il guadagno di Linphone: il client
  può cambiare il volume per conto suo e una policy di sistema può rifiutare la modifica.
- **Suoneria**: tenere il dispositivo in modalità suoneria normale, non silenziosa, così
  una chiamata in arrivo si sente.

## Checklist di verifica (da ripetere su un nuovo dispositivo)

1. Registrare versione Fire OS, APK e firma di 2ndCare e Linphone, provenienza,
   versionCode e assenza di GMS nel build installato; documentare configurazione
   SIP, server, client del familiare, crittografia e permessi senza pubblicare credenziali.
2. Scegliere un server/accesso autorizzato; configurare due account e il client del
   familiare, inclusi ricezione in background e notifiche. Non è sufficiente aprire
   una stanza o un dialer: verificare **squillo e risposta reali** sul dispositivo
   del familiare, senza interventi aggiuntivi dell'anziano.
3. Con Home Guard attivo e app SIP sia calda sia terminata, toccare un contatto:
   verificare avvio diretto, audio bidirezionale, chiusura e ritorno alla home.
   Ripetere per SOS dopo countdown e annullamento; verificare video bidirezionale
   quando configurato, permessi e funzionamento per una conversazione prolungata.
4. Verificare assenza di client, client disabilitato o versione diversa, indirizzo
   assente/non valido e Wi-Fi scollegato: nome e numero grandi, beep e VoiceView,
   mai Skype. Provare anche Wi-Fi connesso senza Internet, server non raggiungibile
   e familiare offline: registrare il comportamento reale e i limiti del fallback.
5. Con chiamata in corso verificare che Home Guard non la sovrapponga; provare Home,
   ritorno alla home, riavvio, rotazione, font 200%, scala di grigi e VoiceView.
   Su telefono con SIM verificare priorità telefonica e su telefono senza SIM Wi-Fi.
6. Misurare dimensione APK release rispetto alla baseline, cold start, PSS di 2ndCare
   e client durante la chiamata, stabilità e latenza. Verificare i budget di
   `AGENTS.md` e riportare separatamente il costo dell'app esterna. Ripetere build
   debug/release, lint, test JVM e prova su emulatore API 22.

La prova funzionale del 2026-12-04 copre il punto 2, il punto 3 e la parte Home Guard del
punto 5. Restano da completare e tracciare in `memory.md`: la valutazione formale di
provenienza e sicurezza del client legacy (punto 1), i fallback di rete del punto 4 e le
misure di memoria del punto 6. Un fallimento delle prove funzionali blocca il rilascio,
non solo il merge.
