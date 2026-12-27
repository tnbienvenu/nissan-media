package com.exemple.lecteuraudio

/** Une version publiée de l'application. */
data class ReleaseNote(val version: String, val date: String, val notes: List<String>)

/**
 * Historique des versions, de la plus récente à la plus ancienne.
 * À compléter à chaque nouvelle version.
 */
object ReleaseNotes {
    /** Numéro réservé à la version en cours : remplacé par le numéro réel de la compilation. */
    private const val CURRENT = "*"

    val all get() = raw.map { if (it.version == CURRENT) it.copy(version = BuildConfig.VERSION_NAME) else it }

    private val raw = listOf(
        ReleaseNote(
            CURRENT, "27/12/2026", listOf(
                "Recherche dans les onglets Dossiers et Listes de lecture (nom de la liste ou titre contenu).",
                "Reprise de la musique après un appel ou toute coupure : l'appli surveille la fin de l'interruption et relance la lecture toute seule.",
                "Matinale RFI (Paramètres) : à la connexion Bluetooth de l'autoradio le matin, lecture du dernier journal parlé de RFI Afrique puis de RFI Monde (durée maximale réglable), puis lancement de la musique.",
                "Marche arrière : le volume baisse de 12 dB puis remonte progressivement (audio et vidéo). Bouton de simulation et journal de diagnostic dans Paramètres pour identifier le signal du boîtier.",
                "Reprise automatique de la lecture (audio et vidéo) à la fin d'un appel téléphonique (Paramètres → Lecture).",
                "Rescannage automatique (Paramètres → Bibliothèque) : au démarrage et à la connexion d'une clé USB ou d'une carte SD.",
                "Onglet Dossiers : menu ⋮ avec Sélectionner (lire, ajouter à la file ou à une liste), Rescanner, Ajouter à l'accueil (raccourci du lanceur) et Options de la liste (tri des dossiers).",
                "Double appui sur Précédent ou Suivant (lecteurs audio et vidéo) : passe au dossier ou à la liste de lecture précédent / suivant.",
                "Au démarrage : le dernier lecteur utilisé (audio ou vidéo) s'ouvre, chargé du dernier fichier, en pause, à sa position.",
                "Police Inter embarquée : textes plus nets et plus réguliers sur tout l'écran.",
                "Lecteur audio : un appui sur l'analyseur de spectre ouvre l'égaliseur.",
                "Nouveau lecteur paysage « bleu nuit » (skin par défaut, mode jour et nuit) : file d'attente à gauche, pochette et spectre au centre, commandes agrandies à droite, boutons PAROLES et VIDÉO.",
                "Bandeau du bas : heure, date, vitesse du véhicule (GPS du boîtier : bleu jusqu'à 60 km/h, orange de 61 à 100, rouge au-delà) et « À venir » avec la pochette du titre suivant.",
                "Textes du lecteur et de la file d'attente réduits ; la vitesse demande l'autorisation de localisation une seule fois, rien n'est enregistré.",
                "Au démarrage : écran lecteur avec la dernière piste chargée, en pause, à sa position.",
                "Depuis un dossier : le titre choisi, la suite du dossier, puis les dossiers suivants.",
                "Barre de gauche : icônes seules, pastel style verre liquide, centrées ; Listes devient le premier onglet (musique et vidéos) ; Paramètres et À propos remplacent « Plus ».",
                "Lecteur vidéo : bouton RÉPÉTER (dossier en boucle, ou une seule vidéo), égaliseur, panneau de réglages du son et normalisation retirés (son d'origine).",
            )
        ),
        ReleaseNote(
            "1.30", "04/12/2026", listOf(
                "Skin Disque vinyle : textes et boutons du lecteur réduits ; platine rétrécie pour ne plus empiéter sur les commandes.",
                "Blue Silver Glass : fond et panneaux jour assombris, boutons de lecture et titre du morceau plus petits, menu de gauche mieux ajusté.",
                "Nouveau skin « Disque vinyle » (Paramètres → Affichage → Thème), en paysage : la file d'attente de l'application reste à gauche, platine au milieu (la pochette tourne comme étiquette du disque), infos et commandes à droite, boutons Paroles et File d'attente.",
                "Options conservées : égaliseur, visualiseur, tempo, favori, choix de pochette, menu du titre.",
                "PROTOTYPE « Blue Silver Glass » (appliqué à tous, ancien choix de thème réinitialisé) : écran lecteur en paysage redessiné, jour et nuit : navigation à gauche, lecteur au centre, file d'attente à droite, heure et visualiseur en bas.",
                "Les couleurs de cet écran ne dépendent plus de la pochette ; les autres écrans seront harmonisés après validation.",
                "Les thèmes Verre sombre et Flat design restent disponibles (Paramètres → Affichage → Thème).",
            )
        ),
        ReleaseNote(
            "1.24", "01/12/2026", listOf(
                "Nouveau thème optionnel « Flat design » (Paramètres → Affichage → Thème), d'après le pack de maquettes autoradio.",
                "Flat design jour (aplats bleu clair, texte bleu nuit), nuit (bleu nuit, texte clair, sans halos) ou Auto (nuit de 19 h à 7 h).",
                "Flat design en paysage : titre de section en haut, menu latéral avec libellés (Musique, Vidéos, Listes, Égaliseur, Paramètres), onglets en segments.",
            )
        ),
        ReleaseNote(
            "1.23", "01/12/2026", listOf(
                "Écran de lecture en paysage : file d'attente à gauche, lecteur au milieu, pochette à droite.",
                "Titre du morceau sur deux lignes si besoin ; en-tête de la file d'attente sur une seule ligne.",
                "Titres réduits à un numéro (« 1 », « 2 ») remplacés par le nom du fichier.",
            )
        ),
        ReleaseNote(
            "1.22", "01/12/2026", listOf(
                "Autoradio (paysage) : onglets Musique, Vidéos, Listes, Recherche, Égaliseur et Plus en colonne à gauche ; plus de titre en haut, deux fois plus de titres visibles.",
                "Mini-lecteur pleine largeur avec précédent, lecture et suivant ; il n'est plus recouvert par la barre d'onglets.",
                "Écran de lecture en paysage : grande pochette à gauche des commandes, file d'attente réduite à 38 % de la largeur.",
                "Barre de progression fine à petit curseur rond (toucher ou glisser pour avancer).",
                "Fichiers sans tags : titre et artiste déduits du nom de fichier (« 13 Tu es puissant - Deborah Lukalu » → « Tu es puissant », Deborah Lukalu).",
            )
        ),
        ReleaseNote(
            "1.20", "30/11/2026", listOf(
                "Écran de lecture bleu pastel : le haut prend une teinte pastel de la couleur de la pochette, puis se fond dans le bleu ; tout bleu pastel sans pochette.",
                "Texte foncé, commandes et file d'attente (paysage) sur verre blanc translucide (style iOS 27), pochette floutée en transparence.",
                "Barre de progression, cœur et bouton Lecture à la couleur de la pochette.",
                "Disposition Samsung Music : file d'attente, favori, ajouter à une liste ; aléatoire · précédent · lecture · suivant · répéter ; paysage avec file à gauche.",
            )
        ),
        ReleaseNote(
            "1.17", "30/11/2026", listOf(
                "Effet verre liquide inspiré d'iOS 27 : pochette du titre en cours floutée en fond d'écran, panneaux translucides avec reflet sur le bord.",
                "Barre d'onglets flottante en verre, mini-lecteur, bouton Lecture, file d'attente (paysage) et panneaux de l'égaliseur en verre.",
                "Paramètres → Affichage : effet verre activable et curseur Transparence, d'« Ultra clair » à « Teinté » (comme dans iOS 27).",
            )
        ),
        ReleaseNote(
            "1.16", "30/11/2026", listOf(
                "Égaliseur style Poweramp : barres lumineuses dont la couleur suit le réglage (vert à 0 dB, jaune puis rouge en hausse, cyan puis bleu en baisse) ; double appui sur une barre = retour à 0.",
                "Courbe de réponse colorée de la même façon.",
            )
        ),
        ReleaseNote(
            "1.15", "30/11/2026", listOf(
                "Écran Son dans le lecteur vidéo : onglets sur une seule ligne, libellés des boutons rotatifs lisibles (ils s'affichaient en noir), fond opaque.",
                "Égaliseur : fréquences et valeurs des bandes sur une ligne (« +12 », « +6,5 »), plus de chevauchement.",
                "Boutons − et + du tempo aux couleurs de l'application.",
            )
        ),
        ReleaseNote(
            "1.14", "30/11/2026", listOf(
                "Nouvel affichage inspiré de Muzio et Samsung Music.",
                "Écran de lecture : grande pochette arrondie, fond teinté aux couleurs de la pochette, cœur Favoris, temps restant, gros bouton Lecture rond.",
                "Écran de la voiture (paysage) : file d'attente avec pochettes à gauche, lecteur à droite.",
                "Bibliothèque : onglets Chansons, Artistes, Dossiers, Genres ; nombre de chansons et tri (titre, artiste, date ajoutée, durée) ; badge PAROLES ; bouton rond « tout en aléatoire » ; recherche par la loupe.",
                "Mini-lecteur arrondi avec barre d'avancement et accès à la file d'attente.",
                "Listes automatiques illustrées : Les plus joués, Derniers ajoutés, Joués récemment, Favoris.",
            )
        ),
        ReleaseNote(
            "1.13", "30/11/2026", listOf(
                "Son : nouvel écran à trois onglets (Égaliseur, Tonalité, Réverbération) avec boutons rotatifs.",
                "Égaliseur : préampli en curseur vertical à côté des 10 bandes ; basses et aigus en boutons rotatifs.",
                "Tonalité : balance, largeur stéréo, mode mono, tempo (0,5× à 2×, hauteur conservée), volume du lecteur.",
                "Réverbération : 6 préréglages (Petite pièce, Salle, Grande salle, Cathédrale, Plaque, Voiture) et réglages fins.",
                "Lecteur : menu ⋮ du titre (ajouter à une liste, infos/tags, paroles, titres de l'artiste, de l'album, du dossier, supprimer).",
                "Paroles : lues dans le fichier ou un .lrc du même nom, ou importées ; défilement synchronisé, appui sur une ligne pour s'y rendre.",
                "Bibliothèque : doublons masqués (réglable dans Paramètres) ; mode Sélection par appui long (lire, file d'attente, ajouter à une liste).",
                "Listes de lecture : affichage en grille avec pochettes, pochette personnalisable, « Effacer les doublons », mode Sélection.",
            )
        ),
        ReleaseNote(
            "1.11", "30/11/2026", listOf(
                "Nouvelle icône : cercle bleu et triangle de lecture blanc.",
            )
        ),
        ReleaseNote(
            "1.10", "30/11/2026", listOf(
                "Touches suivant / précédent du volant : reconnues sous toutes leurs formes (touches média, de saut, " +
                    "d'avance rapide, commandes d'autoradio), application ouverte, en arrière-plan ou pendant une vidéo.",
                "Paramètres : journal des commandes du volant reçues, pour diagnostiquer un boîtier.",
                "Aigus : réglage recentré sur 5 kHz (au lieu de 10 kHz), nettement plus audible.",
                "Anti-saturation de l'égaliseur plus juste : relever les aigus ne baisse plus tout le volume.",
                "Lecteur vidéo : la luminosité assombrit aussi l'image quand l'appareil ignore le réglage d'écran (AI Box) ; " +
                    "le volume passe par le lecteur quand le volume système est bloqué.",
            )
        ),
        ReleaseNote(
            "1.9", "29/11/2026", listOf(
                "Pochette affichée en grand sur l'écran de lecture (le visualiseur s'active avec son bouton).",
                "Recherche de pochette complète : image intégrée au fichier, miniature Android, puis image du dossier (cover.jpg, folder.jpg…).",
                "Nouveau bouton Pochette : choisir une image de la galerie pour un titre, un album ou un dossier.",
                "Pochette personnalisée aussi sur la notification et l'écran de verrouillage.",
            )
        ),
        ReleaseNote(
            "1.8", "29/11/2026", listOf(
                "Listes de lecture : bouton Ajouter, avec recherche et sélection multiple (tout sélectionner).",
                "Listes de lecture : tri par titre, artiste, album, durée ou dossier ; inverser, mélanger.",
                "Listes de lecture : mode Modifier (monter, descendre, retirer), « placer en tête », vider la liste.",
                "Une nouvelle liste ouvre directement le choix des titres ; menu ⋮ sur chaque liste (renommer, supprimer).",
            )
        ),
        ReleaseNote(
            "1.7", "29/11/2026", listOf(
                "Nouveau menu ⋮ en haut de l'écran d'accueil : Paramètres et À propos.",
                "Écran À propos : numéro de version, date de compilation et notes de version.",
                "Numéro de version attribué automatiquement à chaque compilation.",
            )
        ),
        ReleaseNote(
            "1.6", "29/11/2026", listOf(
                "Signature fixe : chaque nouvelle version s'installe par-dessus la précédente, " +
                    "sans perdre les listes de lecture ni les réglages.",
            )
        ),
        ReleaseNote(
            "1.5", "29/11/2026", listOf(
                "Normalisation automatique du volume selon la norme ITU-R BS.1770 : " +
                    "même niveau sonore perçu pour tous les titres.",
                "Niveau cible réglable (−14 LUFS par défaut), modes par chanson et par album.",
                "Prise en charge des tags ReplayGain et R128 ; analyse automatique des autres fichiers, hors connexion.",
                "Mesures conservées en cache ; fichiers d'origine jamais modifiés.",
                "Limiteur True Peak à −1 dBTP contre la saturation ; dynamique préservée.",
                "Nouvel écran Paramètres ; état de la normalisation affiché pendant la lecture.",
            )
        ),
        ReleaseNote(
            "1.4", "29/11/2026", listOf(
                "Lecteur vidéo : égaliseur et liste de lecture en panneau latéral, sans quitter la vidéo.",
                "Lecteur vidéo : luminosité (glisser à gauche) et volume (glisser à droite).",
                "Son en haute résolution, jusqu'au 24 bits, pour la musique et les vidéos.",
                "Anti-saturation automatique de l'égaliseur.",
            )
        ),
        ReleaseNote(
            "1.3", "29/11/2026", listOf(
                "Suppression de l'onglet Albums, qui faisait planter le lecteur.",
            )
        ),
        ReleaseNote(
            "1.2", "27/11/2026", listOf(
                "Lecteur vidéo plein écran (MP4, MKV, AVI, MOV…), sous-titres, reprise de lecture.",
                "Listes de lecture audio et vidéo.",
                "Visualiseur de spectre et file d'attente modifiable.",
            )
        ),
        ReleaseNote(
            "1.0", "27/11/2026", listOf(
                "Première version : bibliothèque musicale, lecteur, égaliseur 10 bandes, décodage FFmpeg.",
            )
        ),
    )
}
