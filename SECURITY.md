# Sicurezza

2ndCare gestisce dati di persone anziane: contatti di familiari, promemoria sanitari,
posizione del dispositivo, comunicazioni. Una vulnerabilità qui non è un problema tecnico
astratto.

## Segnalare una vulnerabilità

**Non aprire una issue pubblica.**

Apri un avviso privato:
https://github.com/danielecanci/2ndCare/security/advisories/new

Se non riesci, scrivi al maintainer indicato nel profilo GitHub
[@danielecanci](https://github.com/danielecanci).

Includi, se possibile:

- versione di 2ndCare e del sistema (Fire OS / Android);
- dispositivo;
- passi per riprodurre;
- impatto stimato.

## Cosa consideriamo in scope

| Area | Esempi |
|---|---|
| Dati personali | Esfiltrazione di contatti, promemoria, cronologia chiamate |
| Autenticazione | Bypass del PIN caregiver, uscita dalla modalità chiosco |
| Rete | Mancata validazione TLS, invio di dati in chiaro, downgrade |
| Permessi | Escalation oltre le permission dichiarate |
| Supply chain | Dipendenze compromesse, build non riproducibile |
| Aggiornamenti | Installazione di un APK non firmato dal progetto |

## Fuori scope

- Vulnerabilità del sistema operativo o del firmware Amazon (segnalale ad Amazon).
- Attacchi che richiedono accesso fisico prolungato e root.
- Denial of service su un dispositivo già compromesso.
- Problemi di sicurezza di app di terze parti.

## Tempi di risposta

Progetto volontario, senza garanzie di SLA. Obiettivo: **riscontro entro 72 ore**,
correzione o piano entro 30 giorni per i problemi confermati.

Non esiste un programma di bug bounty: non c'è denaro, ma c'è riconoscimento pubblico
(nel `CHANGELOG` e nelle note di rilascio) se lo desideri.

## Versioni supportate

Il progetto è in **alpha**. Solo l'ultima release è supportata.
