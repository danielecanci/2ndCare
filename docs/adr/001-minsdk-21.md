# ADR-001 — `minSdk 21` invece di 24

- **Stato:** accettato
- **Data:** 2026-12-02
- **Decisori:** maintainer del progetto

## Contesto

Il target iniziale dichiarato era Android 7.0 (API 24). Il dispositivo di test reale del
maintainer è un **Amazon Fire 7 (7ª generazione, 2017)**, che monta **Fire OS 5.6/5.7 su base
Android 5.1 Lollipop — API 22**. Non esiste aggiornamento ufficiale a Fire OS 6.

Con `minSdk 24` l'app **non si installerebbe** sul dispositivo di riferimento. Inoltre la
fascia di hardware recuperabile più interessante — Fire 7 5ª/7ª gen, Fire HD 8 5ª–7ª gen,
telefoni Android 5.x — è tutta sotto API 24.

## Decisione

Adottare **`minSdk = 21`** (Android 5.0 Lollipop).

`targetSdk` resta 34, `compileSdk` 34.

## Conseguenze

### Positive

- Il dispositivo di test di riferimento è supportato.
- Copertura stimata: la quasi totalità dei tablet Fire in circolazione e gran parte degli
  smartphone Android 5.x–6.x ancora funzionanti.
- Multidex **nativo** (disponibile da API 21), nessuna legacy multidex library.

### Negative / costi

- Superficie di test più ampia: serve un emulatore API 22 **e** API 24.
- Alcune API vanno usate solo dietro guardia (vedi sotto).
- Le librerie AndroidX che alzeranno il `minSdk` a 23+ in futuro andranno **pinnate**:
  è un debito tecnico da monitorare a ogni bump di dipendenza.
- Su API 21–22 il Keystore supporta solo RSA: la crittografia applicativa va progettata
  di conseguenza (vedi §Privacy).

## Guardie runtime obbligatorie

| API | Costrutto | Guardia |
|---|---|---|
| 23 | `AlarmManager.setExactAndAllowWhileIdle` | `SDK_INT >= 23` |
| 23 | `EncryptedSharedPreferences` | non usare; Keystore RSA + AES software |
| 26 | Notification channels | `SDK_INT >= 26` |
| 26 | `AdaptiveIconDrawable` | solo in `mipmap-anydpi-v26` |
| 29 | `foregroundServiceType` | dichiarato, richiesto da 34 |
| 33 | `POST_NOTIFICATIONS` runtime | `SDK_INT >= 33` |
| 34 | foreground service types obbligatori | `SDK_INT >= 34` |

TLS 1.2 su API 21 è abilitato da **OkHttp** tramite `Platform`/`ConnectionSpec`: è un motivo
in più per usare OkHttp e non `HttpsURLConnection`.

## Alternative scartate

- **`minSdk 24`** — esclude il dispositivo di test e i Fire più diffusi. Scartata.
- **`minSdk 22`** — copre Fire OS 5 ma perde i telefoni Android 5.0, senza guadagni tecnici
  reali rispetto a 21 (multidex nativo c'è già da 21).
- **Due flavor (`legacy` API 21 + `modern` API 24)** — moltiplica la matrice di test e la CI
  per un beneficio marginale. Rivalutabile solo se emergono problemi specifici di API 21.

## Riferimenti

- Fire 7 (7ª gen) — 1 GB RAM, 1024×600, Fire OS 5.6 (Android 5.1)
- `AGENTS.md` §4.2, §11
