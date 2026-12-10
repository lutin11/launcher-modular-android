# Avancement — paramètres de l'accueil

- 2026-12-10 : demande utilisateur regroupant les permissions, la météo et
  l'interrupteur de lanceur par défaut.
- Décision : l'anti-rebond météo est de 500 ms pour éviter une requête par
  caractère tout en restant perçu comme immédiat.
- Décision : un interrupteur ne peut pas retirer un rôle Android ; le
  désactiver ouvre donc les réglages d'accueil.
- 2026-12-10 : permissions rendues réactives au retour d'activité ; après un
  refus définitif le bouton devient « Réglages » et ouvre la fiche de
  l'application.
- 2026-12-10 : la météo est enregistrée 500 ms après la dernière frappe et
  le bouton « Enregistrer la météo » a disparu ; un lien vers la page des
  clés OpenWeatherMap apparaît tant que la clé est vide.
- 2026-12-10 : le lanceur par défaut est un interrupteur ; l'activer demande
  le rôle, le désactiver ouvre les réglages d'accueil Android.
