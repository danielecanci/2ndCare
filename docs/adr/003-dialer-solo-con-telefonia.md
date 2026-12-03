# ADR-003 — Il dialer si apre solo sui dispositivi con modulo telefonico

- **Stato:** accettato
- **Data:** 2026-12-03
- **Decisori:** maintainer del progetto
- **Nasce da:** test hardware della PR #10 sul Fire 7 7ª gen (Fire OS 5 / API 22)

## Contesto

Il Fire 7 di riferimento è un tablet **solo Wi-Fi**: non ha modulo telefonico, non ha SIM e
non ha un dialer di sistema. L'app deve comunque restare installabile e utile
(`<uses-feature android:name="android.hardware.telephony" android:required="false" />`).

Durante il test della PR #10 è emerso un comportamento non previsto:

- `Intent.ACTION_DIAL` (e `ACTION_CALL`) con schema `tel:` **non** fallisce con
  `ActivityNotFoundException`;
- Fire OS 5 lo consegna a **Skype**, preinstallato e ormai dismesso;
- Skype si apre sul login Microsoft e blocca l'anziano in una schermata che non ha nulla a
  che vedere con la chiamata.

La causa è che `resolveActivity(ACTION_DIAL)` trova Skype: l'app è registrata su `tel:`
anche se il dispositivo non può telefonare. La sola presenza di un handler `tel:` non
dimostra quindi che il dispositivo sia in grado di chiamare.

Il problema riguarda sia l'SOS sia il tocco normale su un contatto: entrambi passavano da
`ACTION_DIAL` senza guardare il modulo telefonico.

## Decisione

1. `DeviceCapabilities` espone `canOpenDialer = hasTelephony && hasDialer`. Il dialer si
   considera utilizzabile **solo** se il dispositivo dichiara `FEATURE_TELEPHONY`.
2. `SosDialPlan` sceglie `Dial` solo quando `canOpenDialer` è vero. Su un tablet Wi-Fi
   sceglie `ShowNumber`: nome e numero in grande, con beep e annuncio per TalkBack.
3. Il tocco normale su un contatto usa `SosDialPlan.forContactTap`, che non fa mai una
   chiamata diretta e applica la stessa regola: `Dial` solo con modulo telefonico,
   altrimenti `ShowNumber`.
4. `ACTION_CALL` resta riservato all'SOS e richiede telefono, SIM e `CALL_PHONE`.
5. Se nonostante i controlli l'intent fallisce (`ActivityNotFoundException`,
   `SecurityException`), la UI degrada a `ShowNumber` invece di mostrare un errore tecnico.

## Conseguenze

### Positive

- Sul Fire 7 l'anziano non finisce più nel login di Skype: vede il numero da comporre.
- Su un telefono il comportamento resta quello atteso: dialer o chiamata diretta.
- La regola è nella logica pura (`SosDialPlan`, `DeviceCapabilities`), quindi è coperta da
  test JVM e non dipende dal nome del package Skype.
- Il fallback è lo stesso per SOS e contatti: una sola schermata da capire.

### Negative / costi

- Su un dispositivo con modulo telefonico ma senza dialer funzionante si mostra il numero
  invece di tentare il dialer. È il comportamento voluto: meglio un numero leggibile che
  un'app sbagliata.
- `hasTelephony` può essere falso su alcuni dispositivi che chiamano solo via VoIP. In quel
  caso l'app mostra il numero; è una scelta di sicurezza, non un bug.
- La schermata del numero non chiama da sola: serve una persona accanto o un altro
  apparecchio. È il compromesso accettato per non aprire Skype.

## Alternative scartate

- **Filtrare Skype per nome del package** — fragile e specifico del vendor; il prossimo
  tablet potrebbe avere un'altra app dismessa registrata su `tel:`.
- **Usare sempre `ACTION_DIAL` e gestire l'errore** — su Fire OS non c'è errore: Skype si
  apre e resta lì. La gestione dell'eccezione non basta.
- **Mostrare sempre il numero, anche sui telefoni** — peggiora l'uso normale e rende l'SOS
  inutile dove potrebbe chiamare davvero.
- **Richiedere la SIM per aprire il dialer** — un telefono senza SIM può comunque comporre
  numeri di emergenza; la presenza del modulo telefonico è il criterio giusto.

## Riferimenti

- Test hardware PR #10 — Fire 7 7ª gen, Fire OS 5, solo Wi-Fi
- `core/DeviceCapabilities.kt`, `core/SosDialPlan.kt`, `ui/HomeActivity.kt`
- `memory.md` §7 (sessione 8), §10 (trappole)
- `docs/provisioning.md` §6 (nota di campo)
