# Changelog

Tutti i cambiamenti rilevanti del progetto sono documentati qui.

Il formato segue [Keep a Changelog](https://keepachangelog.com/it/1.1.0/)
e il progetto aderisce a [Semantic Versioning](https://semver.org/lang/it/).

Il progetto è in **alpha**: l'API e il formato dei dati possono cambiare senza preavviso.

## [Unreleased]

### Verified

- Installazione, avvio, rotazione schermo, font di sistema al 200%, VoiceView e riavvio su
  **Amazon Fire 7 7ª generazione (Fire OS 5 / Android 5.1)**. Avvio a freddo 1623 ms in
  build debug, nessun crash. `minSdk 21` confermato sul dispositivo di riferimento.

### Added

- Rubrica contatti: griglia a 2 colonne (max 5 contatti + SOS), foto ridotte a 512 px con
  fallback sull'iniziale, nome a 24 sp, TalkBack "Chiama &lt;nome&gt;", chiamata con
  `ACTION_DIAL` senza permessi.
- Schermata caregiver protetta da PIN (PBKDF2-HMAC-SHA1, salt casuale, blocco dopo 5
  tentativi), raggiungibile con 5 tap nell'angolo; aggiunta e rimozione contatti con foto.
- Modello `Contact` e `ContactRepository`: rubrica persistita in `filesDir/contacts/contacts.json`,
  con scritture atomiche, versione dello schema e rifiuto esplicito dei file corrotti.
- SOS con doppia conferma: pressione di 2 secondi, countdown di 3 secondi annullabile e
  annuncio per TalkBack. Contatti di emergenza in ordine di preferenza, con fallback al
  primo contatto completo.
- Fallback senza telefono: se il dispositivo non ha modulo telefonico, SIM o dialer (Fire 7),
  l'SOS mostra nome e numero in grande invece di chiudersi con un errore.
- Permesso `CALL_PHONE` richiesto dalla schermata caregiver; se manca, l'SOS apre il dialer
  o mostra il numero.
- Test unitari JVM su modello, codec, repository, PIN, campionamento foto, 5 tap e sequenza
  SOS (73 test).
- `ADR-002`: preferenze con `SharedPreferences` dietro wrapper, DataStore escluso.

## [0.1.0] - 2026-12-02

Prima versione pubblica. Non è un'app utilizzabile: è lo scheletro verificabile su cui
costruire la Fase 1.

### Added

- Licenza GNU GPL v3.0.
- `AGENTS.md`: vincoli hardware, architettura, regole UI per anziani, budget di prestazioni.
- `docs/adr/001-minsdk-21.md`: motivazione del target Android 5.0 (Fire OS 5).
- `docs/provisioning.md`: procedura ADB e modalità chiosco per il Fire 7.
- Progetto Gradle 8.7 + AGP 8.5.2 + Kotlin 1.9.24, con wrapper incluso.
- `minSdk 21`, `targetSdk 34`, core library desugaring.
- R8 full mode e `shrinkResources` nella build di release.
- ViewBinding e dependency injection manuale tramite `object Graph`.
- `HomeActivity` come launcher, con tre azioni segnaposto.
- Palette ad alto contrasto (WCAG AAA) e touch target da 120 dp.
- Icone launcher PNG su cinque densità.
- Localizzazione italiano e inglese.
- CI GitHub Actions: build, lint, test e APK come artefatto.
- Workflow di release: APK allegato alle GitHub Releases.

### Known issues

- Le tre azioni della home non fanno nulla: mostrano "Funzione in arrivo".
- L'APK è firmato con la chiave di debug generata in CI: aggiornare un'installazione
  esistente richiede prima `adb uninstall org.secondcare.launcher`.
- Nessun test automatico oltre alla compilazione.

[Unreleased]: https://github.com/danielecanci/2ndCare/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/danielecanci/2ndCare/releases/tag/v0.1.0
