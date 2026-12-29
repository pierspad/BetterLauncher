# Aggiungere e creare pacchetti icone

Un pacchetto icone Android è un’app installabile: il suo file termina con
**`.apk`**. BetterLauncher legge le icone da quell’app. Un archivio ZIP, una
cartella di SVG o il progetto salvato da un editor non sono ancora un pacchetto
installato.

## Usare un pacchetto già pronto

1. Apri **BetterLauncher → Impostazioni → Icone** e tocca **Pacchetto icone: nome**.
2. Se il pacchetto è già installato, tocca il suo nome nella lista.
3. Altrimenti installa il pacchetto dallo store oppure apri il file `.apk` dal
   browser o dal file manager del dispositivo e conferma l’installazione con
   Android.
4. Torna in BetterLauncher e scegli il pacchetto nella lista aggiornata.

La lista scorre, mentre il pulsante **Renkin · GitHub** resta visibile in basso.
L’icona informazioni mostra subito la guida nella stessa finestra. La freccia
Indietro in alto e il tasto Indietro di Android riportano alla lista, conservandone
la posizione. Un tocco fuori dal dialogo lo chiude completamente. Per tornare alle
icone predefinite, seleziona **Lawnicons (predefinito)**.
Se vuoi conservare i colori del pacchetto, attiva **Usa le icone colorate**;
altrimenti le icone associate vengono colorate come il testo del launcher.

## Creare un pacchetto e associare le icone alle app

Puoi usare [Renkin e la sua guida su GitHub](https://github.com/renkindevbugs/Renkin#readme),
un editor che crea pacchetti Android installabili.

1. In Renkin scegli le app da personalizzare.
2. Per ogni app assegna un’icona: puoi prenderla da un pacchetto già installato,
   modificarla oppure scegliere una tua immagine, anche SVG.
3. Salva le modifiche e usa la funzione di creazione del pacchetto. Renkin genera
   un `.apk` con le associazioni tra app e icone.
4. Installa il pacchetto generato. Avere installato soltanto Renkin non basta:
   occorre installare anche il pacchetto che hai creato.
5. Torna in BetterLauncher, tocca **Pacchetto icone: nome** e scegli il
   pacchetto generato.

Dopo aver modificato altre icone, crea nuovamente e aggiorna il pacchetto.
BetterLauncher aggiorna le icone quando il pacchetto viene sostituito.

## Se un’icona non compare

- Controlla che il pacchetto generato sia installato e selezionato, oltre all’editor.
- Dopo aver modificato un progetto, ricrea e installa il nuovo `.apk`.
- Verifica l’associazione con l’app corretta: il nome mostrato a schermo non è
  l’identificatore Android. App diverse o attività diverse possono richiedere
  associazioni diverse; Renkin gestisce queste associazioni scegliendo l’app.
- Le app non coperte usano Lawnicons in modalità monocromatica, oppure l’icona
  originale quando non c’è un’icona integrata o è attiva la modalità a colori.

Il supporto attuale legge le associazioni standard `appfilter.xml`. Maschere,
composizione di sfondi e icone dinamiche di calendario/orologio non sono incluse.
I simboli dei preferiti scelti manualmente e le immagini delle scorciatoie restano
indipendenti dal pacchetto.

## Verifica del 29 dicembre 2026

Build debug, lint, 38 test Python, 4 test Node e tutti i 15 gruppi di regressione
Android sono passati sul telefono Android 14 (API 34). Il dialogo è verificato in
24 configurazioni linguistiche, anche RTL, con testo al 100% e al 200%, sia in
verticale sia in orizzontale. Sono state controllate anche le anteprime renderizzate
in italiano e arabo.
