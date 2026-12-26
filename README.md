# SPL Sense

Fonometro per Android con calibrazione. Senza pubblicità, account né accesso a Internet:
l'audio viene analizzato sul telefono e non viene mai registrato.

## Funzioni

- Livello in tempo reale con ponderazione A, C o Z e costante di tempo Fast o Slow
- Leq, minimo, massimo, picco C, L10, L50 e L90
- Spettro in terzi d'ottava da 31,5 Hz a 16 kHz, frequenza dominante e spettrogramma
- Dose NIOSH e OSHA, LEX,8h
- Calibrazione per confronto con uno strumento di riferimento, con avviso se il suono non è costante
- Scelta del microfono (integrato, USB, cuffie con filo), ciascuno con la propria correzione
- Correzione in frequenza, con il file del microfono esterno (`.txt`, `.cal`, `.frd`) o per bande d'ottava
- Foto e video con il livello sovrapposto (i video sono senza audio)
- Misura anche a schermo spento
- Storico delle sessioni, esportazione CSV (una riga al secondo) e rapporto PDF
- Avvisi per saturazione e microfono bloccato
- Italiano e inglese, tema chiaro e scuro

Il confronto con le app sul mercato è in [docs/confronto-app.md](docs/confronto-app.md).

## Come calibrare

1. Avvia una misura e apri **Calibrazione**.
2. Riproduci un suono costante, con il telefono accanto al fonometro di riferimento.
   Con un calibratore acustico (94 dB a 1 kHz) serve un microfono esterno che entri nel calibratore.
3. Scrivi il livello di riferimento, con la stessa ponderazione, e premi **Misura 5 secondi**.
4. Applica la correzione.

Questa correzione sistema il livello, non la risposta in frequenza. Per quella, nella stessa schermata,
carica il file di calibrazione del microfono oppure correggi le bande d'ottava con un rumore rosa.

Del file si usa la differenza rispetto a 1 kHz: la sensibilità assoluta eventualmente indicata
nell'intestazione viene ignorata, quindi il livello va calibrato comunque.

## Quanto è precisa

Senza calibrazione l'app parte dalla sensibilità che Android prescrive o raccomanda ai produttori:

| Ingresso | Riferimento | Fonte |
|---|---|---|
| `UNPROCESSED` | 94 dB SPL = RMS 520 su 16 bit | [CDD 5.11](https://android.googlesource.com/platform/compatibility/cdd/+/refs/tags/android-9.0.0_r9/5_multimedia/5_11_unprocessed-audio.md), obbligatorio |
| `VOICE_RECOGNITION` | 90 dB SPL = RMS 2500 su 16 bit | [CDD 5.4.2](https://android.googlesource.com/platform/compatibility/cdd/+/refs/tags/android-mainline-12.0.0_r98/5_multimedia/5_4_audio-recording.md), raccomandato |

I filtri A e C rispettano nei test le tolleranze di classe 1 della IEC 61672-1 alle frequenze
d'ottava da 31,5 Hz a 16 kHz. Questo riguarda solo il calcolo: il microfono del telefono non è
certificato, quindi l'app **non** è un fonometro di classe 1 o 2 e non va usata per perizie o per
la sicurezza sul lavoro. Le dosi usano l'LAeq di ogni secondo e sono indicative.

## Struttura

- `core`: filtri, livelli, spettro, dose, calibrazione e formato CSV. Kotlin puro, senza Android.
- `app`: microfono, servizio in primo piano e interfaccia Compose.

## Compilare

Servono JDK 17 o successivo e Android SDK 36.

```sh
./gradlew :app:assembleDebug
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
```

I test dell'app salvano le schermate in `app/build/screenshots`. `app/debug.keystore` è una chiave
di solo sviluppo, uguale per tutte le build di prova; per il Play Store ne serve una privata.

## Licenza

SPL Sense è software libero, distribuito con licenza [GNU GPL versione 3](LICENSE).
Le librerie usate (AndroidX, CameraX, Kotlin) hanno licenza Apache 2.0, compatibile con la GPL 3.
