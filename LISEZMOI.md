# Nissan Média — lecteur audio et vidéo Android (usage personnel)

## Installation
1. Décompresser `NissanMedia.zip`.
2. Android Studio → **File → Open** → choisir le dossier `LecteurAudio`.
3. Laisser la synchronisation Gradle se terminer (la première fois, 5 à 10 min).
   Si Android Studio propose de créer le « Gradle wrapper », accepter.
4. Brancher le téléphone (mode développeur + débogage USB) → **Run ▶**.
5. Pour l'écran de la voiture / l'AI Box : **Build → Build APK(s)**, puis copier
   `app/build/outputs/apk/debug/app-debug.apk` sur une clé USB et l'installer.

Au premier lancement, accepter l'accès à la musique, aux vidéos et aux notifications.

Si Gradle ne trouve pas `org.jellyfin.media3:media3-ffmpeg-decoder:1.5.0+1`,
chercher la version qui correspond à media3 1.5.0 sur https://central.sonatype.com.

## Navigation
Barre du bas : **MUSIQUE · VIDÉOS · LISTES**, avec le mini-lecteur au-dessus.

| Écran | Fonctions |
|---|---|
| Musique | Titres (recherche), Artistes, Dossiers. Menu ⋮ : lire ensuite, ajouter à la file, ajouter à une liste |
| Vidéos | Grille de miniatures avec durée et résolution (720p, 1080p, 4K), filtre par dossier, menu ⋮ pour ajouter à une liste |
| Listes | Listes **audio** et **vidéo** : créer, renommer, supprimer, réordonner (▲▼), retirer, lire, lecture aléatoire |
| Lecture en cours | Pochette + **visualiseur de spectre**, codec et qualité, gros boutons, **file d'attente modifiable** (sauter, déplacer, retirer, enregistrer en liste) |
| Égaliseur | 10 bandes, 10 préréglages, préampli, basses, aigus, courbe de réponse |

## Lecteur vidéo
- Plein écran, rotation libre, écran maintenu allumé.
- **Reprise automatique** là où la vidéo s'était arrêtée.
- Choix des pistes audio et **sous-titres intégrés** (bouton des commandes).
- Bouton de cadrage : ADAPTER / REMPLIR / ÉTIRER.
- Avance / recul de 10 s, vidéo suivante / précédente dans la liste.
- La musique se met en pause automatiquement pendant une vidéo.
- Peut ouvrir une vidéo depuis un gestionnaire de fichiers (« Ouvrir avec Nissan Média »).

### Formats vidéo
| | Pris en charge |
|---|---|
| Conteneurs | MP4, M4V, MKV, WebM, AVI, MOV, TS/M2TS, 3GP, FLV, MPEG-PS, OGG |
| Codecs vidéo | H.264, H.265/HEVC, VP8, VP9, MPEG-4 (DivX/Xvid), H.263 ; AV1 si l'appareil le décode |
| Codecs audio | AAC, MP3, Opus, Vorbis, FLAC, PCM + AC3, E-AC3, DTS, TrueHD (via FFmpeg) |
| Sous-titres intégrés | SRT, ASS/SSA, WebVTT, PGS, DVB |

**Limites :** le décodage vidéo utilise les décodeurs matériels de l'appareil. Les vieux formats
WMV/ASF et RMVB ne sont pas lus ; un message s'affiche et la vidéo suivante démarre. Pour ces
formats, le projet NISSAN VIDEO (basé sur VLC) reste la bonne solution.

## Moteur audio
- Décodage : formats natifs (MP3, AAC, FLAC, Opus, Vorbis, WAV) + FFmpeg (ALAC, APE, WMA, AC3, DTS…).
- Égaliseur logiciel maison (filtres biquad), calcul en 64 bits, sortie en flottant 32 bits,
  limiteur doux anti-saturation.
- Visualiseur : FFT de 2048 points sur le son après égaliseur — **aucune permission micro**.
- Limite : les fichiers 24 bits sont ramenés en 16 bits avant l'égaliseur (fonctionnement de Media3).

## Normalisation du volume (sonie)
Même niveau sonore perçu pour tous les titres, sans réglage manuel. Paramètres : icône ⚙ en haut
de l'écran d'accueil ; interrupteur rapide aussi dans l'égaliseur (y compris depuis le lecteur vidéo).

| Élément | Détail |
|---|---|
| Mesure | ITU-R BS.1770-4 : pondération K, blocs de 400 ms, seuils −70 LUFS et −10 LU |
| Cible | −14 LUFS par défaut, réglable de −23 à −8 LUFS |
| Modes | Par chanson / par album (gating sur l'ensemble des blocs de l'album) |
| Tags | ReplayGain (MP3, FLAC, Ogg, M4A) et R128 (Opus) utilisés s'ils existent |
| Analyse | Automatique, hors connexion, juste avant l'écoute ; analyse de toute la bibliothèque à la demande |
| Cache | Base SQLite privée (~1,5 Ko par titre) ; ré-analyse si le fichier change |
| Saturation | Limiteur True Peak à anticipation (1,8 ms), plafond −1 dBTP |
| Dynamique | « Préserver la dynamique » : un titre doux n'est remonté que tant que ses crêtes restent sous le plafond |
| Fichiers | Jamais modifiés : le gain est appliqué pendant la lecture |

Tests automatiques (exécutés à chaque compilation, résumé dans l'onglet *Actions* de GitHub) :
conformité EBU Tech 3341, True Peak, tags, calcul du gain, saturation, transparence, vitesse, mémoire.

Limite : l'analyse décode avec les décodeurs du téléphone (MediaCodec). Les formats que seul FFmpeg
sait lire (APE, WMA, AC3/DTS de certaines vidéos) sont joués au volume d'origine, sauf s'ils ont des tags ReplayGain.

## Personnalisation
Couleurs dans `ui/Theme.kt` (objet `Palette`). Listes de lecture enregistrées dans la mémoire
privée de l'application (`listes_de_lecture.json`).
