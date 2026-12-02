## Cosa cambia

<!-- Una o due frasi. Se chiudi una issue, scrivi "Closes #123". -->

## Perché

<!-- Il problema che risolve, non la soluzione tecnica. -->

## Come l'hai verificato

- [ ] `./gradlew assembleDebug` passa
- [ ] `./gradlew lint` non introduce errori
- [ ] `./gradlew test` passa
- [ ] Provato su emulatore API 22
- [ ] Provato su hardware reale: <!-- modello e versione OS -->

## Impatto

| Voce | Valore |
|---|---|
| Dimensione APK prima → dopo | <!-- es. 4.1 MB → 4.3 MB, oppure "invariata" --> |
| Nuove permission | <!-- nessuna, oppure quali e perché --> |
| API > 21 usate | <!-- nessuna, oppure quali e con quale guardia SDK_INT --> |

## Checklist

- [ ] Nessuna nuova dipendenza (oppure: ADR aggiunto in `docs/adr/`)
- [ ] Stringhe in `strings.xml`, italiano + inglese
- [ ] Nessun `!!`, nessun `catch` vuoto
- [ ] `AGENTS.md` aggiornato se ho introdotto una convenzione nuova
- [ ] Ho letto `CONTRIBUTING.md`
