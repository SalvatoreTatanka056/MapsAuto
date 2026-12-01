# MapsAuto - prototipo navigatore gratuito

Progetto Android minimale per esplorare una mappa, mostrare la posizione del
dispositivo e calcolare un percorso stradale dopo aver scelto una destinazione.
Il repository originale conteneva solo questo README: non c'erano moduli o
convenzioni Android da mantenere.

## Avvio

Aprire il repository in Android Studio e attendere la sincronizzazione Gradle.
Servono JDK 17 o superiore e Android SDK Platform 37 (o superiore); non serve
una chiave API. In alternativa, dalla radice:

```text
gradlew.bat testDebugUnitTest
gradlew.bat assembleDebug
```

Per eseguire i comandi da PowerShell fuori da Android Studio, impostare prima
`ANDROID_HOME` alla cartella dell'SDK (per esempio
`$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"`). Android Studio può
configurare l'SDK automaticamente durante la sincronizzazione.

Installare `app/build/outputs/apk/debug/app-debug.apk` su un dispositivo Android
con accesso a Internet. Il pannello indicazioni permette di inserire partenza e
arrivo e usare "Calcola percorso"; questa modalità non richiede il GPS. In
alternativa, tenere premuto sulla mappa per scegliere una destinazione e usare
"Percorso da GPS o mappa". Il pulsante circolare ricentra sulla posizione GPS
e aggiorna il campo "Partenza" con l'indirizzo reverse-geocodificato; non
modifica la destinazione. Dopo aver selezionato una destinazione, "Avvia reale"
avvia il tracking live GPS; è distinto da "Avvia simulazione". I controlli appaiono quando è
disponibile una destinazione o un percorso; stato e feedback restano leggibili
in un pannello sovrapposto. La schermata si adatta alla rotazione: in portrait
la pianificazione resta sopra la mappa, mentre in landscape partenza, arrivo e
calcolo sono raccolti in una colonna laterale per lasciare visibile la mappa.
Durante la simulazione o la navigazione reale l'app nasconde pannello,
messaggio di stato e barre di sistema; restano i controlli essenziali sopra la
mappa e l'attribuzione cartografica. Le barre di sistema riappaiono con uno
swipe dal bordo; i controlli hanno sfondo semitrasparente, bordo a contrasto e
area touch di almeno 48 dp. Pausa e termine della navigazione ripristinano la
schermata di pianificazione. La rotazione conserva campi, percorso e modalità
in corso. La disposizione usa pattern comuni da navigatore, senza copiare un
marchio. Le due modalità di scelta del percorso (indirizzi e GPS/mappa)
consentono la simulazione. Se OSRM restituisce istruzioni di manovra, durante
la simulazione o la navigazione reale viene mostrato un avviso circa 300 m
prima delle svolte riconosciute (il testo non mostra la distanza) e riprodotto
un breve segnale acustico; il banner usa uno sfondo semitrasparente a contrasto.
Ogni manovra viene segnalata una sola volta per viaggio. Se il percorso è troppo
breve o non contiene istruzioni di svolta supportate, viene mostrato un messaggio
esplicito e non vengono inventate manovre. Questi avvisi parziali non
sostituiscono una navigazione turn-by-turn completa e non includono guida vocale.

Dopo aver calcolato un percorso, la mappa di pianificazione resta dall'alto.
"Avvia simulazione" muove l'auto virtuale lungo la geometria stradale a velocità
fissa (35 m/s, circa 126 km/h); "Pausa" sospende la simulazione e consente di
riprenderla. "Avvia reale" invece usa esclusivamente le correzioni GPS e il
bearing del dispositivo, senza animazione a velocità simulata. Se la rotta
esistente partiva da un indirizzo manuale, la modalità reale ricalcola una
singola rotta dalla posizione GPS corrente alla destinazione già selezionata;
se non esiste ancora una rotta calcolata, la crea dalla posizione GPS. Per una
rotta già calcolata da GPS/mappa mantiene il percorso esistente. Non viene
eseguito ricalcolo automatico durante il tragitto. La modalità reale centra
l'auto con camera prospettica inclinata (55°) e orientata secondo il bearing.
"Ferma reale" o "Termina viaggio" terminano il tracking; "Termina viaggio" e
l'arrivo della simulazione ripristinano la vista dall'alto. Non sono previste
guida vocale, traffico, soste o istruzioni turn-by-turn.

La posizione è mostrata con un classico indicatore triangolare blu, leggermente
ingrandito e con bordo bianco marcato e ombra scura per distinguerlo sulle tile.
La punta segue il bearing GPS quando
disponibile e l'orientamento del percorso durante la simulazione; lo stesso
marker rimane visibile in entrambe le modalità. Se il bearing GPS manca, viene
mantenuto l'ultimo orientamento valido oppure il triangolo punta a nord.

## Componenti, dati e servizi

- **MapLibre Native per Android** ([licenza BSD-2-Clause](https://github.com/maplibre/maplibre-native/blob/main/LICENSE))
  visualizza la mappa e supporta la camera con inclinazione e orientamento.
- Lo stile Liberty è fornito da **OpenFreeMap**
  (`https://tiles.openfreemap.org/styles/liberty`) e usa dati/rendering
  OpenMapTiles e OpenStreetMap. L'attribuzione richiesta (OpenFreeMap,
  © OpenMapTiles, © OpenStreetMap contributors) è mostrata sulla mappa.
- I dati cartografici sono © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright)
  ([ODbL](https://opendatacommons.org/licenses/odbl/)). L'attribuzione è
  visibile sulla mappa e apre la pagina dei crediti. MapLibre è open source;
  OpenFreeMap mette a disposizione questo endpoint pubblico gratuitamente e
  dichiara di non imporre limiti di richiesta/visualizzazione, ma non offre SLA
  o garanzia di disponibilità e il servizio può cambiare o essere interrotto.
  Le richieste di tile rivelano al server l'area geografica visualizzata. Per
  dipendenze operative di produzione, usare un servizio ospitato con condizioni
  e garanzie adeguate o gestire un proprio stack.
- Il calcolo del percorso usa il server demo pubblico OSRM
  `router.project-osrm.org` (profilo `driving`). Non richiede chiavi né
  introduce API a pagamento, ma non offre garanzia di disponibilità, capacità,
  privacy o SLA; può limitare o rifiutare richieste e non è adatto alla
  produzione. Le coordinate di partenza e arrivo vengono inviate a tale
  servizio quando si chiede un percorso. La richiesta include le istruzioni
  `steps=true`; gli avvisi di svolta si basano esclusivamente sui passaggi
  `maneuver`/`modifier` e sulle distanze di OSRM, non sulla forma della linea
  del percorso. Per produzione va configurato un servizio OSRM proprio o un
  provider con termini appropriati.
- I suggerimenti per città e vie usano **Photon** (`photon.komoot.io`), un
  geocoder open source basato su OpenStreetMap con ricerca typeahead
  ([progetto e API](https://github.com/komoot/photon)). Le query vengono
  inviate dopo almeno 3 caratteri, con debounce di 550 ms, fino a 5 risultati
  e un intervallo minimo di un secondo tra richieste; l'utente deve selezionare
  esplicitamente un risultato. L'istanza pubblica chiede un uso ragionevole,
  può limitare o bloccare traffico intenso e non garantisce disponibilità; non
  offre SLA ed è destinata a dimostrazioni, non a carichi di produzione.
  Le query digitate nei campi sono trasmesse al servizio. Per produzione usare
  un'istanza Photon propria o un provider con termini adeguati. I risultati
  mostrano l'attribuzione © OpenStreetMap contributors (ODbL).
- Gli indirizzi digitati senza selezionare un suggerimento sono geocodificati
  con Nominatim pubblico (`nominatim.openstreetmap.org`) quando si calcola il
  percorso. Il pulsante di posizione usa inoltre il reverse geocoding Nominatim
  per convertire un fix GPS recente in un indirizzo da inserire nel campo
  "Partenza"; coordinate e query vengono inviate a questo servizio. Nominatim
  è gratuito ma senza garanzia o SLA; il client attende almeno un secondo tra richieste e
  identifica l'app con User-Agent, in linea con la
  [policy di Nominatim](https://operations.osmfoundation.org/policies/nominatim/).
  Nominatim non viene usato per autocomplete. Il servizio può limitare o
  rifiutare richieste e non è adatto a carichi di produzione; per quel caso
  usare un'istanza propria o un provider con termini adeguati.

## Permessi e limiti

L'app richiede `INTERNET` e, solo su richiesta dell'utente,
`ACCESS_COARSE_LOCATION` / `ACCESS_FINE_LOCATION`. Avviare la modalità reale
richiede il permesso posizione e un fix GPS/rete; se il permesso è negato, il
fix non arriva o il servizio di routing non è raggiungibile, l'app mostra un
messaggio e non avvia il viaggio reale. La modalità GPS/mappa può comunque
esplorare la mappa ma non calcolare un percorso senza una posizione di partenza;
la modalità con partenza e arrivo digitati non richiede il permesso di posizione
e permette di simulare il tragitto. Il tracking viene fermato quando l'Activity
va in background e riprende quando torna in primo piano; non è implementato un
servizio di localizzazione in background né una notifica persistente.

I suggerimenti Photon partono mentre si scrivono gli indirizzi, dopo il debounce
e la soglia minima indicati sopra; è possibile ignorarli e inserire manualmente
il testo, che sarà geocodificato solo premendo il pulsante di calcolo. Il
pulsante circolare aggiorna "Partenza" soltanto dopo aver ricevuto un fix
GPS/rete recente e risolto l'indirizzo; senza permesso o fix il campo resta
invariato e viene mostrato un messaggio. Le
tessere sono caricate dal servizio pubblico OpenFreeMap mentre si esplora la
mappa. Non è previsto il download offline. In assenza di rete, mappa,
suggerimenti, geocodifica e routing possono non funzionare; in tal caso
l'inserimento manuale resta disponibile, ma richiede comunque la rete per
calcolare il percorso.

## Verifiche

I test unitari coprono gli URL e le risposte di Nominatim/OSRM/Photon, la
conversione delle coordinate GeoJSON, l'estrazione delle manovre OSRM e
l'avviso singolo a 300 m, il posizionamento GPS lungo la rotta,
l'interpolazione/orientamento della simulazione, la decisione di ricalcolo
all'avvio reale e la freschezza dei fix GPS. Eseguirli con
`gradlew.bat testDebugUnitTest`.
