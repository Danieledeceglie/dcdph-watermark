# DCD Watermark

App Android nativa che applica automaticamente il tuo logo alle foto scattate con la **fotocamera Xiaomi originale** e a quelle **trasferite dalla reflex**, senza sostituire la fotocamera, senza root e senza modificare gli originali.

Progettata per **Xiaomi 15T Pro / HyperOS** (Android 15+), funziona su Android 10 e successivi.

## Come funziona

1. Scatti con la fotocamera Xiaomi, oppure trasferisci le foto dalla reflex con l'app del produttore.
2. Android registra la foto in MediaStore. DCD Watermark se ne accorge (osservatore MediaStore + job di sistema di riserva).
3. L'app crea una **copia** con il logo nell'album di destinazione (predefinito `DCIM/DCD Watermark/`, nome modificabile nella scheda *Elabora*), alla stessa risoluzione e con gli EXIF copiati. L'originale resta intatto.
4. Un registro interno impedisce di elaborare due volte la stessa foto.

L'elaborazione avviene offline. La rete serve solo a controllare e scaricare gli aggiornamenti dell'app.

### Colore dinamico del logo

Con **Colore del logo → Automatico** l'app misura la luminosità della foto esattamente sotto le parti visibili del logo e lo rende **bianco sugli sfondi scuri** e **scuro (#1C1C1C) su quelli chiari**, foto per foto. Lo stesso calcolo è usato nell'anteprima. In alternativa: *Originale* (colori del PNG), *Bianco*, *Scuro*.

## Installazione

1. Scarica `DCD-Watermark-x.y.z.apk` dalla sezione **Releases** del repository (oppure da *Actions → ultima esecuzione → Artifacts*).
2. Apri l'APK sul telefono. HyperOS chiede di consentire l'installazione da "File" o dal browser: concedila.
3. Se compare l'avviso di sicurezza Xiaomi, scegli *Installa comunque*.
4. Nella scheda *Automatico → Aggiornamenti* tocca **Consenti installazione** e attiva "Consenti da questa fonte".

> Passaggio dalla 0.1.x/0.2.x: dalla 0.3.0 l'app ha una nuova firma. Disinstalla una sola volta la versione precedente e installa la nuova; da lì in poi si aggiorna da sola.

## Aggiornamento automatico

- All'apertura e ogni 12 ore (con rete) l'app legge l'ultima Release del repository GitHub.
- Se trova una versione più recente scarica l'APK e lo installa **solo se** ha lo stesso nome pacchetto, una versione superiore e **la stessa firma** dell'app installata.
- Il primo aggiornamento chiede una conferma ad Android (l'app era stata installata dal browser/File). Dai successivi, su Android 12+, l'aggiornamento avviene senza conferma; HyperOS può comunque mostrare la sua scansione di sicurezza.
- Si può disattivare o forzare con *Controlla ora*.
- Requisito: il repository deve essere **pubblico**, altrimenti il telefono non può leggere le Release senza credenziali.

## Backup su Google Foto o Amazon Photos

Non serve un collegamento diretto: entrambe le app sanno già salvare una cartella del telefono, e l'album di destinazione è una normale cartella in DCIM.

- **Google Foto**: foto profilo → Impostazioni di Foto → Backup → *Esegui il backup delle cartelle del dispositivo* → attiva l'album di DCD Watermark.
- **Amazon Photos**: Impostazioni → *Salvataggio automatico* → *Cartelle* → attiva l'album di DCD Watermark.

Così l'app resta offline, senza password Google/Amazon, e le copie con il logo vengono caricate come ogni altra foto.

## Primo avvio

1. **Permessi**: concedi *Foto → Consenti tutto* (non "Seleziona foto"), *Notifiche* e, se richiesto, *Posizione nei contenuti multimediali*.
2. **Scheda Watermark**: scegli il logo (i tuoi due loghi sono già inclusi; puoi importarne altri in PNG), posizione, dimensione, opacità e margine. L'anteprima si aggiorna in tempo reale; con *Scegli foto di anteprima* la provi su una foto vera.
3. **Scheda Automatico**: seleziona gli album sorgente e attiva il monitoraggio.
4. **Scheda Elabora**: applica il logo alle foto già esistenti, scegliendole una per una o per album intero.

### Album sorgente: Xiaomi e reflex

| Origine | Album da selezionare |
|---|---|
| Fotocamera Xiaomi | `Camera` (`DCIM/Camera`), selezionato in automatico |
| Nikon SnapBridge | la cartella SnapBridge (di solito `DCIM/SnapBridge` o `Pictures/SnapBridge`) |
| Canon Camera Connect | la cartella Camera Connect / Canon |
| Sony Creators' App / Imaging Edge | la cartella dell'app Sony |
| Fujifilm XApp, Lumix Sync, OM Image Share | la cartella creata dall'app |
| Lettore SD / USB-C (OTG) | la cartella in cui copi le foto sul telefono |

Il percorso esatto dipende dalla versione dell'app del produttore: l'album compare nell'elenco dopo il **primo trasferimento**; tocca *Aggiorna elenco* e selezionalo. Le foto di una scheda SD o chiavetta collegata vanno **copiate** nella memoria del telefono: Android non indicizza le memorie USB esterne.

## Configurazione HyperOS (indispensabile)

HyperOS chiude in modo aggressivo le app in background. Nella scheda *Automatico → Configurazione HyperOS* trovi i collegamenti diretti:

1. **Risparmio batteria → Nessuna restrizione** (Impostazioni → App → DCD Watermark → Risparmio batteria).
2. **Avvio automatico → attivo** (Impostazioni → App → Gestisci app → DCD Watermark → Avvio automatico). Serve per ripartire dopo un riavvio.
3. **Notifiche consentite**: la notifica fissa "DCD Watermark attivo" è obbligatoria per Android e mantiene vivo il servizio. Puoi silenziarla, non disattivarla.
4. **Blocca l'app nelle recenti**: apri il multitasking, tieni premuta la scheda di DCD Watermark e tocca il lucchetto. Così "Pulisci tutto" non la chiude.

## Permessi usati

| Permesso | Perché |
|---|---|
| `READ_MEDIA_IMAGES` (Android 13+) / `READ_EXTERNAL_STORAGE` (≤12) | vedere le nuove foto e leggerle |
| `ACCESS_MEDIA_LOCATION` | leggere le coordinate GPS originali e copiarle negli EXIF (senza, Android le rimuove) |
| `POST_NOTIFICATIONS` | notifica del servizio di monitoraggio |
| `FOREGROUND_SERVICE_SPECIAL_USE` | servizio di monitoraggio continuo |
| `FOREGROUND_SERVICE_DATA_SYNC` | richiesto dalla libreria WorkManager |
| `RECEIVE_BOOT_COMPLETED` | riattivare il monitoraggio dopo il riavvio |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | chiedere l'esclusione dall'ottimizzazione batteria |
| `INTERNET` (anche sito e Drive), `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` | aggiornamento automatico da GitHub |

La scrittura in `DCIM/DCD Watermark` non richiede permessi: l'app crea i file tramite MediaStore.

## Scelte tecniche e restrizioni Android verificate

- **Rilevamento delle nuove foto**: un'app non può intercettare lo scatto della fotocamera di sistema. L'unico metodo senza root è osservare MediaStore. DCD Watermark usa tre livelli:
  1. **servizio in primo piano** con `ContentObserver` (reazione in 3-5 secondi);
  2. **job con trigger sul contenuto MediaStore** (WorkManager/JobScheduler), che risveglia l'app se il servizio è stato chiuso;
  3. **controllo periodico ogni 15 minuti**, l'intervallo minimo consentito da Android.
- **Tipo di servizio `specialUse`**: da Android 15 i servizi `dataSync` e `mediaProcessing` possono girare solo 6 ore ogni 24 in background e `dataSync` non può partire dall'avvio del telefono. `specialUse` non ha questi limiti ed è adatto a un'app installata fuori dal Play Store.
- **Accesso parziale alle foto (Android 14+)**: con "Seleziona foto" l'app non vede gli scatti nuovi; l'interfaccia lo segnala.
- **Risoluzione**: l'immagine viene decodificata a piena risoluzione (50 MP Xiaomi ≈ 200 MB di RAM, gestiti nella memoria nativa). Solo in caso di memoria esaurita si ripiega su metà risoluzione, annotandolo nello storico.
- **Orientamento**: i pixel vengono raddrizzati in decodifica e il tag Orientation impostato a "normale".

## Limiti noti

- **EXIF**: vengono copiati data/ora, fotocamera, obiettivo, esposizione, ISO, focale, GPS e numeri di serie. **Non** vengono copiati i MakerNote proprietari (dati specifici Xiaomi/Nikon/Canon), XMP, la miniatura incorporata e i dati di profondità.
- **JPEG ricompresso**: il logo richiede una nuova codifica (qualità predefinita 95, regolabile 80-100). La perdita è minima ma il file non è identico bit a bit.
- **HEIF/HEIC** → la copia viene salvata in **JPEG**. **PNG** resta PNG (senza EXIF).
- **Ultra HDR**: la gain map viene rimossa, quindi la copia è SDR. Altrimenti il logo verrebbe schiarito in modo imprevedibile sugli schermi HDR.
- **RAW** (NEF, CR3, ARW, DNG...) non è supportato: usa i JPEG della reflex (JPEG o RAW+JPEG).
- **Ritardo**: se HyperOS chiude il servizio nonostante le impostazioni, la foto viene elaborata al successivo risveglio del job (secondi o fino a 15 minuti).
- **Monitoraggio dal momento dell'attivazione**: le foto precedenti si elaborano dalla scheda *Elabora*.
- **Risoluzione del logo**: i loghi inclusi sono larghi circa 800-900 px. Su una foto da 50 MP con dimensione al 20% il logo viene ingrandito di circa 1,4×. Per la massima nitidezza importa un PNG largo almeno 2000 px.
- **Firma APK**: `signing/dcd-watermark.p12` è cifrato. La password esiste solo nel Secret GitHub `DCD_KEYSTORE_PASSWORD` (Settings → Secrets and variables → Actions). Senza il Secret la CI compila e testa ma non pubblica la Release. **Conserva la password anche altrove**: se va persa, gli aggiornamenti automatici non funzioneranno più e servirà una reinstallazione.

## Galleria del sito e Aruba Drive

### Sito (hosting Aruba con PHP)
1. Carica la cartella `server/galleria/` nella radice del sito (File Manager di Aruba o FTP), per esempio come `www.danieledeceglie.it/galleria/`.
2. Copia `config.example.php` in `config.php` e incolla il **token segreto** (almeno 24 caratteri). `config.php` non è nel repository.
3. Assicurati che la cartella `galleria/foto/` sia scrivibile (permessi 755).
4. Nell'app: *Impostazioni → Galleria del sito* → indirizzo `www.danieledeceglie.it/galleria` + token → **Salva e prova**.
5. Da *Tagga e invia* tocca **Sul sito**: la foto compare in `www.danieledeceglie.it/galleria/` con il nome del soggetto (filtro per soggetto, ingrandimento, scorrimento).

Sicurezza: senza token il server rifiuta tutto; accetta solo immagini vere (controllo del contenuto, non dell'estensione); nella cartella `foto/` l'esecuzione di codice è disattivata; `config.php` e `gallery.json` non sono accessibili dal web. Le foto per il sito sono ridimensionate (1600/2560 px o originale) e **senza EXIF/GPS**.

Per collegarla al resto del sito basta un link a `/galleria/` nel menu.

### Aruba Drive (WebDAV)
1. Nel Drive web apri *Impostazioni file* (in basso a sinistra) e copia l'**indirizzo WebDAV**.
2. *Impostazioni personali → Sicurezza → Crea nuova password per app* (non usare la password principale).
3. Nell'app: *Impostazioni → Aruba Drive* → indirizzo WebDAV, nome utente, password per app, cartella → **Salva e prova**.
4. Da *Tagga e invia* tocca **Su Drive**: la copia viene salvata a piena risoluzione con tutti gli EXIF.

Le credenziali restano nella memoria privata dell'app sul telefono.

## Compilazione

Requisiti: JDK 17 e Android SDK (API 35).

```bash
./gradlew testDebugUnitTest lintDebug assembleRelease
# APK: app/build/outputs/apk/release/app-release.apk
```

Ogni push su `main` esegue test, lint e build con GitHub Actions. Un tag `v*` pubblica l'APK in una Release.

## Struttura

```
app/src/main/java/it/dd/watermark/
  core/     geometria del logo, rendering, elaborazione foto, EXIF, motore con mutex
  data/     preferenze e registro anti-duplicati (SQLite)
  media/    query MediaStore (album, foto, risoluzione URI)
  service/  servizio in primo piano, WorkManager, avvio al boot, notifiche
  ui/       Jetpack Compose + Material 3 (tema chiaro/scuro/sistema)
```
