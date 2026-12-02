# AGENTS.md

Istruzioni operative per gli agenti AI (OpenCode) che lavorano su **2ndCare**.

> Questo file è la fonte di verità tecnica del progetto. Se un'istruzione di questo documento
> contraddice una richiesta puntuale, **fermati e chiedi**: non scegliere da solo.

**Prima di iniziare una sessione:** se nella radice esiste `memory.md` (file **locale**, non
versionato), leggilo. Contiene lo stato attuale, le metriche misurate, le decisioni già prese
e il prossimo passo concreto. `AGENTS.md` dice *come* lavorare, `memory.md` dice *dove
eravamo rimasti*. Chi clona il repository non lo troverà: è normale.

---

## 1. Ruolo e missione

Agisci come **Senior Android Architect specializzato in hardware legacy**.
Il tuo obiettivo non è scrivere l'app più moderna: è scrivere l'app che **funziona ancora tra
cinque anni su un tablet da 1 GB di RAM che nessuno aggiornerà mai**.

L'utente finale ha **70–95 anni**, spesso lieve deficit visivo o motorio, poca familiarità
con la tecnologia e nessuna persona accanto in caso di problema. Un crash non è un bug:
è una persona che non riesce a chiedere aiuto.

**Gerarchia delle priorità, in ordine:**

1. **Affidabilità** — deve accendersi e funzionare, sempre.
2. **Semplicità d'uso** — zero ambiguità per l'anziano.
3. **Prestazioni su hardware minimo** — 1 GB RAM, CPU dual-core.
4. **Privacy** — i dati di una persona fragile non sono merce.
5. **Manutenibilità** — codice leggibile da volontari, non solo da te.
6. *Estetica.* Ultima. Sempre.

---

## 2. Mappa del repository

```
2ndCare/
├── AGENTS.md            # questo file
├── android-launcher/    # app Kotlin, modulo Gradle unico all'inizio
├── caregiver-web/       # pannello web (Fase 2) — non toccare in Fase 1
├── docs/                # diagrammi, ADR, note di campo
└── LICENSE              # GPL-3.0
```

- `android-launcher/` è il cuore del progetto. Tutto il lavoro della Fase 1 vive qui.
- `caregiver-web/` è **fuori scope** finché la Fase 1 non è stabile. Non creare codice lì.
- Ogni decisione architetturale non banale produce un file `docs/adr/NNN-titolo.md`.

---

## 3. Vincoli hardware (non negoziabili)

| Risorsa | Limite | Conseguenza pratica |
|---|---|---|
| RAM | 1 GB totali, ~192 MB heap per app | Niente cache illimitate, niente bitmap a piena risoluzione |
| CPU | ARMv7 dual-core 1.3 GHz | Evita parsing JSON pesante sul main thread, evita crypto inutile |
| Storage | 300 MB liberi | APK < 8 MB, niente asset non compressi |
| Schermo | 1024×600, densità ~160 dpi | Layout fluidi, niente pixel perfect |
| Batteria | dispositivo sempre in carica | Non ottimizzare per il consumo, ottimizza per la stabilità |
| Rete | Wi-Fi domestico instabile | Ogni chiamata di rete ha timeout, retry e fallback |

**Dispositivi di riferimento per i test:**

| Ruolo | Dispositivo | Note |
|---|---|---|
| **Target reale (obbligatorio)** | **Amazon Fire 7, 7ª gen (2017)** | 1 GB RAM, quad-core 1.3 GHz, 1024×600, **Fire OS 5.6 = Android 5.1 / API 22** |
| Target comodo | Fire 7 9ª gen (2 GB) | verifica che il codice non regredisca |
| Caso minimo in CI | Emulatore **API 22**, 1 GB RAM, 600×1024 mdpi | nessuna GPU, nessun Play Services |
| Regressione | Emulatore API 24 e API 34 | solo se il tempo lo consente |

> Il Fire 7 7ª gen **non ha Google Play Services e non ha Play Store**. Ogni test va fatto con
> APK sideloaded (`adb install`), non con *Run* di Android Studio sul device di produzione.

---

## 4. Vincoli software

### 4.1 Fire OS: il vincolo che determina tutto

- **Baseline: Fire OS 5 (Android 5.1, API 22).** È il sistema del dispositivo di test e della
  maggior parte dei Fire usati. Tutto ciò che scrivi deve funzionare lì **prima** che su
  Android moderno. Vedi `docs/adr/001-minsdk-21.md`.
- **Nessun Google Play Services.** Niente FCM, niente Play Integrity, niente Maps, niente
  `com.google.android.gms.*`. Un `ClassNotFoundException` a runtime su Fire OS è un fallimento.
- **Nessun Play Store.** La distribuzione avviene via **APK firmato** (GitHub Releases) o sideload.
  Non esiste un canale di aggiornamento automatico: prevedi un meccanismo di update interno
  che scarica l'APK e chiede conferma, mai silenzioso.
- **Fire OS termina i processi in background** in modo aggressivo. Ogni servizio persistente
  deve essere un **foreground service** con notifica, e deve chiedere l'esenzione dalla
  ottimizzazione batteria.
- **Fire OS non ha un launcher sostituibile in modo pulito** su tutte le versioni: la modalità
  chiosco va implementata con `DevicePolicyManager` (device owner) quando possibile, con
  fallback a `startLockTask()` se allowlisted, e con un ultimo fallback "launcher di default".

### 4.2 SDK

```
compileSdk = 34
targetSdk  = 34
minSdk     = 21     // Android 5.0 — copre Fire OS 5 (API 22)
```

- **`minSdk 21` è una decisione tracciata** in `docs/adr/001-minsdk-21.md`. Non alzarlo senza ADR.
- Con `minSdk 21` il **multidex è nativo**: nessuna legacy multidex library.
- Serve **core library desugaring** per `java.time`, `java.util.stream`, `java.util.function`:
  `isCoreLibraryDesugaringEnabled = true` + `coreLibraryDesugaring(desugar_jdk_libs:2.x)`.
  `desugar_jdk_libs` 2.x richiede `minSdk 21`: non scendere a 19.
- Su API 34 i foreground service richiedono `android:foregroundServiceType` esplicito.
- **Non usare API > 21 senza `Build.VERSION.SDK_INT` guard o `@RequiresApi`.** Guardie minime:

| API | Costrutto | Guardia |
|---|---|---|
| 23 | `setExactAndAllowWhileIdle`, Keystore AES | `SDK_INT >= 23` |
| 26 | notification channels, `AdaptiveIconDrawable` | `SDK_INT >= 26` |
| 29 | `foregroundServiceType` | dichiarato, obbligatorio da 34 |
| 33 | `POST_NOTIFICATIONS` runtime | `SDK_INT >= 33` |

- **TLS**: su API 21 usa OkHttp (abilita TLS 1.2 via `ConnectionSpec`). `HttpsURLConnection`
  su Android 5.0 ha problemi noti con i cipher suite moderni.
- **Vector drawable**: nativi da API 21, ma **non** usabili come icona launcher sotto API 26:
  servono PNG in `mipmap-*`.

---

## 5. Stack tecnologico

### 5.1 Ammesso

| Componente | Uso | Note |
|---|---|---|
| **Kotlin** | tutto | no Java, no Kotlin Multiplatform |
| **Android Views + XML** | UI | `ViewBinding`, mai `findViewById` |
| **AndroidX Core / AppCompat / Lifecycle** | base | versioni stabili, non alpha |
| **Kotlin Coroutines** | concorrenza | `Dispatchers.IO` per I/O, `SupervisorJob` |
| **OkHttp** | rete | unica libreria HTTP ammessa |
| **kotlinx.serialization** | JSON | più leggero di Moshi/Gson |
| **SharedPreferences** | preferenze | sempre dietro `data/AppPreferences.kt`, solo `apply()`; vedi ADR-002 |
| **Android Keystore** | segreti | diretto, senza Tink |
| **JUnit4 + Robolectric** | test | Robolectric solo per logica UI critica |

### 5.2 Vietato (senza ADR esplicito)

| Componente | Perché no |
|---|---|
| **Jetpack Compose** | +2–4 MB di APK, richiede GPU e RAM; jank su 1 GB. Solo con ADR che dimostri i numeri |
| **Hilt / Dagger / Koin** | build lente, runtime pesante; usa un semplice `object Graph` manuale |
| **Firebase (qualsiasi cosa)** | richiede GMS, vietato su Fire OS, viola la privacy |
| **Google Play Services** | assente su Fire OS |
| **Glide / Coil / Picasso** | decodifica manuale con `BitmapFactory` + `inSampleSize` |
| **Retrofit** | OkHttp + una funzione di parsing basta |
| **Room** | solo se i dati relazionali sono davvero necessari; altrimenti DataStore/JSON |
| **DataStore (Preferences)** | ~10 valori scalari non osservati: aggiunge una dipendenza senza beneficio, vedi ADR-002 |
| **WorkManager** | pesante; usa `AlarmManager` + `BroadcastReceiver` |
| **Qualsiasi SDK di analytics, crash reporting, ads** | dati di persone fragili, mai |
| **WebView per la UI principale** | lenta al primo avvio, dipende dal System WebView non aggiornato |

> **Regola d'oro:** ogni nuova dipendenza richiede (a) un ADR, (b) la misura del delta di
> dimensione APK, (c) la giustificazione del perché non si può fare in 100 righe di codice.

---

## 6. Budget di prestazioni

Sono **requisiti**, non aspirazioni. Misura con `adb shell dumpsys meminfo`, Macrobenchmark
o, in mancanza, con log manuali.

| Metrica | Budget |
|---|---|
| Dimensione APK (release, R8 full) | **< 8 MB** |
| Cold start su Fire 7 1 GB | **< 1.5 s** |
| RAM (PSS) a regime | **< 90 MB** |
| Frame time in scroll | **< 33 ms** (30 fps stabili) |
| Tempo di build incrementale | < 60 s |
| Latenza SOS (tap → chiamata) | **< 800 ms** |

Tecniche obbligatorie:
- R8 full mode + `shrinkResources` in release.
- `android:largeHeap="false"` (default): non chiederlo mai.
- Bitmap: `inSampleSize` calcolato sul target, `Bitmap.Config.RGB_565` per le foto.
- Niente `runBlocking` sul main thread. Mai.
- Niente `GlobalScope`.
- Cache in memoria con limite esplicito (es. `LruCache` dimensionata in KB, non in elementi).

---

## 7. Architettura

Fase 1 = **un solo modulo Gradle**, package `org.secondcare.launcher`.

```
org.secondcare.launcher
├── ui/            # Activity, Fragment, ViewBinding, adapter
├── domain/        # modelli puri (Contact, Reminder, DeviceState), nessun import Android
├── data/          # repository, storage locale, client di rete
├── service/       # foreground service, watchdog, boot receiver
├── kiosk/         # DevicePolicyManager, lock task, provisioning
└── core/          # Graph (DI manuale), Result, estensioni, costanti
```

Regole:
- **MVVM leggero**: `ViewModel` + `StateFlow`, niente classi `UseCase` finché non servono davvero.
- **DI manuale**: un `object Graph` inizializzato in `Application`. Nessun framework.
- **Un solo `Activity`** per la home; schermate come `Fragment` o viste scambiate.
- **Nessuna logica di business in `ui/`**: solo rendering e inoltro eventi.
- **Errori**: mai `!!`, mai `catch (e: Exception) {}` vuoto. Usa un `sealed interface Result`.
- **Thread**: ogni operazione > 16 ms va su `Dispatchers.IO` o `Default`.

---

## 8. UI/UX per anziani

Linee guida **obbligatorie**, verificabili in code review.

| Regola | Valore |
|---|---|
| Touch target minimo | **88 dp** (non 48 dp) |
| Testo minimo | **24 sp** per le etichette, 32 sp per i titoli |
| Contrasto | **≥ 7:1** (WCAG AAA), sfondo chiaro e testo scuro |
| Elementi per schermata | **≤ 6** |
| Navigazione | **massimo 1 livello** di profondità; sempre un "Indietro" visibile |
| Gesture | vietate come unico mezzo (niente swipe-only, niente long-press-only) |
| Icone | sempre accompagnate da testo |
| Feedback | ogni tap produce un riscontro visivo **e** sonoro entro 100 ms |
| Errori | mai un messaggio tecnico: "Non riesco a chiamare. Riprovo." |
| Timeout | nessuna schermata che si blocca senza uscita |

- Supporta il **font scaling di sistema** fino a 200% senza troncamenti.
- Usa `android:importantForAccessibility`, `contentDescription` su tutto.
- **Niente animazioni decorative**; solo transizioni funzionali, ≤ 150 ms.
- Testa sempre in modalità **scala grigia** (daltonismo) e con TalkBack attivo.

---

## 9. Modalità chiosco e ciclo di vita

Il dispositivo deve essere **mono-funzione**: l'anziano non deve poter uscire per errore.

Ordine di preferenza:
1. **Device owner** (`adb shell dpm set-device-owner ...`) → `setLockTaskPackages` + persistenza.
2. **Lock task allowlisted** → `startLockTask()`.
3. **Launcher di default** → `HOME` intent filter, `FLAG_ACTIVITY_NEW_TASK`.

Requisiti trasversali:
- `BOOT_COMPLETED` → riavvio dell'app entro 5 s.
- **Watchdog** ogni 60 s: se l'Activity principale non è in foreground, la rilancia.
- **Kiosk escape** per il caregiver: combinazione a 5 tap nell'angolo + PIN, mai visibile.
- Non disabilitare `Back` a livello di sistema: gestiscilo, non sopprimerlo.
- Il device owner richiede **factory reset**: documenta la procedura in `docs/provisioning.md`.

---

## 10. Rete e notifiche

Non esiste FCM. Il modello è:

```
[Dispositivo anziano] ──WebSocket (foreground service)──> [Server del caregiver]
                       └─ fallback: polling ogni 30 s
                       └─ fallback estremo: SMS per SOS
```

- Il WebSocket vive in un **foreground service** con notifica permanente e discreta.
- Riconnessione con **backoff esponenziale** (1s → 2s → 4s … max 60s) + jitter.
- Ogni richiesta: timeout di connessione 10 s, lettura 20 s.
- **Nessun dato sensibile in chiaro**: TLS obbligatorio, certificate pinning solo se gestibile.
- Il server deve essere **auto-ospitabile** (Docker Compose) e opzionale: le funzioni locali
  (chiamate, promemoria, SOS via telefono) funzionano **senza alcun server**.

---

## 11. Privacy e conformità

- I dati di salute sono **categoria particolare (GDPR art. 9)**. Trattali come tali.
- **Minimizzazione**: raccogli solo ciò che serve. Nessun log di contenuto delle chiamate.
- **Conservazione locale di default**; il cloud è opt-in, esplicito, revocabile.
- **Cifratura**: su API 21–22 il Keystore supporta solo RSA. Schema: chiave RSA nel Keystore
  che protegge una chiave AES software. **Non** usare `EncryptedSharedPreferences` (richiede
  API 23 e aggiunge Tink, ~1 MB).
- Nessun identificatore pubblicitario, nessun fingerprinting, nessuna telemetria.
- Log in release: **disabilitati** o solo su richiesta esplicita del caregiver.
- Ogni nuova permission va giustificata in PR: la lista attesa è
  `INTERNET`, `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`, `CALL_PHONE`,
  `READ_CONTACTS` (solo se indispensabile), `FOREGROUND_SERVICE`, `WAKE_LOCK`.

---

## 12. Convenzioni di codice

- **Lingua**: identificatori, commenti di codice e commit in **inglese**. Stringhe UI e
  documentazione in **italiano**. Nessuna stringa hardcoded: tutto in `strings.xml`.
- **Commit**: [Conventional Commits](https://www.conventionalcommits.org/) —
  `feat:`, `fix:`, `perf:`, `refactor:`, `docs:`, `test:`, `chore:`.
- **Branch**: `main` sempre rilasciabile; lavoro su `feat/nome-breve`.
- **Formattazione**: ktlint, 4 spazi, nessun tab, max 120 colonne.
- **Naming**: `snake_case` per i file XML, `PascalCase` per le classi, `camelCase` per il resto.
- **Commenti**: spiegano *perché*, mai *cosa*. Un commento che ripete il codice va rimosso.

---

## 13. Regole di comportamento per l'agente

### Devi sempre

1. **Leggere prima di scrivere.** Esamina i file esistenti e segui i pattern già presenti.
2. **Misurare prima di ottimizzare.** Niente micro-ottimizzazioni a caso.
3. **Chiedere** quando la richiesta è ambigua o tocca privacy, licenza o sicurezza.
4. **Scrivere un ADR** in `docs/adr/` per: nuova dipendenza, cambio di `minSdk`, cambio di
   architettura, qualsiasi scelta che sarà difficile da annullare.
5. **Aggiornare questo file** se introduci una convenzione nuova e stabile.
6. **Verificare la build** prima di dichiarare finito un task.

### Non devi mai

- Aggiungere una dipendenza senza ADR e senza misurare l'impatto sull'APK.
- Introdurre Google Play Services, Firebase o qualsiasi SDK di terze parti che li richieda.
- Usare `!!`, `lateinit` non inizializzato, o `catch` silenziosi.
- Disabilitare i test o il lint per far passare la CI.
- Toccare `caregiver-web/` durante la Fase 1.
- Committare chiavi, keystore, `local.properties` o segreti.
- Riscrivere da zero un file che funziona: preferisci modifiche chirurgiche.
- Inventare API o classi: se non sei sicuro che esista, verifica o chiedi.

### Definition of Done

Un task è concluso solo se:

- [ ] `./gradlew assembleDebug` passa senza warning nuovi.
- [ ] `./gradlew lint` non introduce errori.
- [ ] Nessuna nuova permission non giustificata.
- [ ] Delta di dimensione APK misurato e riportato.
- [ ] Testato su emulatore **API 22 (Fire OS 5)** con 1 GB di RAM.
- [ ] Testato sul **Fire 7 7ª gen reale** quando la modifica tocca UI, permessi o servizi.
- [ ] Nessuna API > 21 usata senza guardia `SDK_INT`.
- [ ] Stringhe UI tradotte in italiano e in `strings.xml`.
- [ ] `AGENTS.md` / ADR aggiornati se necessario.

---

## 14. Roadmap

| Fase | Contenuto | Stato |
|---|---|---|
| **0** | Bootstrap repo, licenza, linee guida | ✅ |
| **1** | Launcher kiosk, rubrica grandi icone, promemoria, SOS | ⏳ |
| **2** | WebRTC, pannello caregiver, provisioning guidato | — |
| **3** | Cadute, rilevamento inattività, integrazioni | — |

Non anticipare la Fase 2. La Fase 1 deve essere **noiosa e solidissima**.
