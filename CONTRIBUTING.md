# Contribuire a 2ndCare

Grazie per l'interesse. Questo progetto esiste per persone anziane che altrimenti
resterebbero senza un modo semplice di chiedere aiuto: il codice che entra qui ha un
impatto diretto su qualcuno.

Prima di scrivere una riga, leggi [`AGENTS.md`](AGENTS.md): contiene i vincoli tecnici
(hardware, `minSdk 21`, divieto di Google Play Services) e le regole di stile.

---

## Prima di aprire una PR

1. Apri **prima una issue**, anche solo per dire "vorrei lavorare su questo". Evita
   lavoro duplicato e discussioni a PR già scritta.
2. Cerca tra le issue con etichetta `good first issue` se è il tuo primo contributo.
3. Per modifiche grandi (architettura, nuove dipendenze, cambio di `minSdk`) serve un
   **ADR** in `docs/adr/`: apri la issue e discutetene prima.

## Ambiente

| Strumento | Versione |
|---|---|
| JDK | **17** |
| Android SDK Platform | 34 |
| Android Studio | Ladybug o successivo (consigliato) |
| Gradle | non installarlo: c'è il wrapper |

## Build e test

```bash
cd android-launcher

./gradlew assembleDebug        # APK di debug
./gradlew lint                 # lint (deve restare pulito)
./gradlew test                 # test unitari
```

Su Windows: `gradlew.bat` al posto di `./gradlew`.

La CI (`.github/workflows/ci.yml`) esegue gli stessi comandi: se passa in locale, passa
anche lì.

## Provare su hardware reale

Il target di riferimento è un **Amazon Fire 7 7ª gen** con Fire OS 5 (Android 5.1).
Non ha Play Store: si installa via ADB.

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**Attenzione:** ogni build della CI genera una nuova chiave di debug. Se aggiorni
un'installazione esistente ottieni `INSTALL_FAILED_UPDATE_INCOMPATIBLE`. In quel caso:

```bash
adb uninstall org.secondcare.launcher
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

La procedura completa (debug USB, launcher predefinito, modalità chiosco) è in
[`docs/provisioning.md`](docs/provisioning.md).

### Cosa testare prima di una PR

| Se tocchi… | Prova su… |
|---|---|
| UI, layout, colori | Fire 7 reale, font scale 200%, TalkBack |
| permessi, servizi, avvio | Fire 7 reale + emulatore API 22 |
| solo logica pura | `./gradlew test` basta |

Se non hai l'hardware, scrivilo nella PR: è un'informazione utile, non un problema.

## Cosa accettiamo

- Correzioni di bug, anche piccole.
- Miglioramenti di accessibilità: contrasto, dimensioni, TalkBack, font scaling.
- Supporto a nuovi dispositivi legacy, con il modello e la versione di OS nel messaggio.
- Traduzioni, documentazione, ADR.
- Test.

## Cosa non accettiamo

- **Nuove dipendenze senza ADR** e senza aver misurato il delta di dimensione dell'APK.
- Google Play Services, Firebase, SDK di analytics o crash reporting.
- Jetpack Compose, Hilt, Retrofit (vedi `AGENTS.md` §5.2).
- Codice che alza il `minSdk`.
- Refactoring "di stile" su file che funzionano: preferiamo modifiche chirurgiche.
- Stringhe hardcoded: tutto in `strings.xml`.

## Stile

- Kotlin, 4 spazi, max 120 colonne, ktlint.
- Identificatori e commenti in inglese; stringhe UI e documentazione in italiano.
- Commenti che spiegano **perché**, non cosa fa il codice.
- Mai `!!`, mai `catch (e: Exception) {}` vuoto.

## Commit

[Conventional Commits](https://www.conventionalcommits.org/):

```
feat(ui): add contact photo to call button
fix(service): retry websocket after network loss
perf(launcher): reduce cold start below 1.2s
docs(adr): add ADR-002 on preference storage
```

Un commit = un cambiamento logico. Niente commit "wip" o "fix typo" mescolati a codice.

## Checklist PR

La stessa della Definition of Done in `AGENTS.md` §13:

- [ ] `./gradlew assembleDebug` passa
- [ ] `./gradlew lint` non introduce errori
- [ ] nessuna nuova permission non giustificata
- [ ] nessuna API > 21 senza guardia `SDK_INT`
- [ ] stringhe in `strings.xml` (italiano + inglese)
- [ ] delta di dimensione APK misurato, se hai aggiunto dipendenze
- [ ] `AGENTS.md` o un ADR aggiornati, se hai cambiato una convenzione

---

Domande? Apri una issue con etichetta `question`. Non serve essere esperti di Android
per contribuire: serve rispetto per chi userà il software.
