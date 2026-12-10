# Regles R8 du build de release. Inventaire de l'audit P3-9 : aucune regle
# propre n'est necessaire, et ce fichier sert a le prouver plutot qu'a le
# deviner.
#
# - Aucun nom de methode ou de champ n'est recherche par reflexion dans le
#   code (pas de Gson/Jackson, le JSON passe par org.json, API du framework) ;
# - Aucun nom de ressource dynamique (pas de getIdentifier) ;
# - Les quatre composants (MainActivity, LauncherApplication,
#   LauncherNotificationListener, FileProvider) sont gardes par les regles
#   generees depuis le manifeste (aapt R8 rules) ;
# - OkHttp et Compose livrent leurs propres regles via leurs AAR ;
# - La base est proguard-android-optimize.txt, choisie dans build.gradle.kts.
#
# Si un crash de release montre une classe disparue, ajouter ici la regle
# -keep la plus petite possible et expliquer POURQUOI en commentaire.
