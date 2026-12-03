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

Alla prima pressione del tasto Home, Fire OS chiede quale launcher usare.
In alternativa, da ADB:

```bash
adb shell cmd package set-home-activity org.secondcare.launcher/.ui.HomeActivity
```

Se il comando non è supportato su Fire OS 5, la selezione manuale è l'unica via.

> **Attenzione:** impostando 2ndCare come launcher predefinito, l'utente non vede più
> l'interfaccia Amazon. Per tornare indietro serve ADB o la *kiosk escape* (Fase 1).

## 4. Disattivare le ottimizzazioni della batteria

Fire OS termina i servizi in background in modo aggressivo.

```bash
adb shell dumpsys deviceidle whitelist +org.secondcare.launcher
```

Ripetere dopo ogni aggiornamento importante del sistema.

## 5. Modalità chiosco (Fase 1, prevista)

Due livelli, in ordine di preferenza.

### 5.1 Device owner — il più solido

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

### 5.2 Lock task senza device owner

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

## 7. Checklist finale

- [ ] Wi-Fi configurato e stabile
- [ ] 2ndCare impostato come launcher predefinito
- [ ] Esenzione batteria attiva
- [ ] Luminosità fissa e blocco schermo disattivato
- [ ] Volume al massimo (il feedback sonoro è parte dell'accessibilità)
- [ ] Contatti di emergenza inseriti dal caregiver
- [ ] Prova di riavvio: l'app deve tornare su da sola entro pochi secondi
