# Manuale d'uso di SPL Sense

Versione dell'app: **0.7.0** · Android 8 o successivo

**[Scarica il manuale in PDF](https://github.com/steve-linux/spl-sense/raw/main/docs/SPL-Sense-manuale.pdf)**

**SPL** sta per *Sound Pressure Level*, in italiano **livello di pressione sonora**: è la grandezza, espressa in
decibel, che misura quanto è forte un suono. **Sense** in inglese vuol dire "percepire".

SPL Sense trasforma il telefono in un fonometro: misura il livello sonoro in decibel, analizza le
frequenze, salva le misure e le esporta. Questo manuale spiega ogni schermata, la calibrazione e il
significato dei valori.

> [!WARNING]
> SPL Sense **non è un fonometro certificato** di classe 1 o 2. Non usarlo per perizie, verifiche di
> legge o sicurezza sul lavoro. Senza calibrazione la lettura può sbagliare di diversi dB.

## Indice

Ogni voce porta alla sezione corrispondente, e a fine capitolo trovi il link per tornare qui.

**Cerchi qualcosa di preciso?**
[Fare la prima misura](#2-la-prima-misura) ·
[Calibrare](#7-calibrazione) ·
[Ricevere un avviso](#impostare-lavviso) ·
[Trovare un fischio o un ronzio](#trovare-un-fischio-o-un-ronzio) ·
[Creare un PDF](#rapporto-pdf) ·
[Misurare il riverbero](#tempo-di-riverbero) ·
[Disegnare una sala](#disegnare-la-stanza) ·
[Misurare per 24 ore](#giorno-e-notte) ·
[Risolvere un problema](#12-problemi-e-soluzioni) ·
[Capire il Leq](#che-cosè-il-leq) ·
[Capire una sigla](#13-glossario)

1. [Installazione e permessi](#1-installazione-e-permessi)
   - [Installare l'app](#installare-lapp)
   - [Aggiornare l'app](#aggiornare-lapp)
   - [Permessi richiesti](#permessi-richiesti)
2. [La prima misura](#2-la-prima-misura)
   - [Le cinque schede](#le-cinque-schede)
   - [Misurare in cinque passi](#misurare-in-cinque-passi)
   - [Posizionare il telefono](#posizionare-il-telefono)
3. [Scheda Misura](#3-scheda-misura)
   - [Ponderazione A, C e Z](#ponderazione-a-c-e-z)
   - [Fast e Slow](#fast-e-slow)
   - [Le sei visualizzazioni](#le-sei-visualizzazioni)
   - [Tieni il massimo](#tieni-il-massimo)
   - [I valori della sessione](#i-valori-della-sessione)
   - [Che cos'è il Leq](#che-cosè-il-leq)
   - [Messaggi di stato](#messaggi-di-stato)
   - [Note durante la misura](#note-durante-la-misura)
   - [Salvare la posizione](#salvare-la-posizione)
   - [Misurare a schermo spento](#misurare-a-schermo-spento)
   - [Dose ed esposizione](#dose-ed-esposizione)
4. [Avviso di soglia e limite dell'evento](#4-avviso-di-soglia-e-limite-dellevento)
   - [Impostare l'avviso](#impostare-lavviso)
   - [Come conta i superamenti](#come-conta-i-superamenti)
   - [Limite dell'evento](#limite-dellevento)
   - [Differenza tra regia e pubblico](#differenza-tra-regia-e-pubblico)
5. [Foto e video con il livello](#5-foto-e-video-con-il-livello)
   - [Scegliere i riquadri](#scegliere-i-riquadri)
   - [Scattare una foto](#scattare-una-foto)
   - [Foto automatica](#foto-automatica)
   - [Registrare un video](#registrare-un-video)
6. [Scheda Spettro](#6-scheda-spettro)
   - [Frequenza dominante](#frequenza-dominante)
   - [Terzi d'ottava](#terzi-dottava)
   - [Spettro FFT](#spettro-fft)
   - [Spettrogramma](#spettrogramma)
   - [Trovare un fischio o un ronzio](#trovare-un-fischio-o-un-ronzio)
7. [Calibrazione](#7-calibrazione)
   - [Quale metodo scegliere](#quale-metodo-scegliere)
   - [Preparare il confronto](#preparare-il-confronto)
   - [Scrivendo il livello](#scrivendo-il-livello)
   - [Taratura automatica](#taratura-automatica)
   - [Correzione manuale](#correzione-manuale)
   - [Verificare il risultato](#verificare-il-risultato)
   - [Rimuovere la calibrazione](#rimuovere-la-calibrazione)
8. [Microfoni esterni e risposta in frequenza](#8-microfoni-esterni-e-risposta-in-frequenza)
   - [Scegliere il microfono](#scegliere-il-microfono)
   - [Caricare il file del microfono](#caricare-il-file-del-microfono)
   - [Correggere per bande](#correggere-per-bande)
9. [Storico, PDF e CSV](#9-storico-pdf-e-csv)
   - [Le sessioni salvate](#le-sessioni-salvate)
   - [Foto della misura](#foto-della-misura)
   - [Rapporto PDF](#rapporto-pdf)
   - [Confrontare due misure](#confrontare-due-misure)
   - [Esportare in CSV](#esportare-in-csv)
10. [Strumenti](#10-strumenti)
    - [Quale strumento usare](#quale-strumento-usare)
    - [Tempo di riverbero](#tempo-di-riverbero)
    - [Generatore di segnali](#generatore-di-segnali)
    - [Piantina](#piantina)
    - [Disegnare la stanza](#disegnare-la-stanza)
    - [Aggiungere casse, palco e oggetti](#aggiungere-casse-palco-e-oggetti)
    - [Misurare sulla piantina](#misurare-sulla-piantina)
    - [Giorno e notte](#giorno-e-notte)
11. [Precisione, limiti e privacy](#11-precisione-limiti-e-privacy)
    - [Quanto fidarsi dei valori](#quanto-fidarsi-dei-valori)
    - [Funzioni ancora da provare](#funzioni-ancora-da-provare)
    - [Dati e privacy](#dati-e-privacy)
12. [Problemi e soluzioni](#12-problemi-e-soluzioni)
13. [Glossario](#13-glossario)

---

## 1. Installazione e permessi

### Installare l'app

SPL Sense si scarica da GitHub, non dal Play Store.

1. Dal telefono apri la pagina dell'[ultima versione](https://github.com/steve-linux/spl-sense/releases/latest).
2. Scarica il file che termina in `.apk`.
3. Apri il file. Se Android lo chiede, consenti l'installazione di app da questa origine.
4. Avvia SPL Sense.

L'app è in italiano se il telefono è in italiano, altrimenti in inglese. Il tema chiaro o scuro segue
quello del telefono.

### Aggiornare l'app

Scarica il nuovo APK dalla stessa pagina e aprilo, senza disinstallare la versione che hai: storico e
calibrazione restano.

Se Android rifiuta l'aggiornamento, le due versioni possono avere firme diverse, per esempio perché una è
stata compilata a mano. In quel caso devi disinstallare quella vecchia. **La disinstallazione cancella
storico e calibrazione**: prima [esporta le sessioni](#9-storico-pdf-e-csv) e annota la correzione.

### Permessi richiesti

| Permesso | Quando viene chiesto | A cosa serve |
|---|---|---|
| Microfono | Al primo **Avvia** | Misurare. Senza, l'app non funziona |
| Notifiche (da Android 13) | Al primo **Avvia** | Mostrare la misura in corso e l'avviso di soglia a schermo spento |
| Fotocamera | Aprendo foto e video o la taratura automatica | Solo per queste funzioni |
| Posizione | Accendendo **Salva la posizione con la misura** | Facoltativa: aggiunge le coordinate alla misura |
| Archiviazione (fino ad Android 9) | Aprendo foto e video | Salvare nella galleria |

Se hai negato microfono o fotocamera per errore, segui il messaggio dell'app: **Apri le impostazioni** porta
alla pagina di Android dove consentirli. Le notifiche si attivano solo dalle impostazioni di Android.

[↑ Torna all'indice](#indice)

---

## 2. La prima misura

### Le cinque schede

In basso trovi le cinque parti dell'app:

| Scheda | Cosa contiene |
|---|---|
| **Misura** | Livello in tempo reale, valori della sessione, note, avviso di soglia, limite dell'evento, posizione, dose |
| **Spettro** | Frequenze che compongono il suono |
| **Strumenti** | Riverbero, generatore di segnali, piantina, livelli di giorno e di notte |
| **Storico** | Sessioni salvate, confronto, PDF e CSV |
| **Calibrazione** | Scelta e correzione del microfono |

<img src="manuale/misura.webp" width="300" alt="Scheda Misura prima di iniziare: arco vuoto, scelta della visualizzazione, ponderazione, Fast e Slow, pulsante Avvia e barra delle cinque schede">

### Misurare in cinque passi

1. Apri **Misura** e scegli **A** e **Fast**, adatti alla maggior parte dei rumori.
2. Premi **Avvia** e, la prima volta, consenti il microfono.
3. Appoggia il telefono, o tienilo fermo, e resta in silenzio.
4. Aspetta. Per un rumore che varia, misura abbastanza a lungo da comprenderne le variazioni.
5. Premi **Ferma e salva**. La misura finisce nello [Storico](#9-storico-pdf-e-csv).

Il pulsante resta in fondo allo schermo anche quando scorri la pagina, tranne con il telefono in orizzontale.

Ogni volta che premi **Avvia** comincia una sessione nuova e tutti i valori ripartono da zero. Le misure
più brevi di un secondo non vengono salvate.

### Posizionare il telefono

- Togli la custodia se copre il microfono, che di solito è sul bordo inferiore.
- Non coprire il microfono con la mano e non strofinare il telefono durante la misura.
- Preferisci un supporto o una superficie morbida: un tavolo che vibra altera la lettura.
- Proteggi il microfono dal vento, che produce livelli falsi e molto alti.
- Stai lontano da pareti e angoli, che riflettono il suono, a meno che tu voglia misurare proprio lì.
- Per confrontare due misure, usa la stessa posizione, distanza e ponderazione.

[↑ Torna all'indice](#indice)

---

## 3. Scheda Misura

### Ponderazione A, C e Z

L'orecchio non sente tutte le frequenze allo stesso modo. La ponderazione stabilisce quanto pesa ciascuna.

| Scelta | Cosa fa | Quando usarla |
|---|---|---|
| **A** | Riduce le basse frequenze, come fa l'orecchio | Rumore in generale, traffico, vicini, macchinari |
| **C** | Lascia passare quasi tutte le basse | Musica, bassi, suoni forti |
| **Z** | Nessuna ponderazione | Analisi tecnica, confronto con lo spettro |

Se il valore C è molto più alto del valore A, il suono contiene molte basse frequenze.

L'app calcola sempre tutte e tre le ponderazioni insieme: puoi cambiarla durante la misura senza perdere
nulla.

### Fast e Slow

Indicano quanto rapidamente la lettura segue il suono.

- **Fast** (0,125 secondi) mostra le variazioni rapide.
- **Slow** (1 secondo) dà un numero più stabile, comodo per rumori costanti e confronti.

La scelta cambia il livello mostrato, **Min** e **Max**, ma non **Leq**, picco e percentili.

### Le sei visualizzazioni

Le scegli dai pulsanti sotto il livello. Scorri la riga di lato per vederli tutti. La scelta viene ricordata.

| | | |
|---|---|---|
| <img src="../site/img/arco.webp" width="230" alt="Arco con il valore al centro"><br>**Arco**: valore e posizione sulla scala | <img src="../site/img/ago.webp" width="230" alt="Strumento ad ago"><br>**Ago**: come uno strumento analogico | <img src="../site/img/grande.webp" width="230" alt="Cifre grandi su sfondo colorato"><br>**Grande**: si legge da lontano |
| <img src="../site/img/barre.webp" width="230" alt="Tre barre con i livelli A, C e Z"><br>**Barre**: A, C e Z insieme. La linea segna il massimo recente | <img src="../site/img/andamento.webp" width="230" alt="Andamento dell'ultimo minuto a colonne"><br>**Andamento**: ultimo minuto, con il Leq tratteggiato | <img src="../site/img/tabella.webp" width="230" alt="Tabella dei valori per A, C e Z"><br>**Tabella**: Fast, Slow, Leq, massimi e minimi per A, C e Z |

Le scale vanno da 20 a 120 dB. I colori indicano il livello: verde sotto 70 dB, ambra da 70 a 85, rosso
da 85 in su. Sono un riferimento visivo, non un limite di legge. Con il
[limite dell'evento](#limite-dellevento) attivo seguono il limite scelto.

### Tieni il massimo

Un colpo dura un attimo e l'occhio non riesce a leggerlo. Un segno resta quindi sul livello più alto mostrato di
recente: una tacca in **Arco** e **Barre**, una seconda lancetta rossa in **Ago**, un numero in **Grande**. Il
valore esatto è scritto accanto al pulsante.

Premi **Tieni il massimo** e scegli per quanto: **spento**, **1**, **3**, **5** o **10 secondi**, oppure **fisso**. Il
segno fisso resta finché non premi **Azzera** o tocchi lo strumento.

Segue la ponderazione e la velocità scelte. Non è il **Picco C**, che è istantaneo e di solito più alto.

### I valori della sessione

Si riferiscono a tutto il tempo trascorso da **Avvia**.

| Valore | Significato |
|---|---|
| **Leq** | Livello medio di tutta la misura. È il numero più utile per un rumore che varia: [come funziona](#che-cosè-il-leq) |
| **Min** e **Max** | Livello più basso e più alto, con la velocità scelta (Fast o Slow) |
| **Picco C** | Il colpo più forte, anche se dura meno di un millesimo di secondo, sempre in dBC. È normale che superi il massimo |
| **L10** | Livello superato solo per il 10% del tempo, cioè 6 minuti ogni ora: descrive i momenti più rumorosi |
| **L50** | Livello superato per metà del tempo: descrive la situazione abituale |
| **L90** | Livello superato per il 90% del tempo: descrive il rumore di fondo, quello che resta quando tutto tace |
| **Durata** | Tempo misurato |

Il riquadro **Ultimi 60 secondi** mostra l'andamento recente. Con la visualizzazione **Andamento** non
compare, perché il grafico è già in alto.

### Che cos'è il Leq

Il **Leq**, o *livello equivalente*, riassume in un solo numero un rumore che sale e scende. È il livello che avrebbe un
suono **sempre uguale**, della stessa durata, con la stessa energia sonora totale.

Non è la media dei numeri che leggi sullo schermo: i momenti forti pesano molto di più. Ecco due esempi.

| Che cosa succede in un'ora | Media semplice | Leq |
|---|---|---|
| 30 minuti a 60 dB e 30 minuti a 80 dB | 70 dB | **77 dB** |
| 59 minuti a 50 dB e un minuto a 90 dB | circa 51 dB | **circa 72 dB** |

Nel secondo caso basta un minuto molto rumoroso per alzare il Leq di tutta l'ora.

- Il Leq parte da **Avvia** e si assesta con il tempo: per un rumore variabile misura abbastanza a lungo.
- Quando lo riporti, scrivi anche la durata, per esempio "Leq 77 dBA in un'ora".
- **LAeq** è il Leq in dBA. Il **Leq mobile** considera solo gli ultimi minuti e serve per il
  [limite dell'evento](#limite-dellevento).

### Messaggi di stato

Compaiono sotto i pulsanti delle visualizzazioni.

| Messaggio | Cosa significa |
|---|---|
| **Non calibrato: la lettura può sbagliare di diversi dB** | Il microfono in uso non ha ancora una correzione |
| **Calibrato (+1,5 dB)** | La correzione indicata è attiva |
| **Troppo forte per questo microfono: il livello reale è più alto** | Il segnale è al limite. Allontanati dalla sorgente: i valori di quel momento non sono validi |
| **Nessun segnale: il microfono è bloccato o silenziato** | Controlla l'interruttore del microfono nelle impostazioni rapide di Android e le altre app |
| **Oltre la soglia di … dBA** | È attivo l'[avviso di soglia](#impostare-lavviso) |
| **Impossibile aprire il microfono** | Forse lo sta usando un'altra app: chiudila e riprova |

### Note durante la misura

Nel riquadro **Note** premi **Aggiungi una nota adesso** quando succede qualcosa, per esempio "passa un camion".
Vale il momento in cui premi il pulsante, non quello in cui finisci di scrivere. Il testo è facoltativo.

Le note sono numerate. Le ritrovi con lo stesso numero sul grafico dello storico, nel PDF e nel CSV.

### Salvare la posizione

L'opzione è spenta. Se accendi **Salva la posizione con la misura**, l'app chiede il permesso e, quando inizi una
misura, cerca le coordinate per due minuti al massimo. Non usa Internet. All'aperto la posizione è precisa entro
alcuni metri, al chiuso molto meno: per una sala usa la [piantina](#piantina).
Se la posizione del telefono è spenta, l'app lo dice e la cerca appena la accendi.

- Nello storico, **Mappa** apre il punto nell'app di mappe del telefono.
- **Esporta i punti per Google Earth** crea un file `.kml` con tutte le misure che hanno una posizione, colorate in
  base al livello: verde sotto 70 dBA, ambra da 70 a 85, rosso oltre.

> [!IMPORTANT]
> Le coordinate compaiono anche nel CSV e nel PDF. Prima di condividerli, controlla di voler far sapere dove hai
> misurato.

### Misurare a schermo spento

Con l'app aperta e una misura in corso, lo schermo resta acceso. Puoi spegnerlo con il tasto laterale o
passare a un'altra app: la misura continua e una notifica lo indica. Dalla notifica puoi premere **Ferma**
per concludere e salvare.

Per misure di molte ore vedi [Giorno e notte](#giorno-e-notte). Se la misura si interrompe da sola, vedi
[Problemi e soluzioni](#12-problemi-e-soluzioni).

### Dose ed esposizione

Il riquadro **Esposizione in questa sessione** stima quanto rumore hai ricevuto, usando il livello
A medio di ogni secondo. Contano insieme il livello e il tempo: un suono più forte raggiunge prima il limite. La **dose**
è la parte già usata del rumore ammesso in un giorno: 50% vuol dire metà, oltre 100% il limite è superato.

| Valore | Riferimento | Regola |
|---|---|---|
| **Dose NIOSH** | 100% dopo 8 ore a 85 dBA | Ogni 3 dB in più il tempo si dimezza |
| **Dose OSHA** | 100% dopo 8 ore a 90 dBA | Ogni 5 dB in più il tempo si dimezza |
| **LEX,8h** | Il rumore ricevuto, distribuito su una giornata di 8 ore | Suppone silenzio per il resto della giornata |

NIOSH e OSHA sono due enti degli Stati Uniti. In entrambe le dosi i secondi sotto 80 dBA non contano.

Per esempio, con un livello costante il 100% si raggiunge dopo:

| Livello | NIOSH | OSHA |
|---|---|---|
| 85 dBA | 8 ore | 16 ore |
| 90 dBA | circa 2 ore e 30 minuti | 8 ore |
| 100 dBA | 15 minuti | 2 ore |

Un'ora a 85 dBA, da sola, corrisponde a un LEX,8h di circa 76 dB.

> [!IMPORTANT]
> Questi valori sono indicativi e non sostituiscono una valutazione del rischio sul lavoro.

[↑ Torna all'indice](#indice)

---

## 4. Avviso di soglia e limite dell'evento

Sono due controlli diversi, che puoi usare anche insieme. Li trovi entrambi nella scheda **Misura**.

| Confronto | Avviso di soglia | Limite dell'evento |
|---|---|---|
| **Che cosa controlla** | Il livello di adesso | La media degli ultimi minuti |
| **Quando serve** | Sapere subito che c'è troppo rumore, per esempio in un'aula o in una sala prove | Restare in un limite durante un concerto o una serata |
| **Che cosa fa** | Messaggio, notifica e, se vuoi, vibrazione | Mostra quanto margine resta e prevede quando superi il limite |

Nessuno dei due suona, perché il microfono misurerebbe anche l'avviso. Il limite dell'evento non manda notifiche: va
guardato sullo schermo.

### Impostare l'avviso

<img src="manuale/avviso.webp" width="300" alt="Avviso di soglia acceso a 75 dBA, con il cursore della soglia, la scelta tra 1, 5 e 30 secondi e la vibrazione">

1. In **Misura** scorri fino ad **Avviso di soglia** e accendi l'interruttore.
2. Sposta il cursore sulla soglia, da 40 a 120 dBA. Quella iniziale è 85.
3. In **Quando resta oltre la soglia per** scegli **1 s**, **5 s** o **30 s**. Una durata più lunga ignora
   i rumori brevi, come una porta che sbatte.
4. Se vuoi, accendi **Fai anche vibrare**. La vibrazione può disturbare la lettura per un istante.

La soglia è sempre in dBA, anche se guardi il livello in C o Z. Le impostazioni vengono ricordate.

Quando la soglia è superata:

- con l'app aperta compare il messaggio rosso **Oltre la soglia**;
- con lo schermo spento o un'altra app aperta arriva una notifica, con livello e ora.

### Come conta i superamenti

L'app confronta con la soglia il livello medio di ogni secondo.

- **Superamenti** conta le volte in cui il livello è rimasto alla soglia o sopra per la durata scelta. Il
  superamento finisce dopo 3 secondi consecutivi sotto la soglia: un rumore che oscilla lì intorno conta
  una volta sola.
- **Tempo oltre la soglia** somma tutti i secondi alla soglia o sopra, anche quelli troppo brevi per far
  scattare l'avviso.

Se cambi soglia o durata durante la misura, i due conteggi ripartono da zero. Se l'avviso è acceso quando
fermi la misura, i conteggi compaiono anche nel [rapporto PDF](#rapporto-pdf).

### Limite dell'evento

<img src="manuale/evento.webp" alt="Media degli ultimi 5 minuti con limite, margine e previsione, e sotto le impostazioni" width="300">

Durante un concerto o una serata conta di solito la media degli ultimi minuti, non il singolo colpo. Questa media è un
[Leq](#che-cosè-il-leq) **mobile**: ogni secondo aggiunge il suono nuovo e dimentica quello più vecchio.

1. In **Misura** scorri fino a **Limite dell'evento** e attiva **Controlla il livello medio**.
2. In **Media degli ultimi** scegli 1, 5, 15, 30 o 60 minuti.
3. Scegli dBA o dBC, come indicato dalla regola che devi rispettare.
4. Sposta il cursore sul limite, da 60 a 120 dB.
5. Premi **Avvia**. La media compare sotto lo strumento.

**Come leggerlo.** Nell'esempio la media degli ultimi 5 minuti è 92,6 dBA e il limite è 95. Il **margine** è quindi
+2,4 dB: è quanto manca al limite. Se è negativo, lo hai già superato.

La frase sotto fa una previsione, supponendo che il livello resti quello degli ultimi secondi:

- **Se continui così, superi il limite tra…**: hai quel tempo per abbassare;
- **Se continui così, resti nel limite**: va bene così;
- **Oltre il limite. Se continui così, rientri tra…**: il livello attuale è già abbastanza basso;
- **Oltre il limite, e a questo livello non rientri**: devi abbassare.

È una stima: non sa come cambierà la musica. Finché non è passato tutto il tempo scelto, la media riguarda solo i minuti
già misurati.

**I colori** del livello seguono questo limite: rosso dal limite in su, ambra nei 3 dB sotto. Vale solo per la
ponderazione del limite; le altre conservano i colori abituali.

> Il limite giusto dipende dal luogo, dal tipo di evento e dalle regole locali: verificalo prima. Questo controllo
> aiuta a regolarsi, non sostituisce la misura di un tecnico abilitato.

### Differenza tra regia e pubblico

La regia è il punto da cui il fonico comanda l'impianto. Spesso il telefono sta lì, ma il limite vale dove sta il
pubblico, e lì il suono può essere più forte o più debole. L'app misura questa differenza una volta e poi la aggiunge
alla media. Per esempio, con 90 dBA in regia e 94 dal pubblico la differenza è +4 dB.

1. Fai suonare dall'impianto un **rumore rosa** costante, cioè un fruscio sempre uguale, e avvia una misura.
2. In regia premi **1. Misura in regia** e tieni fermo il telefono per 10 secondi.
3. Senza toccare il volume, vai dove il pubblico sente più forte e premi **2. Misura dal pubblico**.

L'app ricava una differenza per dBA e una per dBC, perché i bassi si distribuiscono in modo diverso. Puoi anche
scriverle a mano con **−0,5** e **+0,5**, o tornare a zero con **Azzera la differenza**.
Rifai la misura se sposti il telefono o le casse.

La differenza vale per la media, il margine e i colori. Il livello mostrato, il Leq della sessione e i file salvati
restano quelli misurati dal telefono.

[↑ Torna all'indice](#indice)

---

## 5. Foto e video con il livello

Servono a documentare un rumore: nell'immagine si vedono insieme la sorgente, il livello e l'ora.

In basso a sinistra vengono scritti il livello nella ponderazione scelta, Leq, massimo, data e ora. Puoi
[aggiungere o togliere riquadri](#scegliere-i-riquadri). Se il microfono non è calibrato compare sempre **non
calibrata**.

Prima di iniziare:

1. In **Misura** scegli ponderazione e velocità, che valgono anche per l'immagine.
2. Orienta il telefono in verticale o in orizzontale: la rotazione resta bloccata fino alla chiusura.
3. Premi **Foto o video con il livello** e, la prima volta, consenti la fotocamera.
4. Se vedi **Avvia**, premilo: i pulsanti di foto e video compaiono solo con una misura in corso.

### Scegliere i riquadri

<img src="manuale/riquadri.webp" width="300" alt="La scelta dei riquadri: Leq e massimo, picco C, durata, data e ora, soglia, ultimi 60 secondi, spettro, testo libero, posizione e foto automatica">

Premi **Riquadri** in alto a destra. Il livello c'è sempre, il resto lo scegli tu e l'app se lo ricorda:

- **Leq e massimo**, **Picco C**, **Durata**, **Data e ora**;
- **Soglia**: se l'[avviso di soglia](#impostare-lavviso) è acceso, scrive la soglia e il numero di superamenti.
  Il livello diventa rosso quando il valore in dBA raggiunge la soglia, anche per un istante;
- **Ultimi 60 secondi**: il grafico dell'ultimo minuto, con la soglia tratteggiata se guardi i dBA;
- **Spettro**: le barre in terzi d'ottava.

In **Testo sull'immagine** puoi scrivere fino a 100 caratteri, per esempio "Sala prove, porta chiusa". Il testo
resta anche per le foto successive: ricordati di cambiarlo.

**Scrivi la posizione sull'immagine** è spento. Se lo accendi, l'app
[salva la posizione](#salvare-la-posizione) anche con la misura. Chi riceve la foto vede dove l'hai scattata.

### Scattare una foto

<img src="manuale/foto.webp" width="420" alt="Esempio di foto con tutti i riquadri: livello in rosso, testo, valori, posizione, grafico dell'ultimo minuto e spettro">

Inquadra e premi **Scatta foto**. Quando compare **Salvata nella galleria e nella misura** puoi premere
**Condividi**.

Ogni foto resta collegata alla misura in corso: la ritrovi [nello storico](#foto-della-misura), nel punto giusto
del grafico, e nel rapporto PDF. Se compare solo **Salvato nella galleria**, la foto non è stata collegata:
succede, per esempio, nel primo secondo di misura.

### Foto automatica

In **Riquadri** accendi **Foto automatica oltre la soglia**. L'app scatta quando il livello resta oltre la soglia
per il tempo scelto nell'avviso, che si accende insieme e si regola lì sotto.

- La schermata della fotocamera deve restare aperta: lo schermo non si spegne da solo. Per misure lunghe collega il
  caricatore.
- C'è una foto per ogni superamento, a distanza di almeno 10 secondi e al massimo 50.
- Durante un video non scatta.
- Si spegne quando chiudi la fotocamera, così non scatta quando non te lo aspetti.

### Registrare un video

Premi **Registra video**, poi **Ferma video**. Il livello e i riquadri nel video cambiano in tempo reale.

- I video sono solo nella galleria: non compaiono nello storico.
- I video sono **senza audio**, per non disturbare la misura.
- Se esci dall'app durante la ripresa, il video finisce in quel punto e viene salvato.
- Se **Registra video** non compare, il telefono non riesce a gestire foto e video insieme. Le foto
  funzionano comunque.

Da Android 10 in poi foto e video sono nell'album **SPL Sense** della galleria. **Chiudi** torna alla misura,
che nel frattempo continua.

[↑ Torna all'indice](#indice)

---

## 6. Scheda Spettro

Mostra da quali frequenze è composto il suono, cioè quanto è basso o acuto. La frequenza si misura in hertz (Hz):

| Zona | Frequenze, circa | Esempi |
|---|---|---|
| **Bassi** | 20 – 250 Hz | Ronzii elettrici, motori, grancassa |
| **Medi** | 250 – 2000 Hz | Gran parte della voce |
| **Acuti** | 2000 – 20 000 Hz | Fischi, piatti, sibili |

Serve una misura in corso: puoi premere **Avvia** anche da
qui. Tutti i livelli di questa scheda sono in dBZ, cioè senza ponderazione, qualunque sia la scelta fatta
in **Misura**.

### Frequenza dominante

È la frequenza con più energia in quel momento. Non essendo ponderata, spesso indica rumori bassi che si
sentono poco, come traffico lontano o ventilazione.

### Terzi d'ottava

<img src="manuale/spettro.webp" width="300" alt="Bande in terzi d'ottava e, sotto, lo spettrogramma degli ultimi 60 secondi">

Divide il suono in 28 gruppi di frequenze vicine, da 31,5 Hz a 16 kHz. Ogni colonna è un gruppo: **più è alta, più
quella parte del suono è forte**. A sinistra ci sono i bassi, a destra gli acuti.

È la vista più adatta per capire se un rumore è soprattutto basso, medio o acuto. Si chiamano terzi d'ottava perché
ne servono tre per raddoppiare la frequenza, cioè per salire di un'ottava.

### Spettro FFT

È come una lente d'ingrandimento sulle frequenze: serve per trovare il valore esatto di un fischio o di un ronzio. Premi
**FFT** per aprirla. Ha una riga ogni 2,9 Hz circa e un suono costante vi appare come una punta stretta.

<img src="manuale/fft.webp" width="300" alt="Spettro FFT con un tono a 440 Hz, scelta dell'intervallo, media, tenuta dei massimi e toni principali">

| Comando | Cosa fa |
|---|---|
| **20 – 20k**, **20 – 300**, **200 – 3k**, **2k – 20k** | Sceglie l'intervallo di frequenze, in hertz |
| Tocco o trascinamento di lato sul grafico | Mostra frequenza e livello in quel punto |
| **Media**: **Nessuna**, **1 s**, **5 s** | Rende la curva più stabile. Con 5 s i toni costanti risaltano di più |
| **Mantieni i massimi** | Aggiunge una seconda curva con il valore più alto di ogni frequenza |
| **Azzera** | Fa ripartire massimi e media |
| **Toni principali** | Elenca fino a cinque toni che emergono dal rumore, nell'intervallo scelto |

Un tono costante mostra il suo livello. Per un rumore, invece, ogni riga contiene solo una piccola parte
dell'energia, quindi i valori sono molto più bassi del livello totale: è normale.

### Spettrogramma

Mostra come cambiano le frequenze negli ultimi 60 secondi. Il tempo va da sinistra a destra, con il
presente a destra. Le frequenze basse sono in basso e i colori chiari indicano i livelli più alti, da 0 a
90 dB.

- Una linea orizzontale è un tono costante, per esempio un ronzio.
- Una striscia verticale è un rumore breve, per esempio un colpo.

### Trovare un fischio o un ronzio

1. Avvicinati alla sorgente e premi **Avvia**.
2. In **Spettro** premi **FFT** e scegli **Media** di **5 s**.
3. Scegli l'intervallo: **20 – 300** per un ronzio, **2k – 20k** per un fischio acuto.
4. Leggi **Toni principali**. Se dice **Nessun tono emerge dal rumore**, avvicinati o riduci gli altri rumori.
5. Spegni una alla volta le possibili sorgenti e guarda quando il tono sparisce.

Un ronzio a 50 o 100 Hz, in Europa, fa pensare alla rete elettrica: trasformatori, alimentatori o motori.

[↑ Torna all'indice](#indice)

---

## 7. Calibrazione

Ogni microfono è diverso. La calibrazione confronta il tuo con uno strumento affidabile e salva una
correzione in dB, che l'app applica alle misure successive. Quelle già salvate non cambiano.

Tutti i comandi compaiono solo con una **misura in corso**. Applicare una correzione **scarta la sessione in
corso** e ne avvia una nuova: se stai facendo una misura importante, prima premi **Ferma e salva**.

### Quale metodo scegliere

| Hai a disposizione | Metodo |
|---|---|
| Un fonometro | [Scrivendo il livello](#scrivendo-il-livello) |
| Un fonometro con display ben leggibile | Anche la [taratura automatica](#taratura-automatica) |
| Un calibratore acustico e un microfono esterno che ci entri | [Scrivendo il livello](#scrivendo-il-livello), di solito con 94 dB a 1 kHz |
| Solo la correzione, già nota | [Correzione manuale](#correzione-manuale) |
| Un microfono di misura con il suo file | [File del microfono](#caricare-il-file-del-microfono), e poi la calibrazione del livello |

Il microfono integrato del telefono non entra in un calibratore acustico. Un altro telefono non calibrato
non è un riferimento valido.

### Preparare il confronto

1. Usa una cassa che riproduca un **rumore rosa** costante, tra 70 e 85 dB. È un fruscio simile a una cascata: lo trovi
   nel [Generatore](#generatore-di-segnali).
2. Metti i microfoni dei due strumenti affiancati, a pochi centimetri e alla stessa distanza dalla cassa,
   almeno un metro.
3. Imposta la stessa ponderazione sui due strumenti, di solito A, e la stessa velocità, meglio Slow.
4. Controlla che, a cassa spenta, il livello scenda di almeno 10 dB.
5. Non tenere gli strumenti in mano e resta in silenzio.

Ai livelli alti proteggi l'udito.

### Scrivendo il livello

<img src="manuale/calibrazione.webp" width="300" alt="Calibrazione scrivendo il livello: riferimento 94 dBA, misurati 88,2 dB, correzione +7,3 dB e avviso che il suono non era costante">

1. In **Misura** scegli la ponderazione del fonometro e premi **Avvia**.
2. Apri **Calibrazione** e vai a **Scrivendo il livello**.
3. In **Livello di riferimento** scrivi il valore letto sul fonometro, da 30 a 130 dB.
4. Premi **Misura 5 secondi** e resta in silenzio.
5. Leggi il risultato, per esempio "Misurati 88,2 dB, correzione +7,3 dB".
6. Se non ci sono avvisi, premi **Applica la correzione**.

La correzione proposta è quella totale: tiene già conto di quella eventualmente attiva.

| Avviso | Cosa fare |
|---|---|
| **Il suono non era costante** | Il livello è variato troppo. Usa un suono più stabile e ripeti |
| **La correzione è insolitamente grande** | Supera 25 dB. Controlla il valore scritto, la ponderazione e il microfono in uso |

### Taratura automatica

La fotocamera legge le cifre del fonometro mentre il telefono misura lo stesso suono. Le immagini non
vengono salvate.

> [!NOTE]
> Finora questa funzione è stata provata solo con display simulati. Controlla sempre il valore letto e, dopo
> averla usata, [verifica il risultato](#verificare-il-risultato).

<img src="manuale/taratura-automatica.webp" width="300" alt="Taratura automatica: riquadro per le cifre, valori del fonometro e del telefono, ponderazione, velocità e pulsante Avvia la taratura">

1. Con una misura in corso apri **Calibrazione** e premi **Inquadra il fonometro**. La prima volta consenti la
   fotocamera.
2. Imposta la ponderazione e la velocità del fonometro.
3. Fai entrare nel riquadro **solo le cifre grandi** del display. **2×** ingrandisce, così puoi stare più
   lontano.
4. Quando il riquadro diventa verde, confronta il valore sotto **Fonometro** con il display. **Se è diverso,
   non proseguire**: cambia inquadratura o usa l'altro metodo.
5. Premi **Avvia la taratura** e tieni fermo il telefono. Servono 15 secondi di letture valide, entro un minuto.
6. Leggi **Differenza**, cioè i dB da aggiungere, e **Scarto**, cioè quanto i due strumenti oscillano tra loro.
   Più lo scarto è piccolo, meglio è.
7. Premi **Applica la correzione**.

L'app compensa il ritardo del display e scarta le letture anomale. Se il risultato non è affidabile non
permette di applicarlo:

| Messaggio | Cosa fare |
|---|---|
| **Il display non è stato letto abbastanza a lungo** | Avvicinati, evita riflessi e ombre, usa un supporto |
| **Il suono è troppo debole** | Alza il volume: l'ideale è tra 70 e 85 dB |
| **Le due letture non vanno insieme** | Controlla ponderazione e velocità, avvicina i microfoni, usa un suono costante |
| **La differenza cambia con il livello** | Ripeti con un suono costante, al livello che misuri di solito |

L'app riconosce display a sette segmenti e a caratteri normali. Riflessi, cifre sfocate o caratteri
insoliti possono impedire la lettura: in quel caso [scrivi il livello](#scrivendo-il-livello).

### Correzione manuale

Nel riquadro **Correzione manuale** i pulsanti **−0,5** e **+0,5** cambiano la correzione di mezzo dB. Usali se
conosci già il valore o per un piccolo ritocco. Ogni pressione avvia una nuova sessione.

### Verificare il risultato

1. Avvia una nuova misura e confronta il **Leq** dei due strumenti per 30 secondi.
2. Ripeti con un volume più basso e uno più alto.
3. Se la differenza resta simile, la calibrazione è buona. Se cambia con il livello, il telefono sta
   probabilmente comprimendo il segnale o è vicino ai suoi limiti: fidati solo dell'intervallo in cui i due
   strumenti concordano.

Ricontrolla ogni tanto, e sempre dopo un urto, una riparazione o un cambio di custodia.

### Rimuovere la calibrazione

**Rimuovi calibrazione**, nel riquadro **Correzione manuale**, riporta il microfono in uso al valore iniziale.
Il file del microfono e le bande d'ottava si tolgono a parte, in
[Risposta in frequenza](#caricare-il-file-del-microfono).

[↑ Torna all'indice](#indice)

---

## 8. Microfoni esterni e risposta in frequenza

> [!NOTE]
> Il funzionamento con microfoni USB non è ancora stato provato su telefoni reali. La compatibilità può
> dipendere dal telefono e dal microfono.

### Scegliere il microfono

1. Collega il microfono USB, o le cuffie con microfono e filo.
2. In **Calibrazione**, nel riquadro **Microfono**, sceglilo dall'elenco. **Automatico** lascia decidere ad
   Android.
3. Avvia una misura e controlla che **Microfono in uso** mostri il nome giusto.

Ogni microfono conserva la propria calibrazione. Se cambia durante una misura, l'app salva la sessione e ne
inizia un'altra. Se scolleghi quello scelto, l'app torna ad **Automatico** e lo riprende quando lo ricolleghi.

I microfoni Bluetooth non compaiono nell'elenco, perché il collegamento comprime e altera il segnale.

Accanto al nome trovi il tipo di segnale. **Segnale grezzo** è il migliore, perché Android non lo elabora.
**Segnale per riconoscimento vocale** è l'alternativa sui telefoni che non offrono il primo.

### Caricare il file del microfono

La calibrazione corregge il livello generale. La **Risposta in frequenza** corregge invece le differenze tra
bassi, medi e acuti. Molti microfoni di misura sono forniti con un file adatto.

1. Con una misura in corso apri **Calibrazione** e vai a **Risposta in frequenza**.
2. Premi **Carica file** e scegli il file `.txt`, `.cal` o `.frd`.
3. Controlla che compaia il suo nome. Parte una nuova sessione.
4. Calibra il livello con uno dei [metodi descritti](#quale-metodo-scegliere).

Il file deve contenere su ogni riga una frequenza in Hz e un livello in dB, con almeno due righe valide. Le
altre righe vengono ignorate:

```text
20      -1.3
1000     0.0
20000    2.1
```

L'app usa solo le differenze rispetto a 1 kHz. La sensibilità indicata nel file viene ignorata: per questo il
livello va calibrato comunque. Per tornare indietro premi **Rimuovi file**.

### Correggere per bande

Se non hai un file, puoi correggere otto **ottave**, da 63 Hz a 8 kHz, oppure 28 **terzi d'ottava**, da 31,5 Hz a
16 kHz. I terzi sono più precisi ma richiedono più tempo. Serve un fonometro che mostri i livelli delle stesse
bande **senza ponderazione**. Passando da una scelta all'altra la correzione viene convertita.

<img src="manuale/bande.webp" width="300" alt="Correzione per bande d'ottava con un cursore per ogni banda da 63 Hz a 8 kHz">

1. Calibra prima il livello.
2. Riproduci un rumore rosa costante, poi ferma e riavvia la misura. I livelli mostrati sono la media dall'inizio
   della sessione, quindi conviene che contenga solo il rumore rosa.
3. In **Risposta in frequenza** premi **Correggi per bande** e scegli **Ottave** o **Terzi d'ottava**.
4. Sposta ogni cursore finché **Livello** coincide con il valore del fonometro. Ogni banda va da −15 a +15 dB.
5. Premi **Applica**. Parte una nuova sessione.

**Azzera** riporta tutti i cursori a zero: premi poi **Applica** per confermare. File e bande si sommano, fino a
una correzione massima di 30 dB.

[↑ Torna all'indice](#indice)

---

## 9. Storico, PDF e CSV

### Le sessioni salvate

<img src="manuale/storico.webp" width="300" alt="Una sessione nello storico con data, durata, LAeq, LAFmax, LCpeak, grafico con due note numerate e pulsanti Mappa, Rapporto PDF, Esporta CSV ed Elimina">

Ogni misura fermata compare in **Storico**, con la più recente in alto. Trovi data, durata, se era calibrata,
un grafico e tre valori:

- **LAeq**: livello medio in dBA;
- **LAFmax**: massimo in dBA con velocità Fast;
- **LCpeak**: picco in dBC.

Nello storico i livelli sono sempre questi, anche se durante la misura guardavi C, Z o Slow.

I dati vengono scritti ogni secondo: se il telefono si spegne, la parte già misurata resta. In quel caso
mancano solo lo spettro medio e i conteggi dell'avviso.

**Elimina** cancella la sessione dopo una conferma. Non si può recuperare. Le foto nella galleria restano.

### Foto della misura

<img src="manuale/foto-storico.webp" width="300" alt="Una sessione nello storico con due foto, segnate F1 e F2 anche sul grafico">

Le foto scattate durante la misura compaiono sotto il grafico, dove sono segnate con **F1**, **F2** e così via.
Quelle scattate a breve distanza hanno un segno unico, per esempio **F2–F4**.
Tocca una foto per vederla intera, condividerla o toglierla dalla misura.

L'app ne tiene una copia ridotta: se cancelli la foto dalla galleria, qui resta, e viceversa. Le copie non entrano
nel backup online di Android, perché occuperebbero troppo spazio.

### Rapporto PDF

1. Nella sessione premi **Rapporto PDF**.
2. Se vuoi, scrivi luogo o nota, per esempio "Cortile interno, finestra aperta". Il rapporto ne riporta al
   massimo quattro righe.
3. Premi **Crea e condividi** e scegli dove inviarlo o salvarlo.

<img src="../site/img/rapporto.webp" width="420" alt="Esempio di rapporto PDF con dati della misura, livelli, grafico nel tempo e terzi d'ottava">

Il rapporto è un foglio A4 con inizio, durata, microfono, stato della calibrazione, livelli, percentili, dosi,
grafico nel tempo e livelli medi in terzi d'ottava. Se erano attivi, riporta anche la correzione in frequenza e
l'avviso di soglia.

Trovi anche le note, la posizione se l'hai salvata e, per le misure di almeno tre ore, i livelli di
[giorno, sera e notte](#giorno-e-notte). Se le note sono molte, continuano nelle pagine successive.

Le foto occupano le ultime pagine, sei per pagina e al massimo 24. Se non le vuoi, spegni **Includi le foto** prima
di creare il rapporto.

Nel PDF L10, L50 e L90 sono calcolati dai valori medi di ogni secondo. Possono quindi differire un po' da
quelli visti in **Misura**, calcolati dieci volte al secondo.

L'app non conserva i rapporti: se te ne serve uno, salvalo o crealo di nuovo dallo storico.

### Confrontare due misure

<img src="manuale/confronto.webp" width="300" alt="Confronto tra due misure: tabella con prima, dopo e differenza, i due grafici sovrapposti e la differenza in terzi d'ottava">

Serve per vedere l'effetto di un cambiamento, per esempio prima e dopo aver montato dei pannelli.

1. In una sessione dello storico premi **Confronta**.
2. Nell'altra premi **Confronta con questa**.

La misura più vecchia è **Prima**, la più recente è **Dopo**. Vedi i livelli con la differenza, i due andamenti
sovrapposti e la differenza banda per banda. Un valore negativo indica che la seconda misura è più silenziosa.

Per un confronto corretto usa lo stesso telefono, la stessa calibrazione, la stessa posizione e una durata simile.
Se microfono o calibrazione sono diversi, l'app lo segnala.

### Esportare in CSV

**Esporta CSV** condivide i dati grezzi, da aprire con un foglio di calcolo. Il file inizia con alcune righe
di informazioni, che cominciano con `#`, seguite da una riga per ogni secondo:

```text
second,LAeq_1s,LAFmax,LCpeak
0,52.3,54.1,68.0
1,53.0,55.6,70.2
```

In fondo, altre righe con `#` riportano lo spettro medio e, se era acceso, l'avviso di soglia. Le note
(`# marker=secondo;testo`), le foto (`# photo=secondo;manual o auto;nome del file`) e la posizione
(`# place=latitudine;longitudine;precisione in metri`) stanno tra le righe
dei dati, nel punto in cui sono state salvate.

| Colonna | Significato |
|---|---|
| `second` | Secondi dall'inizio, a partire da 0 |
| `LAeq_1s` | Livello medio di quel secondo, in dBA |
| `LAFmax` | Massimo Fast di quel secondo, in dBA |
| `LCpeak` | Picco di quel secondo, in dBC |

Le colonne sono separate da **virgole** e i decimali usano il **punto**. Con Excel o LibreOffice in italiano,
importa il file indicando la virgola come separatore e il punto come separatore decimale, altrimenti i
numeri possono risultare sbagliati.

[↑ Torna all'indice](#indice)

---

## 10. Strumenti

In alto scegli tra **Riverbero**, **Generatore**, **Piantina** e **Giorno e notte**.

### Quale strumento usare

| Vuoi sapere o fare | Strumento |
|---|---|
| Quanto rimbomba una stanza | [Riverbero](#tempo-di-riverbero) |
| Produrre un suono di prova per una cassa o un impianto | [Generatore](#generatore-di-segnali) |
| Se il suono arriva uguale in tutta la sala | [Piantina](#piantina) |
| Quanto rumore c'è di giorno, di sera e di notte | [Giorno e notte](#giorno-e-notte) |

Altri strumenti sono nelle schede dedicate: l'[avviso di soglia e il limite dell'evento](#4-avviso-di-soglia-e-limite-dellevento)
in **Misura**, la [ricerca di un fischio](#trovare-un-fischio-o-un-ronzio) in **Spettro** e il
[confronto tra due misure](#confrontare-due-misure) in **Storico**.

### Tempo di riverbero

<img src="manuale/riverbero.webp" width="300" alt="Risultato del riverbero: 0,79 secondi e il tempo per ogni ottava da 125 Hz a 8 kHz">

Il riverbero è la coda che un suono lascia nella stanza dopo che è finito. Questo strumento la misura in secondi: **più il
numero è alto, più la stanza rimbomba**. In termini tecnici è il tempo in cui il suono cala di 60 dB, e si chiama RT60.

Serve, per esempio, per capire se una sala è adatta al parlato o se i pannelli montati hanno fatto effetto. Va bene
anche senza calibrazione, perché conta quanto in fretta cala il suono e non quanto è forte.

1. Premi **Avvia**, poi **Misura il riverbero**.
2. Resta in silenzio mentre l'app misura il rumore di fondo, per circa due secondi.
3. Quando leggi **Ora**, fai scoppiare un palloncino o batti le mani con forza, a qualche metro dal telefono.
4. Non fare altri rumori finché compare il risultato.
5. Ripeti in altri punti della stanza con **Aggiungi un'altra misura**: l'app calcola la media.

Se un colpo è venuto male, **Togli l'ultima** lo elimina. **Ricomincia** cancella tutto.

**Come leggere il numero grande.** Questi valori sono solo un orientamento, perché il tempo giusto dipende anche dalla
grandezza della stanza:

| Tempo | Che cosa si sente |
|---|---|
| Fino a circa 0,5 secondi | Suono asciutto, parole chiare: una camera arredata |
| Da 0,5 a 1 secondo | Una stanza normale, o un'aula |
| Da 1 a 2 secondi | Rimbombo evidente: parlato più faticoso, spesso gradito per la musica |
| Oltre 2 secondi | Coda lunga: una chiesa, una palestra vuota |

**Gli altri valori.** Sotto trovi il tempo separato per suoni bassi (125 Hz), medi e acuti (8 kHz): una stanza può
rimbombare solo sui bassi. Il numero grande è la media di 500 Hz e 1 kHz. La curva mostra come si è spento l'ultimo suono.

**Se manca un valore.** Un trattino indica che in quella banda il colpo non era abbastanza più forte del rumore di fondo:
servono almeno 35 dB. Un palloncino funziona meglio delle mani, soprattutto per i bassi, che restano i meno precisi.
Se tutto il colpo era troppo debole, l'app non lo conta e torna in ascolto.

I risultati restano finché l'app è aperta: usa **Condividi** per conservarli.

*Per i tecnici:* il calcolo usa la risposta all'impulso integrata, su un calo di 30 dB (T30) o di 20 dB (T20), come nella
norma ISO 3382.

### Generatore di segnali

<img src="manuale/generatore.webp" width="300" alt="Generatore di segnali con tono a 1000 Hz, livello, scelta del canale e pulsante Riproduci">

Fa uscire dal telefono un suono di prova, da mandare a una cassa o a un impianto. Serve perché per calibrare o regolare
ci vuole un suono conosciuto e sempre uguale, e la musica non lo è.

| Segnale | Che cosa senti | A cosa serve |
|---|---|---|
| **Rumore rosa** | Un fruscio pieno, come una cascata | Calibrare, regolare un impianto, misurare una sala |
| **Rumore bianco** | Un fruscio più acuto, come una radio senza stazione | Provare gli acuti |
| **Tono** | Una sola nota fissa, da 20 Hz a 20 kHz | Trovare che cosa vibra o risuona a quella nota |
| **Sweep** | Una nota che sale dal basso all'acuto in 10 secondi, poi ricomincia | Sentire se una cassa riproduce tutta la gamma |

1. Collega una cassa con il cavo, USB o Bluetooth: l'altoparlante del telefono non riproduce i bassi.
2. Abbassa il volume del telefono e della cassa.
3. Scegli il segnale. Per il **Tono** scegli anche la frequenza, con il cursore o con i pulsanti.
4. Scegli **Sinistra**, **Entrambi** o **Destra**, per provare una cassa alla volta o tutte e due.
5. Premi **Riproduci** e alza il volume poco per volta. **Ferma il suono** lo interrompe.

**Livello** dice quanto è forte il segnale che esce dal telefono, in dBFS. Zero è il massimo e i numeri sono negativi:
−10 è più forte di −20. Non sono i decibel che senti nella stanza, che dipendono anche dal volume e dalla cassa. Per
conoscerli avvia una misura: compare **Misurato dal microfono**.

> [!WARNING]
> Parti sempre a volume basso. Un segnale forte può danneggiare l'udito e gli altoparlanti.

Il suono si ferma se esci dall'app, spegni lo schermo, stacchi il cavo o un'altra app riproduce audio.

### Piantina

<img src="manuale/schizzo-misura.webp" width="300" alt="Sala disegnata nell'app con palco, casse, sub, mixer e pubblico, e due punti misurati con il loro livello">

Disegna una mappa dei livelli di una sala o di un locale: misuri in vari punti e vedi dove il suono è più forte e dove è
più debole. Serve, per esempio, per sistemare le casse in modo che tutti sentano allo stesso modo.

Premi **Nuova piantina**, scrivi un nome e scegli come partire:

- **Disegna la stanza**: la crei nell'app in pochi tocchi, con le misure in metri, le casse e il palco. Comincia da
  [Disegnare la stanza](#disegnare-la-stanza).
- **Carica un'immagine**: usi una pianta che hai già, un disegno fatto a mano o una foto. Passa subito a
  [Misurare sulla piantina](#misurare-sulla-piantina).

Le piantine restano nell'elenco **Piantine salvate**: toccane una per riaprirla.

### Disegnare la stanza

<img src="manuale/schizzo-stanza.webp" width="300" alt="Stanza a L con gli angoli da trascinare, le misure in metri e una parete di 9 metri selezionata">

In alto ci sono tre passi: **Stanza**, **Oggetti** e **Misura**. Puoi passare dall'uno all'altro quando vuoi, e ogni
modifica si salva da sola.

In **Stanza** dai la forma alla sala:

1. Parti dalla forma più simile: **Rettangolo**, **A L** o **A T**.
2. Trascina gli angoli con il dito. Si spostano di mezzo metro alla volta.
3. Per correggere una parete tocca la sua misura, poi premi **−0,5** o **+0,5**. Per scrivere il valore esatto tocca
   **Parete … m**: va da 1 a 60 metri.
4. Premi **Fatto**.

Le pareti restano ad angolo retto. Se la tua sala ha pareti oblique, accendi **Angoli liberi**. Se ha un angolo in più,
tocca una misura e premi **Aggiungi un angolo**: la parete si divide in due e puoi trascinare il punto nuovo.

Le misure non devono essere perfette. Servono a riconoscere i posti e non cambiano i decibel. Puoi correggere la stanza anche
dopo aver misurato: i punti restano nello stesso posto.

Se sbagli, **Annulla** in alto torna indietro di un passo. Funziona finché non chiudi la piantina.

### Aggiungere casse, palco e oggetti

<img src="manuale/schizzo-oggetti.webp" width="300" alt="Oggetti nella stanza: palco, due casse con la zona gialla davanti, sub, pubblico, mixer, porta, vetrata e l'etichetta Bar">

In **Oggetti** metti nella stanza quello che conta per il suono. Questo passo è facoltativo, ma aiuta a capire la mappa
anche dopo mesi. I più usati sono subito visibili, gli altri si aprono con **Tutti**:

| Gruppo | Oggetti |
|---|---|
| **Impianto** | Cassa, line array, sub, monitor, mixer |
| **Sala** | Palco, pubblico, tavolo, bancone |
| **Struttura** | Porta, vetrata, tenda, colonna, balconata |
| **Altro** | Etichetta, per scrivere un testo tuo |

1. Tocca un oggetto per metterlo nella stanza.
2. Trascinalo al suo posto. Porte, vetrate e tende restano sempre su una parete.
3. Con l'oggetto selezionato usa **Gira**, **Copia** o **Togli**. Palco, pubblico e altri oggetti grandi hanno anche
   **−** e **+** per cambiare misura.
4. Premi **Fatto**. Per modificarlo ancora, toccalo di nuovo.

La **zona gialla** mostra dove puntano le casse. È solo un'indicazione: l'app non calcola quanto suono arriva nei vari
punti, quello lo misuri tu.

### Misurare sulla piantina

<img src="manuale/piantina.webp" width="300" alt="Piantina caricata come immagine, con sei punti colorati e la differenza in decibel dalla mediana">

Se hai disegnato la stanza, scegli il passo **Misura**.

1. Avvia la misura e fai partire un suono costante, per esempio rumore rosa da un altro dispositivo.
2. Tocca la piantina nel punto in cui ti trovi. Con due dita la ingrandisci.
3. Scegli 5, 10 o 30 secondi e premi **Misura qui**. Resta fermo e in silenzio.
4. Spostati e ripeti, senza toccare il volume.

Puoi guardare i punti in due modi:

- **Livello** mostra i dBA di ogni punto: verde sotto 70, ambra da 70 a 85, rosso oltre.
- **Uniformità** mostra quanto ogni punto si allontana dal valore centrale della sala: +4 vuol dire 4 dB più forte, −4
  più debole. È verde entro 3 dB, ambra entro 6, rosso oltre. **Se i punti sono tutti verdi, il suono arriva quasi
  uguale dappertutto.**

Il valore centrale si chiama *mediana*: metà dei punti è più forte e metà più debole.

Tocca un punto per vedere i dettagli, aggiungere una nota o eliminarlo. **Condividi** crea un'immagine con piantina,
punti e legenda. Se hai disegnato la stanza puoi condividerla anche prima di misurare.

### Giorno e notte

<img src="manuale/monitoraggio.webp" width="300" alt="Lden, livelli di giorno, sera e notte e grafico dei livelli ora per ora">

Misura per molte ore e ti dice quanto rumore c'è in ogni parte della giornata, per esempio quello del traffico o dei
vicini. È una misura normale, che si può fermare da sola: alla fine la trovi nello **Storico**.

1. In **Ferma da sola dopo** scegli 1, 8 o 24 ore, 7 giorni o **Mai**. La scelta resta attiva anche per
   le misure successive e **Misura** te la ricorda.
2. Scegli gli orari: **Italia** (giorno dalle 6, sera dalle 20, notte dalle 22) o **Europa** (7, 19 e 23).
3. Collega il caricabatterie. Con **Impostazioni della batteria** togli a SPL Sense le limitazioni, altrimenti Android può
   chiudere l'app.
4. Premi **Avvia** e spegni lo schermo.

| Valore | Che cosa indica |
|---|---|
| **Giorno (Lday)** | Livello medio nelle ore di giorno |
| **Sera (Levening)** | Livello medio nelle ore di sera |
| **Notte (Lnight)** | Livello medio nelle ore di notte |
| **Lden** | Un solo numero per tutta la giornata, in cui sera e notte pesano di più |

I livelli medi sono dei [Leq](#che-cosè-il-leq) in dBA. Sotto ogni periodo leggi quanto tempo è stato misurato. Il grafico
mostra il livello medio di ogni ora, da mezzanotte a sinistra.

**Perché il Lden è più alto della media.** Lo stesso rumore disturba di più quando si riposa: il calcolo aggiunge quindi
5 dB ai livelli della sera e 10 dB a quelli della notte. Compare quando ogni periodo è stato misurato almeno in parte ed è
completo dopo 24 ore.

Il Lden previsto dalla legge è una media annuale, misurata all'esterno con strumenti certificati: quello dell'app
vale solo per le ore misurate.

[↑ Torna all'indice](#indice)

---

## 11. Precisione, limiti e privacy

### Quanto fidarsi dei valori

- **Senza calibrazione** l'app parte dai valori che Android indica ai produttori. L'errore dipende dal telefono
  e può essere di diversi dB.
- **Con la calibrazione** l'errore si riduce, soprattutto vicino al livello e al tipo di suono usati per
  calibrare.
- Suoni molto deboli, molto forti o molto bassi restano i più difficili per il microfono di un telefono.
- Per confrontare un prima e un dopo, o due stanze, la differenza misurata con lo stesso telefono è di solito
  più affidabile del valore assoluto.
- Il rumore di fondo si somma a quello che vuoi misurare. Con un fondo più basso di 10 dB l'effetto è di circa
  0,4 dB, con livelli uguali è di 3 dB.

Nei test del software i filtri A e C rispettano le tolleranze di classe 1 della norma IEC 61672-1, da 31,5 Hz a
16 kHz. Questo riguarda il calcolo, non il microfono. La precisione complessiva **non è ancora stata
verificata** con un fonometro reale.

### Funzioni ancora da provare

I test automatici passano, ma con segnali e display simulati. Quasi tutte le funzioni sono state provate anche
su un telefono con Android 14. Al momento della versione 0.7.0 restano da provare su telefoni reali:

- la lettura di un fonometro vero nella taratura automatica;
- i microfoni USB;
- il valore del tempo di riverbero e la posizione all'aperto;
- le misure lunghe molte ore a schermo spento;
- la differenza tra regia e pubblico con un vero impianto;
- il disegno della stanza nella piantina.

Se le provi, [segnala com'è andata](https://github.com/steve-linux/spl-sense/issues), indicando modello del
telefono e versione di Android.

### Dati e privacy

- L'audio viene analizzato sul telefono, non viene registrato né inviato.
- L'app non chiede l'accesso a Internet e non usa account o pubblicità.
- La posizione viene salvata solo se accendi l'opzione, e si può spegnere in ogni momento.
- Storico, piantine e calibrazione restano nella memoria privata dell'app. PDF, CSV, foto e video escono dal telefono
  solo se li condividi tu o se un'altra app, come quella della galleria, li sincronizza.
- Se il backup di Android è attivo, può includere lo storico, comprese le posizioni salvate, e le piantine, ma non le
  foto. La calibrazione è esclusa, perché vale solo per quel telefono.

[↑ Torna all'indice](#indice)

---

## 12. Problemi e soluzioni

| Problema | Cosa provare |
|---|---|
| Il livello resta **–** | Premi **Avvia** e consenti il microfono |
| **Impossibile aprire il microfono** | Chiudi registratori, chiamate e assistenti vocali, poi riprova |
| **Nessun segnale** | Riattiva l'accesso al microfono nelle impostazioni rapide di Android |
| Il valore sembra sbagliato di molto | Controlla la custodia e **Microfono in uso**, poi [calibra](#7-calibrazione) |
| Il valore non scende sotto un certo livello in una stanza silenziosa | È probabilmente il rumore proprio del microfono: sotto quel livello il telefono non può misurare |
| Il valore non sale con suoni molto forti | Il microfono è al limite: allontanati dalla sorgente |
| La misura si ferma a schermo spento | Nelle impostazioni di Android togli a SPL Sense le limitazioni della batteria |
| Le notifiche non arrivano | Consentile per SPL Sense nelle impostazioni di Android e controlla la modalità Non disturbare |
| In **Calibrazione** mancano i comandi | Avvia una misura |
| La sessione in corso è sparita | Hai applicato una correzione: la sessione aperta viene scartata |
| **Questo file non contiene colonne di frequenza e livello** | Controlla il [formato del file](#caricare-il-file-del-microfono) |
| La misura si ferma da sola a un'ora precisa | In **Strumenti**, **Giorno e notte**, imposta **Mai** |
| Il riverbero non parte dopo il battito | Il suono deve superare di 30 dB il rumore di fondo: usa un palloncino o aspetta silenzio |
| La posizione non si trova | Accendi la posizione di Android e misura all'aperto |
| Il display del fonometro non viene letto | Evita i riflessi, inquadra solo le cifre grandi, prova **2×** oppure [scrivi il livello](#scrivendo-il-livello) |
| Non trovo **Registra video** | Il telefono non gestisce foto e video insieme: usa le foto |
| Il video non ha audio | È voluto, per non disturbare la misura |
| Android non installa l'aggiornamento | Vedi [Aggiornare l'app](#aggiornare-lapp) |

Se il problema resta, [aprine la segnalazione su GitHub](https://github.com/steve-linux/spl-sense/issues) con
modello del telefono, versione di Android, versione dell'app e una schermata. Le segnalazioni sono pubbliche:
non inserire dati personali.

[↑ Torna all'indice](#indice)

---

## 13. Glossario

| Termine | Significato |
|---|---|
| **Banda d'ottava** | Intervallo in cui la frequenza più alta è il doppio della più bassa. Un terzo d'ottava è tre volte più stretto |
| **Calibratore acustico** | Apparecchio che produce un tono di livello noto, di solito 94 dB a 1 kHz |
| **dB** | Decibel. È una scala logaritmica: 3 dB in più corrispondono al doppio dell'energia sonora |
| **dBA, dBC, dBZ** | Decibel con ponderazione A, C o senza ponderazione |
| **dBFS** | Forza di un segnale audio rispetto al massimo che il telefono può produrre, che vale 0 |
| **Dose** | Parte già usata del rumore ammesso in un giorno, secondo un criterio come NIOSH o OSHA |
| **FFT** | Calcolo che scompone il suono in righe di frequenza molto strette |
| **Fast, Slow** | Velocità di risposta: 0,125 secondi e 1 secondo |
| **Hz** | Hertz, oscillazioni al secondo. Più è alto, più il suono è acuto |
| **L10, L50, L90** | Livelli superati per il 10%, il 50% e il 90% del tempo |
| **LAeq** | Leq in ponderazione A |
| **LAFmax** | Massimo in ponderazione A con velocità Fast |
| **LCpeak** | Picco istantaneo in ponderazione C |
| **Lday, Levening, Lnight** | Livelli medi di giorno, di sera e di notte |
| **Leq** | Livello medio di un rumore che varia, in cui i momenti forti pesano di più. [Spiegazione ed esempi](#che-cosè-il-leq) |
| **Leq mobile** | Leq calcolato solo sugli ultimi minuti, che avanza con il tempo |
| **Lden** | Livello di un'intera giornata, con 5 dB in più la sera e 10 dB in più la notte |
| **LEX,8h** | Esposizione al rumore riportata a una giornata di 8 ore |
| **Margine** | Decibel che mancano al limite dell'evento. Se è negativo, il limite è superato |
| **Mediana** | Valore centrale: metà dei valori è più alta e metà più bassa |
| **Picco** | Il punto più alto dell'onda sonora, anche se dura un istante |
| **Ponderazione** | Filtro che dà un peso diverso alle frequenze |
| **RT60** | Tempo di riverbero: secondi necessari perché il suono cali di 60 dB |
| **Rumore rosa** | Fruscio con la stessa energia in ogni ottava, usato per confrontare gli strumenti |
| **Rumore bianco** | Fruscio con la stessa energia a ogni frequenza: suona più acuto del rumore rosa |
| **Sessione** | Misura compresa tra **Avvia** e **Ferma e salva** |
| **SPL** | *Sound Pressure Level*, livello di pressione sonora. Si esprime in decibel rispetto a 20 micropascal, circa il suono più debole che l'orecchio può sentire. Dà il nome all'app |
| **Sweep** | Nota che sale in modo continuo dai bassi agli acuti |

[↑ Torna all'indice](#indice)
