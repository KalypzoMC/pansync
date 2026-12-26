# s03-uebergabe

**Ergebnis: bestanden**

- Datum: 26.12.2026 03:09:46
- Commit: 4bfcc97
- Versionen: FIM-Fabric-0.8.0+mc26.3.jar, craft-engine-paper-plugin-26.11.jar, leaf-26.3-44.jar, pantheon-paper-0.7.0.jar, pantheon-velocity-0.7.0.jar
- Erwartet: Alle Wechsel enden mit einer Übernahme, nach Abbrüchen klappt der nächste Login

## Ablauf

- **Blob 4000 Bytes:** 100 Wechsel in 24 s
- ✅ Alle Wechsel übernommen (4000)
- Pre-Login auf B: Median 4 ms, p95 9 ms, Maximum 125 ms, 100 Werte
- Join auf B bis Quit auf A: Median -259 ms, p95 -239 ms, Maximum -192 ms, 100 Werte
- Sperre: Join auf B bis Übernahme: Median 22 ms, p95 61 ms, Maximum 76 ms, 100 Werte
- Quit auf A vor dem Join auf B: 100 von 100
- Stand im Speicher bei der Übernahme veraltet: 0 von 100
- Wachstum von pantheon_idempotency: 7.0 kB pro Wechsel
- **Blob 70000 Bytes:** 100 Wechsel in 20 s
- ✅ Alle Wechsel übernommen (70000)
- Pre-Login auf B: Median 4 ms, p95 6 ms, Maximum 8 ms, 100 Werte
- Join auf B bis Quit auf A: Median -253 ms, p95 -235 ms, Maximum -232 ms, 100 Werte
- Sperre: Join auf B bis Übernahme: Median 24 ms, p95 57 ms, Maximum 115 ms, 100 Werte
- Quit auf A vor dem Join auf B: 100 von 100
- Stand im Speicher bei der Übernahme veraltet: 0 von 100
- Wachstum von pantheon_idempotency: 75.1 kB pro Wechsel
- **Blob 500000 Bytes:** 100 Wechsel in 21 s
- ✅ Alle Wechsel übernommen (500000)
- Pre-Login auf B: Median 13 ms, p95 16 ms, Maximum 19 ms, 100 Werte
- Join auf B bis Quit auf A: Median -254 ms, p95 -237 ms, Maximum -231 ms, 100 Werte
- Sperre: Join auf B bis Übernahme: Median 22 ms, p95 49 ms, Maximum 68 ms, 100 Werte
- Quit auf A vor dem Join auf B: 100 von 100
- Stand im Speicher bei der Übernahme veraltet: 0 von 100
- Wachstum von pantheon_idempotency: 519.9 kB pro Wechsel
- ✅ Nach jedem Abbruch mitten im Wechsel übernimmt der nächste Login
