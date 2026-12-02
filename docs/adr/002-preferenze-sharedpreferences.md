# ADR-002 — Preferenze con `SharedPreferences`, non DataStore

- **Stato:** accettato
- **Data:** 2026-12-02
- **Decisori:** maintainer del progetto
- **Chiude:** issue #5

## Contesto

Nel repository convivono due tipi di dati locali con esigenze diverse:

| Dato | Forma | Frequenza di scrittura | Serve un flusso reattivo? |
|---|---|---|---|
| Rubrica contatti | lista ordinata di oggetti, cresce nel tempo | rara (solo dal caregiver) | sì, tra schermate |
| Preferenze (PIN hash, flag kiosk, onboarding) | ~10 valori scalari | rara | no |

`AGENTS.md` §5.1 indicava **DataStore (Preferences)** come sostituto di `SharedPreferences`
nei nuovi file, senza però un ADR. Il piano dello Sprint 1 richiede di chiudere la scelta
prima di scrivere il codice, perché due meccanismi diversi nello stesso progetto sono
un debito che si paga per anni.

Vincoli che contano davvero:

- **API 21** e hardware da 1 GB di RAM, CPU dual-core: ogni dipendenza in più è tempo di
  build, byte di APK e superficie di crash su Fire OS 5.
- Le preferenze sono **scalari indipendenti**, senza relazioni né query.
- La CI è lenta rispetto al ciclo locale (non c'è JDK sulla macchina di sviluppo): una
  dipendenza nuova va validata con una build completa prima di poter essere usata.
- Su API 21–22 il Keystore supporta solo RSA e `EncryptedSharedPreferences` non è
  utilizzabile (ADR-001, `AGENTS.md` §11).

## Decisione

1. Le **preferenze** usano `SharedPreferences`, sempre dietro un unico wrapper
   (`data/AppPreferences.kt`), mai sparse nelle Activity.
2. La **rubrica** non usa preferenze: resta un file JSON versionato in `filesDir`
   (`data/ContactRepository.kt`, `ContactsCodec`).
3. **DataStore non entra nel progetto** finché non esiste un requisito che lo richieda.

## Conseguenze

### Positive

- **Zero dipendenze nuove**: nessun delta di APK, nessuna build CI da validare per una
  libreria in più.
- Funziona identico su API 21 e API 34, senza guardie.
- Scrittura per chiave già atomica (`apply()` aggiorna la mappa in memoria e scrive su
  disco in un thread di background); il file è uno solo e piccolo.
- Il wrapper centralizza i nomi delle chiavi: una futura migrazione tocca un file.

### Negative / costi

- Niente `Flow`: chi ha bisogno di reagire a un cambio deve leggere il valore al ritorno
  in foreground (`onResume`) o usare un listener. Accettabile: le preferenze cambiano solo
  quando il caregiver è nella sua schermata, e la home viene ricreata al rientro.
- L'API è sincrona e "vecchia": va incapsulata (punto 1 della decisione), non esposta.
- Un `commit()` sul main thread bloccherebbe: si usa **solo `apply()`**, salvo il caso in
  cui il chiamante debba sapere che la scrittura è su disco.

## Regole operative

- Solo `apply()`, mai `commit()` fuori da un thread di I/O esplicito.
- **Nessun segreto in chiaro**: il PIN del caregiver viene salvato come hash PBKDF2 con
  salt casuale (da implementare nello step 6), mai come testo.
- Le chiavi sono costanti private del wrapper, prefissate per area (`caregiver_`, `kiosk_`).
- Un valore mancante ha sempre un default esplicito: nessun `null` ambiguo.
- Se un giorno servisse un flusso reattivo per le preferenze, si rivaluta **con un nuovo
  ADR** e la misura del delta APK.

## Alternative scartate

- **DataStore (Preferences)** — tecnicamente superiore per reattività e API asincrona, ma
  aggiunge una dipendenza AndroidX (e il suo peso in APK) per ~10 valori scalari che
  nessuna schermata deve osservare in tempo reale. Il costo c'è subito, il beneficio no.
  Rivalutabile se nascono preferenze osservate da un servizio in background.
- **`EncryptedSharedPreferences`** — richiede API 23 e trascina Tink (~1 MB): escluso da
  ADR-001 e incompatibile con il dispositivo di riferimento.
- **Room anche per le preferenze** — un database per dieci booleani: viola `AGENTS.md` §5.2.
- **Tutto in preferenze (contatti inclusi)** — una lista ordinata e variabile dentro un
  `SharedPreferences` è fragile (nessun versioning dello schema, riscrittura dell'intero
  blob a ogni modifica) e rende i dati difficili da ispezionare e da migrare.

## Riferimenti

- Issue #5 — "ADR-002: DataStore vs SharedPreferences"
- `AGENTS.md` §4.1, §5.1, §5.2, §11
- `docs/adr/001-minsdk-21.md`
- `memory.md` §6 (decisioni), §8 (Sprint 1)
