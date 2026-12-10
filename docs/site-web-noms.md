# Liste des noms pour le site web (CER-10)

Chaque nuit à 3 h (heure d'Haïti), la plateforme envoie au site web public la liste des noms de compagnie
qui ne sont plus disponibles (D-28). Le site fait la recherche lui-même : la plateforme n'est jamais
exposée à Internet, elle ne fait qu'émettre. Un agent habilité peut aussi lancer l'envoi à la main et
télécharger la liste depuis l'écran « Site web » du module Certificats.

## Réglages (variables d'environnement de la plateforme)

| Variable | Rôle | Défaut |
| --- | --- | --- |
| `ARCA_SITE_URL` | Adresse HTTPS du site qui reçoit la liste. Vide : la liste est préparée et tracée, mais pas envoyée | vide |
| `ARCA_SITE_JETON` | Secret partagé avec le site (au moins 32 caractères aléatoires) | vide |
| `ARCA_SITE_PLANIFICATION` | Heure de l'envoi (cron Spring, heure d'Haïti) ; `-` le désactive | `0 0 3 * * *` |

## Ce que le site reçoit

`PUT {ARCA_SITE_URL}`, corps JSON (UTF-8), avec les en-têtes :

- `Authorization: Bearer {jeton}` ;
- `X-Arca-Signature: sha256={HMAC-SHA256 du corps avec le jeton, en hexadécimal}` ;
- `X-Arca-Empreinte: {SHA-256 du corps, en hexadécimal}`.

Le site doit vérifier la signature (comparaison en temps constant) avant de remplacer sa liste, et
répondre `2xx`. Toute autre réponse, ou aucune réponse en 60 s, compte comme un échec : il est inscrit dans
l'historique, au journal d'audit, et signalé aux agents qui gèrent le registre. Le site garde alors la liste
de la veille.

```json
{
  "versionFormat": 1,
  "genereLe": "2026-12-10T08:00:00Z",
  "seuilSimilarite": 0.5,
  "nombre": 1,
  "noms": [
    { "nom": "Assurances Atlantique d'Haïti S.A.", "sigle": "AAH",
      "nomNormalise": "ASSURANCES ATLANTIQUE D HAITI", "type": "Compagnie d'assurance", "statut": "AGREEE" }
  ]
}
```

`statut` vaut `AGREEE`, `SUSPENDUE` ou `RETIREE` : un nom retiré reste bloqué (D-26). Les fiches annulées
(saisies par erreur) ne sont pas envoyées. La liste ne contient ni adresse, ni identifiant légal, ni
représentant.

## Recherche à faire sur le site (mêmes règles que la plateforme)

1. **Normaliser** le nom saisi (D-27) :
   - retirer les accents (décomposition Unicode NFD puis suppression des signes diacritiques) ;
   - mettre en majuscules ; remplacer `&` par ` ET ` ; supprimer les points (`S.A.` → `SA`) ;
   - remplacer tout ce qui n'est ni lettre A–Z ni chiffre par une espace, puis réduire les espaces ;
   - retirer les formes juridiques, mot à mot : `SOCIETE ANONYME D ASSURANCES`, `SOCIETE ANONYME`,
     `SOCIETE A RESPONSABILITE LIMITEE`, `SOCIETE EN NOM COLLECTIF`, `SOCIETE PAR ACTIONS SIMPLIFIEE`,
     `SOCIETE ANONYME MIXTE`, `SOCIETE D ECONOMIE MIXTE`, `ET CIE`, `ET COMPAGNIE`, `SA`, `SAM`, `SAS`,
     `SARL`, `SEM`, `SNC`, `SCS`, `INC`, `LTD`, `LTEE`, `LLC`, `CORP`, `CIE` ;
   - un nom fait seulement de formes juridiques garde ses mots.
2. **Indisponible** si un `nomNormalise` de la liste est identique.
3. **À vérifier** sinon, si la ressemblance avec un `nomNormalise` atteint `seuilSimilarite`. La ressemblance
   est l'indice de Jaccard des trigrammes (même définition que `pg_trgm`) : chaque mot est entouré de deux
   espaces devant et d'une derrière (`"  MOT "`), on en prend toutes les suites de 3 caractères, puis
   ressemblance = trigrammes communs ÷ trigrammes distincts des deux noms.
4. **Disponible** sinon. Le site invite à déposer la demande auprès de l'ARCA : seule l'ARCA confirme.

La référence est le code de la plateforme : `NormalisationNom` et `Similarite`
(`backend/src/main/java/ht/arca/plateforme/agrement/service/`). Si une règle change, `versionFormat` augmente.
