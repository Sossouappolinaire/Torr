# kouamdv — projet Android Java

Projet Android natif, et non export de la version web. Les moteurs BitTorrent et HLS du projet fourni sont conservés.

## Compiler sur GitHub

1. Décompressez le ZIP.
2. Créez un dépôt GitHub et placez **le contenu** du dossier `kouamdv-android` à la racine du dépôt : `app/`, `.github/`, `build.gradle`, `settings.gradle` et `gradle.properties`. N'omettez pas le dossier caché `.github`.
3. Ouvrez **Actions → Compiler APK Android → Run workflow** (ou faites un envoi de fichiers : la compilation démarre automatiquement).
4. À la fin d'une exécution réussie, téléchargez **Artifacts → kouamdv-apk-debug**, puis décompressez-le pour obtenir `app-debug.apk`.

Le workflow installe Java 17, Gradle 8.7 et Android SDK 34, exécute les tests puis compile un APK de test signé automatiquement. Aucune clé secrète n'est nécessaire. Pour une publication en boutique, une signature de production est nécessaire ; elle n'est pas incluse.

## Recherche

Sur l'accueil, saisissez un titre de film ou série et appuyez sur **Rechercher** ou sur la touche de recherche du clavier. Un titre vide est refusé. L'application ouvre exactement `https://www7.torrent9.to/torrents_films.html` dans le navigateur Android. Le titre n'est pas transmis au site : il s'agit de l'ouverture de la page demandée, pas d'un moteur de recherche distant. La disponibilité du site dépend de celui-ci.

Importez ensuite un fichier `.torrent` depuis l'accueil. Utilisez uniquement des contenus que vous êtes autorisé à télécharger.

## Vérifications et limites

La structure Android, les fichiers XML et les dépendances de compilation ont été contrôlés lors de la préparation. Les tests Java de recherche sont inclus. La compilation Android complète et les téléchargements natifs doivent être vérifiés par l'exécution GitHub Actions et sur un téléphone Android ; aucun APK précompilé n'est livré dans ce ZIP.
