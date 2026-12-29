# Poketeam

![Aperçu de Poketeam : écrans Équipe, Types, Conseils et Historique des saves](docs/images/apercu.jpg)

Application Android (Kotlin + Jetpack Compose, Material 3) pour analyser des jeux Pokémon DS et GBA à
partir de **votre** ROM et de **votre** save, entièrement en local, sans serveur.

Jeux pris en charge :

- **Pokémon Renegade Platinum** (DS, ROM hack de Platine US, code `CPUE`) ; Platine US « vanilla » est
  aussi reconnu.
- **Pokémon Odyssey** (GBA, ROM hack de Rouge Feu US, code `BPRE`), testé avec la version française 4.1.39.

L'interface est en français ; les noms tirés du jeu restent tels qu'ils sont dans la ROM.

> Les écrans ci-dessus sont des maquettes fidèles à l'interface, remplies avec des données d'exemple
> (l'app n'affiche rien sans votre ROM, qui ne peut pas être fournie ici).

## Installation

Téléchargez `app-<version>.apk` depuis la dernière
[Release](https://github.com/Rycrem/Poketeam/releases/latest) et installez-le sur le téléphone
(Android 8.0 ou plus). Au premier lancement, choisissez votre ROM (`.nds` ou `.gba`) puis, si vous
voulez, votre save (`.sav`, `.dsv` ou `.srm`). Les versions suivantes s'installent ensuite par la mise à jour automatique.

## Fonctions

- **Types** : table d'efficacité 18×18 extraite de la ROM (le type Fée de Renegade est pris en compte).
  Si l'extraction échoue, la table de la 6e génération est utilisée et un avertissement est affiché.
- **Pokédex** : types, stats, talents, attaques par niveau, CT/CS, évolutions, icônes, lieux de capture.
- **Zones** : ce qu'on trouve dans chaque lieu (méthode, niveaux, %), sous-zones regroupées par lieu,
  filtres « pas encore capturé » (Pokédex de la save) et par type.
- **Équipe** : importée de la save ou saisie à la main ; tableau des forces/faiblesses par type
  attaquant et couverture offensive.
- **Conseils** : faiblesses partagées, types d'attaque manquants, Pokémon capturables qui comblent les
  trous, IV/nature/talent des membres, analyse du prochain champion d'arène (selon les badges ;
  pas dans Odyssey, qui n'a pas d'arènes : ses badges sont les strates terminées).
- **Éditeur de save** : Pokémon (espèce, forme, surnom, niveau, bonheur, objet, talent, attaques, PP,
  IV, EV, nature, chromatique), dresseur, boîtes (déplacer, copier, échanger, supprimer, ajouter),
  Pokédex. Annuler/rétablir, résumé avant → après, mode « légalité », contrôle après écriture.
  L'édition du **sac** reste désactivée tant que les offsets des poches n'ont pas été validés sur une
  vraie save.
- **Copies automatiques de la save** : `backup_<jeu>_<n>.sav` (ou `.dsv`) dans le stockage de l'app,
  faites dès l'ajout de la save, à chaque changement détecté et avant chaque écriture. L'écran
  **Historique** permet de restaurer ou d'exporter n'importe quelle copie, par exemple pour réparer une
  save endommagée (les copies aux checksums valides sont marquées ✓).
- **Mise à jour automatique** depuis les Releases GitHub (au plus une vérification toutes les 6 h).

![Ce que fait l'app de la ROM et de la save](docs/images/rom-et-save.png)

La ROM n'est jamais copiée ni stockée : elle est lue par accès aléatoire (`ParcelFileDescriptor` +
`FileChannel`). Seules les données extraites (JSON) et une planche d'icônes (PNG) sont conservées.

## Architecture

![Modules app, core et games/platinum](docs/images/architecture.png)

| Module | Contenu |
| --- | --- |
| `core` | Kotlin/JVM pur : lecture NDS (en-tête, FNT/FAT, overlays, BLZ), NARC, ROM GBA, textes gen 3 et 4, chiffrement des Pokémon, PID, stats, analyse d'équipe, conseils, éditeur (annuler/rétablir, légalité), interface `GameProfile`, modèle commun. |
| `games/platinum` | Profils `PlatinumProfile` et `RenegadePlatinumProfile` : extraction ROM, lecture/écriture de la save Platine (CRC-16-CCITT). |
| `games/odyssey` | Profil `OdysseyProfile` : tables de la ROM suivies depuis les pointeurs du code de Rouge Feu, lecture/écriture de la save (secteurs de 4 Ko, Pokémon non chiffrés). |
| `app` | Application Android (Compose, MVVM, coroutines/Flow, SAF, mise à jour). |

L'UI ne dépend que du modèle commun (`core/model`). **Ajouter un jeu = ajouter un module** qui
implémente `GameProfile` et le déclare dans
`META-INF/services/io.github.rycrem.poketeam.core.game.GameProfile`, puis l'ajouter aux dépendances
de `app`. L'écriture de save est une capacité optionnelle (`SaveWriter`) : l'éditeur n'apparaît que
pour les jeux qui la fournissent.

Aucune donnée de jeu n'est codée en dur : tout vient de la ROM. Les offsets de l'ARM9 (table des CT,
en-têtes de cartes, palettes d'icônes) sont retrouvés par signature ; les valeurs connues ne servent
que de défaut et de vérification.

## Build

```bash
./gradlew lint test assembleDebug
```

JDK 17 et le SDK Android (compileSdk 36) sont nécessaires. La CI (`.github/workflows/ci.yml`) lance
cette commande à chaque push et pull request et publie l'APK de debug comme artifact.

### Tests d'intégration (ROM et save réelles)

Ils sont ignorés si `POKE_ROM` n'est pas définie, donc ils ne tournent qu'en local :

```bash
POKE_ROM=/chemin/renegade.nds POKE_SAV=/chemin/renegade.sav ./gradlew :games:platinum:test
```

Pour Odyssey :

```bash
ODYSSEY_ROM=/chemin/odyssey.gba ODYSSEY_SAV=/chemin/odyssey.sav ./gradlew :games:odyssey:test
```

Pour Platine, ils vérifient : type 9 = FAIRY, talents de Bulbasaur, première équipe de Roark, stats recalculées
= stats stockées (±1), checksums des blocs, réécriture identique octet pour octet, et modifications
relues correctement.

## Publier une version

1. Créez un tag : `git tag v1.2.0 && git push origin v1.2.0` (ou lancez le workflow **Release** à la
   main avec la version).
2. Le workflow `release.yml` lance les tests, construit l'APK signé (`versionName` = tag sans « v »,
   `versionCode` = numéro d'exécution du workflow, toujours croissant), calcule son SHA-256 et crée la
   Release avec `app-<version>.apk`, `app-<version>.apk.sha256` et des notes générées depuis les commits.

Le dépôt doit être **public** : l'app interroge l'API GitHub sans jeton
(`GITHUB_OWNER` / `GITHUB_REPO` dans `gradle.properties`).

### Signature (à faire une seule fois)

Toutes les versions doivent être signées avec **la même clé**, sinon Android refuse d'installer la mise
à jour par-dessus l'app existante.

1. Générez le keystore (gardez-le hors du dépôt : `*.jks` est ignoré par git) :

   ```bash
   keytool -genkeypair -v -keystore poketeam-release.jks -alias poketeam -keyalg RSA -keysize 4096 -validity 36500
   ```

2. Encodez-le en base64 :

   ```bash
   base64 -w0 poketeam-release.jks > keystore.b64     # Linux
   base64 -i poketeam-release.jks -o keystore.b64     # macOS
   # Windows (PowerShell) :
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("poketeam-release.jks")) | Set-Content keystore.b64
   ```

3. Dans GitHub : **Settings → Secrets and variables → Actions → New repository secret**, ajoutez :
   - `KEYSTORE_BASE64` : le contenu de `keystore.b64`
   - `KEYSTORE_PASSWORD` : le mot de passe du keystore
   - `KEY_ALIAS` : `poketeam` (l'alias choisi)
   - `KEY_PASSWORD` : le mot de passe de la clé

> ⚠️ **Ne perdez jamais ce keystore ni ses mots de passe.** Sans eux, il est impossible de publier une
> mise à jour installable par-dessus l'app : il faudrait désinstaller l'app (et perdre ses données).
> Gardez-en une copie chiffrée hors de votre ordinateur.

## Images du README

Les images de `docs/images/` sont générées par `docs/images/source/` (HTML rendu par Playwright) :

```bash
cd docs/images/source && python3 gen.py && node shot.js
```

## Fichiers exclus

Le `.gitignore` exclut `*.nds`, `*.gba`, `*.sav`, `*.srm`, `*.dsv`, `*.ml*`, `*.jks` et `keystore.properties` : aucune
ROM, save ou clé ne doit être ajoutée au dépôt.
