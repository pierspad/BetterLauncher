# Release automatiche su Google Play

L’automazione usa questi canali:

| Branch | Release GitHub | Google Play |
| --- | --- | --- |
| `main` | stabile, `vX.Y.Z` | produzione, `production` |
| `dev` | prerelease, `vX.Y.Z-dev.N` | test aperti, `beta` |
| `codex/gesture-research` e altri branch | nessuna, solo CI | nessun invio |

Un push viene verificato dalla CI. Semantic-release crea una versione quando i
commit lo richiedono (`fix:`, `feat:`, ecc.); un push di sola documentazione o CI
non genera automaticamente una nuova versione dell’app. L’invio Play segue la
pubblicazione del relativo APK/AAB firmato su GitHub. È il job **Publish automatically
to Google Play**, dentro la stessa esecuzione **Release**: non compare come una
seconda esecuzione nell’elenco Actions. Aprire la release per vedere tutti i job e
il riepilogo dell’invio automatico. Il workflow manuale serve per riprovare o
promuovere una versione esistente, non per completare ogni rilascio normale.

I branch sperimentali non attivano il workflow Release al push. Anche un avvio
manuale di Release o Publish Play su questi branch salta i job di pubblicazione.
Per rendere questa protezione effettiva sui branch principali, le modifiche ai
workflow devono essere integrate anche lì.

Il canale `beta` è un test aperto di BetterLauncher: gli aggiornamenti sono per
chi aderisce al test, non per gli utenti solo in produzione. Occorre attivare e
configurare il test aperto nella Play Console (paesi, disponibilità e adesione).
Link di adesione: https://play.google.com/apps/testing/com.pierspad.betterlauncher
Non è il programma beta di Android/Xiaomi. Per un gruppo privato serve invece un
canale di test chiuso e il relativo identificatore, oggi non configurato qui.
Il codice di versione resta unico tra beta e produzione: la promozione a stabile
deve avere un codice almeno pari alla beta per aggiornare anche i tester.
La sincronizzazione della scheda Play resta comune ai canali; il branch beta
isola il binario, non i testi della scheda.

## Accesso Google

L’app deve già esistere in Play Console, con un primo APK/AAB caricato e le
informazioni richieste da Google completate. L’API non crea l’app e non accetta
accordi o dichiarazioni al posto del titolare.

1. In [Google Cloud Console](https://console.cloud.google.com/), abilita la
   [Google Play Android Developer API](https://console.cloud.google.com/apis/library/androidpublisher.googleapis.com).
2. Crea un account di servizio in **IAM e amministrazione → Account di servizio**.
   Non serve il ruolo Owner del progetto Cloud.
3. In **Play Console → Utenti e autorizzazioni**, invita l’email dell’account di
   servizio e concedi accesso a BetterLauncher. Servono visualizzazione delle
   informazioni dell’app, rilascio sui canali di test e **rilascio in produzione**.
   Il solo permesso per i test non basta per `main`.
4. Genera una chiave JSON e salvala nel secret GitHub
   `GOOGLE_PLAY_SERVICE_ACCOUNT_JSON`. Non inserirla nel repository.

```sh
gh secret set GOOGLE_PLAY_SERVICE_ACCOUNT_JSON --repo pierspad/BetterLauncher < /percorso/privato/account-di-servizio.json
```

La firma usa i secret `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` e
`KEY_PASSWORD`. Il certificato deve corrispondere alla chiave di caricamento
accettata da Play; può essere diverso dalla chiave con cui Google firma gli APK
consegnati agli utenti.

## Attivazione e comportamento

La variabile GitHub `GOOGLE_PLAY_AUTO_PUBLISH=true` abilita l’invio automatico.
Il canale viene scelto dal branch, senza una variabile globale di canale che
possa mescolare produzione e test. Lo stato richiesto è `completed`.

Per scelta del maintainer, se ci sono modifiche già in revisione, l’automazione
annulla quella revisione e reinvia l’insieme delle modifiche con la nuova versione
(`CANCEL_IN_REVIEW_AND_SUBMIT`). Se Google Play rifiuta l’invio automatico a
revisione (ad esempio per restrizioni dell'account o modifiche alla scheda che
richiedono conferma dalla console, errore `changesNotSentForReview`), lo script
committa comunque l'edit con `changesNotSentForReview=true`. Le modifiche restano
salvate e possono essere inviate a revisione dall'interfaccia di Google Play Console.
Restano applicabili i tempi di revisione e le impostazioni di pubblicazione gestita
di Google.

L’approvazione della prima release pubblica non richiede di cambiare workflow:
`main` è già configurato per produzione. La prima pubblicazione può comunque
richiedere di completare passaggi in Console che l’API non può sostituire.

## Riprova o promozione di una versione esistente

Usa **Actions → Publish existing release to Google Play → Run workflow**:

- `tag`: un tag GitHub già pubblicato, per esempio `v1.5.0`;
- `track`: `production` oppure `beta`;
- `status`: `completed`, oppure `draft` per preparare una bozza;
- `changes_not_sent_for_review`: `false` per invio immediato (con recupero automatico), oppure `true` per preparare la release senza inviarla subito a revisione.

Il workflow scarica l’AAB firmato dalla release GitHub. Se un bundle con lo stesso
SHA-256 è già presente su Play, riutilizza il suo versionCode: permette di
promuovere beta → produzione senza un secondo upload. Se la stessa versione è
già selezionata sul canale con lo stesso stato, aggiorna soltanto le descrizioni
che differiscono. Se anche queste sono identiche, non reinvia la revisione.
Una prerelease `-dev.N` viene rifiutata sul canale di produzione.

## Descrizioni dello store versionate

Titolo e descrizioni sono in `fastlane/metadata/android/<lingua>/`:

- `title.txt`: titolo, massimo 30 caratteri;
- `short_description.txt`: descrizione breve, massimo 80 caratteri;
- `full_description.txt`: descrizione completa, massimo 4.000 caratteri.

L’azione `publish-play` sincronizza tutte le lingue di `PLAY_LOCALES` per la
produzione; per la beta seleziona `it-IT`, `en-US`, `ca` ed `es-ES`. Testi e bundle
usano lo stesso edit Google Play. Prima di contattare Google, controlla che tutti
i file selezionati siano leggibili, non vuoti e nei limiti. La cartella `de` resta
disponibile per F-Droid e non viene inviata a Play.

In produzione vengono sincronizzati anche gli screenshot del telefono. Ogni
lingua selezionata con una cartella `images/phoneScreenshots/` deve avere da due a
otto JPEG numerati; attualmente sono presenti sei immagini in inglese e sei in
italiano. Le lingue senza immagini locali conservano quelle già presenti su Play.
Il controllo degli hash evita caricamenti ripetuti. Video, icona e immagine in
evidenza restano conservati. Le modifiche identiche non vengono inviate di nuovo.
Una descrizione può essere aggiornata anche quando
il bundle è già sul canale: il workflow manuale usa i testi del branch su cui
viene eseguito, insieme all’AAB del tag scelto. Questo permette di correggere i
testi senza creare un nuovo binario. Un push di soli testi non crea una release;
in quel caso avvia il workflow manuale con il tag pubblicato.

Per aggiungere una lingua a Play, prepara tutti e tre i file e aggiungila a
`PLAY_LOCALES` nello script e a `--metadata-locales` nell’azione GitHub. Le
modifiche alla scheda sono comuni ai canali dell’app e restano soggette alla
revisione Google, anche quando il bundle viene inviato al canale beta.

## Screenshot e immagini dello store

Le immagini si aggiornano da Play Console, selezionando BetterLauncher e poi
**Aumenta gli utenti → Presenza nello store → Scheda dello store principale →
Elementi grafici** (le etichette possono variare con la lingua della console).
Nella sezione screenshot del telefono aggiungi le nuove immagini, rimuovi quelle
superate e riordinale. Seleziona le altre lingue per eventuali immagini
localizzate. Salva e invia le modifiche a revisione dalla Panoramica pubblicazione;
con pubblicazione gestita occorre anche pubblicare dopo l'approvazione.
Non serve creare una nuova versione APK/AAB per cambiare gli screenshot.

Google richiede JPEG o PNG a 24 bit senza trasparenza, dimensioni tra 320 e
3840 pixel e lato maggiore non oltre il doppio del minore. Per una serie
verticale uniforme è pratico usare 1080×1920. La grafica in primo piano usa
1024×500. Mostra l'esperienza reale della versione disponibile e aggiungi un
breve testo alternativo. Le immagini della scheda sono condivise tra i canali:
non presentare una funzione disponibile solo in beta come già stabile.

L'automazione attuale sincronizza titolo e descrizioni, **non carica immagini**:
un push non sostituisce gli screenshot caricati dalla console.
Riferimento: [gestione delle risorse di anteprima](https://support.google.com/googleplay/android-developer/answer/9866151).

## Versioni e riproducibilità

Google Play usa una sola sequenza di versionCode per tutti i canali. Prima di
preparare una release, lo script considera i contatori di tutti i tag stabili e
dev, quindi assegna il successivo. I workflow di release sono serializzati per
impedire che due branch scelgano lo stesso contatore.

Il contatore viene scritto e committato in `gradle.properties`: compilare il tag
non dipende dall’ora o dal numero di esecuzione della CI. F-Droid continua a
seguire soltanto i tag stabili.

## Collegamenti nell’app e revisione

Il pulsante con la stellina nelle Impostazioni apre la scheda di BetterLauncher
su Google Play (`com.pierspad.betterlauncher`) per consentire all’utente di lasciare
una recensione. L’helper usa l’URL di questa app. Il pulsante Condividi rimanda al
repository BetterLauncher.

Il vecchio collegamento alla scheda di Olauncher non deve essere ripristinato:
la prova allegata al rifiuto Play mostrava proprio quella destinazione. L’invio
API completato non equivale all’approvazione della revisione Google.

## Riferimenti

- [Accesso all’API](https://developers.google.com/android-publisher/getting_started)
- [Canali e pubblicazione](https://developers.google.com/android-publisher/tracks)
- [Bundle e SHA-256](https://developers.google.com/android-publisher/api-ref/rest/v3/edits.bundles)
- [Conferma e gestione delle revisioni](https://developers.google.com/android-publisher/api-ref/rest/v3/edits/commit)
- [Permessi Play Console](https://support.google.com/googleplay/android-developer/answer/9844686)

- [Schede localizzate tramite API](https://developers.google.com/android-publisher/api-ref/rest/v3/edits.listings)
