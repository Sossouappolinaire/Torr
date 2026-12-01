# kouamdv — projet Android Java

Projet Android natif, et non export de la version web. Les moteurs BitTorrent et HLS du projet fourni sont conservés.

## Organisation des fichiers

Tout est à la racine : fichiers Java (`MainActivity.java`, `TorrentManager.java`…), tests (`*Test.java`), manifeste, Gradle et ressources. Les ressources portent le type en préfixe : `layout_…xml`, `drawable_…xml`, `menu_…xml`, `values_…xml`, `xml_…xml`. Pendant la compilation sur GitHub, l'étape « Preparer la structure Android » du workflow les range automatiquement dans un dossier temporaire `_proj/` avec l'arborescence qu'Android exige (`app/src/main/java/...`, `app/src/main/res/layout/...`). Ce dossier n'est jamais à envoyer sur GitHub. Pour ajouter un écran : créez `layout_mon_ecran.xml` (il devient `R.layout.mon_ecran`) ; pour une nouvelle classe Java : ajoutez simplement `MaClasse.java`. En cas d'échec, le résumé de l'erreur s'affiche sur la page de l'exécution.

## Compiler sur GitHub

1. Décompressez le ZIP.
2. Créez un dépôt GitHub et placez **tous les fichiers** à la racine du dépôt. Il n'y a aucun dossier, sauf le dossier caché `.github` (qui contient le workflow) : n'oubliez pas de l'envoyer.
3. Ouvrez **Actions → Compiler APK Android → Run workflow** (ou envoyez les fichiers : la compilation démarre automatiquement).
4. À la fin d'une exécution réussie, téléchargez **Artifacts → kouamdv-apk-debug**, puis décompressez-le pour obtenir `app-debug.apk`.

Le workflow installe Java 17, Gradle 8.7 et Android SDK 34, exécute les tests puis compile un APK de test signé automatiquement. Aucune clé secrète n'est nécessaire. Pour une publication en boutique, une signature de production est nécessaire ; elle n'est pas incluse.

## Recherche

Sur l'accueil, saisissez un titre de film ou série et appuyez sur **Rechercher** ou sur la touche de recherche du clavier. Un titre vide est refusé. L'application ouvre exactement `https://www7.torrent9.to/torrents_films.html` dans le navigateur Android. Le titre n'est pas transmis au site : il s'agit de l'ouverture de la page demandée, pas d'un moteur de recherche distant. La disponibilité du site dépend de celui-ci.

Importez ensuite un fichier `.torrent` depuis l'accueil. Utilisez uniquement des contenus que vous êtes autorisé à télécharger.

## Vérifications et limites

La structure Android, les fichiers XML et les dépendances de compilation ont été contrôlés lors de la préparation. Les tests Java de recherche sont inclus. La compilation Android complète et les téléchargements natifs doivent être vérifiés par l'exécution GitHub Actions et sur un téléphone Android ; aucun APK précompilé n'est livré dans ce ZIP.

## Taille de l'APK et téléchargements YouTube/Facebook

- Le build produit désormais **un APK par architecture** (`app-arm64-v8a-debug.apk` pour la plupart des téléphones, `app-armeabi-v7a-debug.apk` pour les 32 bits). Installez un seul des deux.
- yt-dlp est mis à jour (version nightly) avant chaque téléchargement ; il faut une connexion internet.
- Pour les vidéos Facebook / YouTube qui exigent une connexion (« Please sign in », « No video formats found »), connectez-vous d'abord dans l'onglet **Navigateur** : ses cookies sont transmis à yt-dlp.

## YouTube et Facebook (version actuelle)

- **YouTube** : yt-dlp ne passe plus. Quand on colle un lien YouTube (accueil, partage, ou bouton télécharger du navigateur), l'application applique l'astuce « ss » : `youtube.com` devient `ssyoutube.com`, ce qui ouvre savefrom.net dans l'onglet Navigateur avec le lien déjà rempli. Choisissez **360p** sur la page puis appuyez sur Télécharger : le fichier va dans `uptelech`.
- **Facebook** : yt-dlp avec le format 360p en priorité (repli sur la plus petite qualité disponible).

## N'importe quelle vidéo, torrents, magnet

- Collez dans l'accueil (ou partagez vers l'appli) **n'importe quel lien** : page de vidéo de n'importe quel site (yt-dlp, 360p), lien magnet, lien .torrent. YouTube passe par l'astuce « ss ».
- Les liens `magnet:` cliqués dans l'onglet Films & Séries ou Navigateur sont pris en charge (récupération des pairs jusqu'à 90 s). L'appli sait aussi ouvrir les liens magnet depuis d'autres applis.
- Des trackers publics sont ajoutés aux torrents, et l'onglet Téléchargements affiche le nombre de pairs et la vitesse (0 pair = torrent sans source pour l'instant).

## Sites de torrents

Torrent9 change d'adresse en permanence. Dans l'onglet Films & Séries, **appui long sur « Rechercher »** : choix entre OxTorrent, YTS, 1337x, EZTV, Torrent9 (.app) ou une adresse saisie à la main. Si le site ne répond pas, la liste s'ouvre toute seule. Le site choisi est mémorisé.
