<img src="docs/icona/icona-512.png" alt="" width="96">

# SPL Sense

Fonometro per Android con calibrazione. Senza pubblicità, account né accesso a Internet:
l'audio viene analizzato sul telefono e non viene mai registrato.

## Scaricare

L'APK è nella pagina [Releases](https://github.com/steve-linux/spl-sense/releases/latest). Serve Android 8 o
successivo; al primo avvio Android chiede di consentire l'installazione da questa origine.

## Manuale

Il [manuale d'uso](docs/manuale.md) spiega ogni schermata, la calibrazione, i valori misurati e le esportazioni.

Si può anche [scaricare in PDF](https://github.com/steve-linux/spl-sense/raw/main/docs/SPL-Sense-manuale.pdf).
Il PDF si rigenera dopo ogni modifica del manuale con `python3 docs/manuale/pdf.py`.

## Funzioni

- Livello in tempo reale con ponderazione A, C o Z e costante di tempo Fast o Slow
- Sei visualizzazioni a scelta: arco, ago, cifre grandi, barre A/C/Z, andamento, tabella
- Leq, minimo, massimo, picco C, L10, L50 e L90
- Spettro in terzi d'ottava da 31,5 Hz a 16 kHz e spettrogramma
- Spettro FFT con righe ogni 2,9 Hz, media, tenuta dei massimi, cursore ed elenco dei toni principali
- Avviso di soglia silenzioso, a schermo o con notifica, con numero e durata dei superamenti
- Limite dell'evento: Leq degli ultimi 1–60 minuti con margine e previsione, colori legati al limite
- Differenza tra regia e pubblico, misurata con un rumore rosa o scritta a mano, separata per A e C
- Dose NIOSH e OSHA, LEX,8h
- Tempo di riverbero (RT60) per ottave da 125 Hz a 8 kHz, con media di più misure e curva di decadimento
- Generatore di rumore rosa e bianco, toni e sweep, sul canale sinistro, destro o entrambi
- Piantina: livelli misurati nei punti toccati su un'immagine, con uniformità ed esportazione
- Monitoraggio lungo con arresto automatico e livelli Lday, Levening, Lnight e Lden
- Note durante la misura, riportate su grafico, PDF e CSV
- Confronto tra due sessioni salvate
- Posizione facoltativa, senza Internet, con esportazione KML per Google Earth
- Calibrazione per confronto con uno strumento di riferimento, con avviso se il suono non è costante
- Taratura automatica: la fotocamera legge il display di un fonometro professionale
- Scelta del microfono (integrato, USB, cuffie con filo), ciascuno con la propria correzione
- Correzione in frequenza, con il file del microfono esterno (`.txt`, `.cal`, `.frd`) o per ottave e terzi d'ottava
- Segno sul livello massimo recente, con durata a scelta
- Foto e video con livello, grafico, spettro, testo e soglia a scelta (i video sono senza audio)
- Foto collegate alla misura, nello storico e nel PDF, anche scattate da sole oltre la soglia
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

### Taratura automatica

In **Calibrazione**, **Inquadra il fonometro** confronta da solo i due strumenti: la fotocamera legge le
cifre del display mentre il telefono misura lo stesso suono. Servono 15 secondi di letture valide. L'app
calcola il ritardo del display, scarta le letture anomale e rifiuta il risultato se il suono è troppo
debole, se gli strumenti non vanno insieme o se la differenza cambia con il livello.

Legge display a sette segmenti e a caratteri normali. Il riconoscimento è scritto per questo progetto,
funziona sul telefono e non salva immagini. Riflessi, cifre sfocate o caratteri insoliti possono impedirlo:
controlla sempre il valore letto prima di avviare.

### Risposta in frequenza

La correzione del livello, automatica o a mano, sistema il livello, non la risposta in frequenza. Per questa, nella stessa schermata,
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

- `core`: filtri, livelli, spettro, dose, calibrazione, lettura dei display e formato CSV. Kotlin puro, senza Android.
- `app`: microfono, fotocamera, servizio in primo piano e interfaccia Compose.

## Compilare

Servono JDK 17 o successivo e Android SDK 36.

```sh
./gradlew :app:assembleDebug
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
```

I test dell'app salvano le schermate in `app/build/screenshots`.

Gli APK pubblicati sono firmati con una chiave privata che non è nel repository. Una versione compilata da te
ha una firma diversa, quindi per passare dall'una all'altra bisogna disinstallare l'app.

## Licenza

SPL Sense è software libero, distribuito con licenza [GNU GPL versione 3](LICENSE).
Le librerie usate (AndroidX, CameraX, Kotlin) hanno licenza Apache 2.0, compatibile con la GPL 3.

## Sito

La cartella `site` contiene il sito, in HTML statico senza compilazione. `netlify.toml` indica a Netlify
di pubblicarla così com'è. Il download dell'app rimanda alle versioni pubblicate su GitHub.

Su GitHub Pages il sito si apre da `index.html` nella radice, che porta a `site/`. Le righe con classe `next` in
`site/index.html` indicano le funzioni non ancora scaricabili: vanno tolte quando esce la versione che le contiene.

## Prova web

La cartella `web` contiene una prova per il browser, pensata per capire se su iPhone la misura è stabile:
livello, Leq, spettro, calibrazione, prova di stabilità e confronto a due livelli. Si pubblica con GitHub Pages,
separata dal sito; `web/netlify.toml` serve se la si vuole mettere su Netlify. I calcoli sono riscritti in JavaScript da `core`; si provano con `npm test` in `web`.
Safari può elaborare il suono del microfono anche quando gli si chiede di non farlo, quindi i valori vanno verificati.
