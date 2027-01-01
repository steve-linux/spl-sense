# Fonometri Android sul mercato

Ricerca del 26 dicembre 2026, basata sulle schede degli store e sui siti indicati. Le app non sono
state provate. "–" significa che la fonte non ne parla.

| App | Costo | Ponderazione | Leq / picco | Spettro | Calibrazione | Esportazione | Dose |
|---|---|---|---|---|---|---|---|
| [Decibel X](https://play.google.com/store/apps/details?id=com.skypaw.decibel&hl=en_SG) | Gratis con pubblicità, funzioni Premium | A, B, C, Z, ITU-R 468 | sì / sì | FFT, barre, spettrogramma | Lineare, ottave e terzi, profili, file per microfoni esterni | PDF, CSV, HTML, PNG | NIOSH, OSHA |
| [Sound Meter: dB & Spectrum](https://play.google.com/store/apps/details?id=com.androho.decibelmeter&hl=en_GB) | Gratis con pubblicità, Pro una tantum | A, Z | sì / – | Sì, con frequenza dominante | Guidata, verifica su due punti | CSV, immagine | – |
| [Sound Meter Pro (TinyLab)](https://play.google.com/store/apps/details?id=com.tinylabstudio.soundmeterpro&hl=en) | Con pubblicità | A, C, Z | sì / sì | – | Scostamento ±20 dB, profili | CSV | Solo limiti di riferimento |
| [NoiseCapture](https://f-droid.org/en/packages/org.noise_planet.noisecapture/) | Gratis, GPL-3.0 | A | sì / – | – | Automatica da un altro telefono calibrato | – | – |
| [OpeNoise](https://developers.italia.it/en/software/25ace215-6bb7-43a0-bd05-a33962d2df70.html) | Gratis, GPL-3.0 | A | – / – | Terzi d'ottava e FFT | Per confronto, condivisa con la comunità | File di testo | – |

Prezzi: le schede consultate non mostrano gli importi per Android. Una
[pagina di un concorrente](https://howloud.org/guides/best-decibel-meter-apps/) riporta per Decibel X
su App Store 5,99 $ al mese o 49,99 $ all'anno (ottobre 2026).

## Cosa ne abbiamo ricavato

- **Presenti in tutte le app migliori e quindi incluse:** ponderazioni, Leq, grafico, storico, calibrazione.
- **Spesso a pagamento o con pubblicità, qui incluse:** dose, terzi d'ottava, esportazione, profilo per microfono.
- **Punto debole comune:** il microfono. Uno
  [studio del NIOSH](https://pmc.ncbi.nlm.nih.gov/articles/PMC4659422) segnala una forte variabilità
  tra telefoni Android diversi. Per questo la calibrazione è una sezione principale dell'app.

## Aggiunte nella versione 0.2

- File di calibrazione in frequenza per microfoni esterni e correzione per bande d'ottava
- Rapporto PDF
- Spettrogramma
- Livello sovrapposto a foto e video

## Aggiunte nella versione 0.3

- Sei visualizzazioni del livello. Le cifre grandi con colori verde, ambra e rosso riprendono l'uso dei
  sistemi professionali come [NTi Audio XL View](https://www.nti-audio.com/en/products/software/projector-pro);
  le altre seguono i tipi comuni tra app e strumenti: ago, barre, istogramma nel tempo e tabella dei valori.
- Taratura automatica con lettura del display di un fonometro. Nelle schede delle app confrontate non
  compare; Sound Meter: dB & Spectrum ha una procedura guidata, NoiseCapture si calibra da un altro telefono.

## Aggiunte nella versione 0.4

- Avviso quando il livello resta oltre una soglia, come in Sound Meter: dB & Spectrum
- Spettro FFT a banda stretta, come in Decibel X, OpeNoise e Sound Meter: dB & Spectrum

## Aggiunte nella versione 0.5

- Tempo di riverbero, generatore di segnali e piantina con i punti di misura
- Monitoraggio lungo con Lden, note durante la misura e confronto tra due sessioni
- Posizione facoltativa senza Internet e correzione per terzi d'ottava

## Aggiunte nella versione 0.6

- Riquadri a scelta su foto e video: grafico, spettro, soglia, testo e posizione
- Foto collegate alla misura e foto automatica al superamento della soglia
- Tenuta del massimo sullo strumento, con durata a scelta
- Leq mobile da 1 a 60 minuti con limite, margine, previsione e differenza tra regia e pubblico, come nei
  sistemi per eventi

## Aggiunte nella versione 0.7

- Schizzo della stanza disegnato nell'app, con misure in metri e libreria di 15 oggetti, su cui segnare i livelli

## Non ancora incluse

- Ponderazioni B e ITU-R 468
- Esportazione HTML
- Mappa delle misure dentro l'app: richiederebbe Internet
