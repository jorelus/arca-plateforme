# Guide de développement

## Architecture

Une seule application Spring Boot, une seule base PostgreSQL, une interface React
(dossier de conception, section 8).

- Un paquetage Java par module sous `ht.arca.plateforme` : `socle`, puis `agrement`, `stock`,
  `vehicules`, `patrimoine`, `rh`, `evaluation`, `archives`. Le paquetage `commun` ne contient que de la
  technique (configuration, erreurs).
- Dans chaque module : `api` (contrôleurs REST), `service` (règles métier, transactions),
  `domaine` (entités JPA), `depot` (accès aux données).
- `ArchitectureTest` (ArchUnit) vérifie que le socle ne dépend d'aucun module métier,
  qu'il n'y a pas de cycle entre modules et que les couches sont respectées.

## Base de données

- Un schéma PostgreSQL par module (`socle`, `agrement`, ...).
- Migrations Flyway dans `backend/src/main/resources/db/migration/<module>/`.
- Un seul historique Flyway pour tous les modules, donc des numéros de version réservés
  par module : `V1_xx` socle, `V2_xx` agrement, `V3_xx` stock, `V4_xx` vehicules,
  `V5_xx` patrimoine, `V6_xx` rh, `V7_xx` archives, `V8_xx` evaluation.
- Une migration publiée ne se modifie jamais : on en ajoute une nouvelle.
- Dates en `timestamptz`, stockées en UTC et affichées à l'heure d'Haïti (ENF-07).
- Le jour courant se lit avec `LocalDate.now(horloge)` : l'horloge de l'application est à l'heure d'Haïti,
  alors que le serveur est en UTC. Jamais `LocalDate.now()` seul.
- Nommage en français, en snake_case.

## Configuration

Variables d'environnement lues par le backend :

| Variable | Rôle | Défaut |
|---|---|---|
| `ARCA_DB_URL` | Base PostgreSQL | `jdbc:postgresql://localhost:5432/arca` |
| `ARCA_DB_USER` / `ARCA_DB_PASSWORD` | Compte de la base | `arca` / `arca` |
| `ARCA_PORT` | Port HTTP | `8080` |
| `ARCA_CLE_CHIFFREMENT` | Clé AES-256 (Base64, 32 octets) des secrets de double authentification. **Obligatoire.** `openssl rand -base64 32` | aucun (profil `dev` : clé de développement) |
| `ARCA_ADMIN_IDENTIFIANT` | Identifiant du premier administrateur | `admin` |
| `ARCA_ADMIN_MOT_DE_PASSE_INITIAL` | Mot de passe provisoire du premier administrateur, utilisé seulement si la base n'a aucun compte | aucun (profil `dev` : `Admin-provisoire-2026`) |
| `ARCA_SYSADEC_URL` | Adresse de l'API REST de SYSADEC (réplique locale) ; vide = bouchon de démonstration | vide |
| `ARCA_SYSADEC_UTILISATEUR` / `ARCA_SYSADEC_MOT_DE_PASSE` | Courriel et mot de passe du compte de service SYSADEC (connexion `POST /auth/login`, jeton JWT). Rôle `VERIFICATEUR_UCSA` ou `ADMINISTRATEUR` requis par SYSADEC ; le compte ne doit pas être soumis au code par courriel | vide |
| `ARCA_SYSADEC_PLANIFICATION` | Heure de l'import de la nuit (cron Spring, heure d'Haïti) ; `-` le désactive | `0 30 2 * * *` |
| `ARCA_SITE_URL` | Adresse du site web qui reçoit la liste des noms chaque nuit (CER-10) ; vide : liste préparée, pas envoyée | vide |
| `ARCA_SITE_JETON` | Secret partagé avec le site (en-tête Bearer et signature HMAC-SHA256) | vide |
| `ARCA_SITE_PLANIFICATION` | Heure de l'envoi au site (cron Spring, heure d'Haïti) ; `-` le désactive | `0 0 3 * * *` |
| `ARCA_VEHICULES_ALERTE_PLANIFICATION` | Heure des rappels d'échéances des véhicules (cron Spring, heure d'Haïti) ; `-` les désactive | `0 0 9 * * *` |
| `ARCA_PATRIMOINE_ALERTE_PLANIFICATION` | Heure des alertes de garanties et de licences (même format) ; `-` les désactive | `0 0 9 * * *` |
| `ARCA_RH_AVIS_PLANIFICATION` | Heure des avis RH du matin (même format) ; `-` les désactive | `0 0 9 * * *` |
| `ARCA_FICHIERS_REPERTOIRE` | Volume des pièces jointes (dossiers RH), hors base | `./donnees/fichiers` |
| `ARCA_EVALUATION_SEUIL_NEGATIF` | Note moyenne (sur 5) sous laquelle un résultat d'évaluation est négatif (alerte après trois exercices de suite) | `2.5` |
| `ARCA_COOKIE_SECURE` | Cookie de session réservé à HTTPS | `true` (profil `dev` : `false`) |

Environnement de démonstration en ligne (Render, Vercel, Neon) : voir
[deploiement-demo.md](deploiement-demo.md).

En développement : `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`, puis
`npm run dev` dans `frontend/` (Vite relaie `/api` vers le port 8080). Se connecter avec
`admin` / `Admin-provisoire-2026` : la plateforme demande un nouveau mot de passe, puis
l'enregistrement d'une application d'authentification (code à 6 chiffres, D-18).

## Authentification (socle)

Connexion en étapes, chacune renvoyée par le serveur dans `etape` :

1. `POST /api/auth/connexion` : identifiant et mot de passe. 5 échecs consécutifs verrouillent
   le compte 15 minutes (`arca.securite.*`).
2. `TOTP_A_SAISIR` → `POST /api/auth/totp/verification` (rôle exigeant la double authentification
   et application déjà enregistrée). Un code déjà utilisé est refusé.
3. `MOT_DE_PASSE_A_CHANGER` → `POST /api/auth/mot-de-passe` (mot de passe provisoire, RG-03).
4. `TOTP_A_CONFIGURER` → `POST /api/auth/totp/configuration` (code QR) puis `/totp/activation`.

Une fois connecté, l'agent change son mot de passe depuis « Mon profil » par le même
`POST /api/auth/mot-de-passe` (`nouveau` seul) : le mot de passe actuel n'est pas redemandé
(choix d'Orelus du 28 déc. 2026, pour la phase de développement). **À revoir avant la mise en
production** : sur un poste laissé ouvert, un tiers pourrait changer le mot de passe, puis s'en
servir pour signer électroniquement (congés, évaluations).

**Appareil de confiance** (démo seulement, choix d'Orelus du 10 déc.) : à l'étape du code, la case
« Se souvenir de cet appareil » pose le cookie `ARCA_APPAREIL` (chiffré AES-GCM avec
`ARCA_CLE_CHIFFREMENT`, HttpOnly, SameSite=Strict, chemin `/api/auth`). Tant qu'il est valable, ce
navigateur n'a plus à saisir le code ; le mot de passe est toujours demandé, et la connexion est
inscrite au journal avec la mention « appareil de confiance ». Le jeton est lié au compte, à son
secret de double authentification et à son mot de passe : réinitialiser l'un ou l'autre le rend
caduc. Durée : `arca.securite.appareil-confiance`, `0s` par défaut (désactivé, production) et `7d`
dans le profil `demo`.

Tant qu'une étape reste, la session n'a accès à rien d'autre. Les droits gardés en session sont
recalculés toutes les 5 minutes et à chaque changement de jour : un intérim échu ou un compte
suspendu cesse d'agir sans attendre la déconnexion. Session de 30 minutes sans échange (D-40) ;
l'interface prévient 2 minutes avant.

Session dans le cookie `ARCA_SESSION` (HttpOnly, SameSite=Strict) ; jeton CSRF dans le cookie
`XSRF-TOKEN`, renvoyé par l'interface dans l'en-tête `X-XSRF-TOKEN`.

## Journal d'audit

`JournalAudit.enregistrer(...)` écrit dans la transaction de l'action (ENF-05). La table
`socle.journal_audit` est partitionnée par mois (partitions créées à l'avance par une tâche
planifiée) et un déclencheur refuse `UPDATE`, `DELETE` et `TRUNCATE` (RG-07). En production,
le compte applicatif n'a en plus que le droit `INSERT` sur cette table : voir
`outils/roles-production.sql`.

## Tests

```bash
cd backend && ./mvnw verify   # tests sur la base arca_test (profil test)
cd frontend && npm test       # Vitest + Testing Library
```

Les tests backend utilisent une vraie base PostgreSQL (`arca_test`), créée par
`docker compose` ou à la main. En intégration continue, GitHub Actions fournit un
conteneur PostgreSQL 16. Variables : `ARCA_TEST_DB_URL`, `ARCA_TEST_DB_USER`,
`ARCA_TEST_DB_PASSWORD`.

## Conventions

- Code, interface, messages et documentation en français.
- Recherche d'une personne (Orelus, 28 déc. 2026) : elle va au-dessus de la liste (`composants/RechercheAgent.tsx`),
  jamais à côté d'un champ de formulaire. Dans un formulaire, un seul champ suffit : `composants/ChoixListe.tsx`
  s'ouvre au clic et se réduit quand on tape (`vehicules/ChoixAgent.tsx` pour un agent).
- Commits courts et explicites ; une demande de fusion par sujet.
- Toute règle de gestion (RG-xx) a au moins un test automatisé.
- Droits rôle par rôle du module Certificats : `agrement/DroitsParRoleAgrementTest` (matrice
  `MatriceDroits` : pour chaque action, les rôles autorisés ; tous les autres doivent être refusés).

## Tester chaque rôle

- **Tests automatiques rôle par rôle** : chaque module a une matrice des droits (`MatriceDroits`)
  qui dit, action par action, quels rôles peuvent la faire. Le test la développe en un cas par
  couple (action, rôle), avec un agent neuf qui n'a que ce rôle : le rôle autorisé doit réussir
  (2xx), tous les autres doivent être refusés (403, ou 404 quand le cloisonnement cache l'objet).
  Socle et Stock : `stock/DroitsParRoleTest` ; RH : `rh/DroitsParRoleRhTest` ; Patrimoine :
  `patrimoine/DroitsParRolePatrimoineTest` ; Évaluation :
  `evaluation/DroitsParRoleEvaluationTest`. Un nouveau rôle ou une nouvelle action = une ligne
  de plus dans la matrice ; un rôle oublié fait échouer le test.
- **Essais à la main** : comptes `demo.*`, un par rôle, créés au démarrage avec le profil `demo`
  seulement (voir [deploiement-demo.md](deploiement-demo.md#5-comptes-de-démonstration-un-par-rôle)).
  En local : `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev,demo` avec
  `ARCA_DEMO_MOT_DE_PASSE` définie.

## Cloisonnement par direction (RG-05, annexe A.6)

Une permission ne vaut que sur la portée du rôle qui l'apporte. `CloisonnementService` donne,
pour l'utilisateur connecté et une permission, son `Perimetre` : toute l'ARCA, ou un ensemble
de directions (sous-directions comprises si l'attribution les inclut). Chaque module :

- filtre ses listes : `perimetre(permission)` puis `direction_id IN (...)` si `!touteLArca()` ;
- contrôle chaque objet lu ou modifié : `exigerAcces(permission, objet.getDirectionId())`,
  qui répond « introuvable » (404) hors périmètre, pour ne pas révéler l'existence de l'objet.

Exemple dans le socle : la liste des comptes (`CompteService.rechercher`) est filtrée par la
direction de rattachement des agents.

## Administration du socle

- Organigramme : `GET/POST /api/directions`, `PUT /api/directions/{id}`, `POST /api/directions/{id}/retrait`.
  Niveaux imposés : DG → direction ou unité (même rang) → service → section. Une unité est dirigée
  par un coordonnateur ; `TypeDirection.titreResponsable()` donne l'intitulé du responsable.
  Retrait refusé tant que des entités ou des comptes y sont rattachés.
  Conseil d'administration (D-55) : racine de l'arbre, au-dessus de la DG qui lui est rattachée.
  Ni créé, ni retiré, ni déplacé (`TypeDirection.estFixe()`, comme la DG). Ses membres n'ont pas
  de compte : aucun agent, aucun responsable, aucune portée de rôle sur lui
  (`TypeDirection.accueilleDesComptes()`, erreur `SANS_COMPTE`). Il n'entre dans aucun circuit de
  validation et n'a pas de données métier : un module qui liste des entités bénéficiaires l'exclut.
  Implantation : `departement` (les dix départements d'Haïti) et `localite`, facultatifs ; vides,
  l'entité suit celle de son rattachement (`Direction.departementEffectif()`). Prévu pour de futures
  directions régionales ; le cloisonnement reste celui de l'arbre.
- Organigramme de l'ARCA (D-56) : `GET /api/organigramme`, ouvert à tout agent connecté (aucune
  permission) : entités actives et, pour chacune, nom, fonction et version de la photo du responsable.
  La liste d'administration (`/api/directions`) reste réservée.
- Photos (D-56) : table `utilisateur_photo` (JPEG, PNG ou WebP, 1 Mo au plus, type vérifié sur les
  premiers octets). `GET /api/utilisateurs/{id}/photo` pour tout agent connecté ; l'agent pose ou
  retire la sienne (`POST`/`DELETE /api/profil/photo`), l'administrateur celle d'un agent de son
  périmètre (`/api/utilisateurs/{id}/photo`, `SOCLE_UTILISATEUR_GERER`). L'interface recadre et
  réduit l'image (400 px, JPEG) avant l'envoi ; l'adresse porte `?v=<photoVersion>`.
- Circuits de validation : quand une règle vise « le directeur », prendre le responsable de
  `OrganigrammeService.entiteDeRangDirection(directionId)`, qui renvoie la direction ou l'unité
  dont relève un service ou une section (le coordonnateur pour une unité).
- Comptes : `GET/POST /api/utilisateurs`, `GET/PUT /api/utilisateurs/{id}`, puis
  `/mot-de-passe-provisoire`, `/deverrouillage`, `/double-authentification/reinitialisation`, `/statut`.
  Le mot de passe provisoire n'est renvoyé qu'une fois, dans la réponse, jamais journalisé.
- Rôles d'un compte : `POST /api/utilisateurs/{id}/roles`, `PUT .../roles/{a}/date-fin`,
  `POST .../roles/{a}/retrait` (retrait immédiat, l'attribution reste dans l'historique).
- Rôles : `GET/POST /api/roles`, `PUT /api/roles/{id}`, `GET /api/permissions`.
- **Rôles après une mutation** (Orelus, 28 déc.) : un changement d'entité, par la fiche du compte ou par le dossier RH,
  ne change aucun rôle (l'administrateur seul les donne et les retire). `CompteService` marque le compte
  (`utilisateur.roles_a_revoir_depuis`, `ancienne_direction_id`, V1_11), prévient les administrateurs
  (`ROLES_A_REVOIR`) et le garde sur leur accueil (`rolesARevoir`) jusqu'à `POST /api/utilisateurs/{id}/roles/revue`,
  ou jusqu'au retrait du dernier rôle. Rien n'est signalé si l'agent n'a pas de rôle, ou si tous portent sur sa nouvelle
  entité. Désactiver un compte retire ses rôles encore ouverts.
- Garde-fou : aucune opération ne peut laisser la plateforme sans administrateur actif.
- Séparation des tâches : personne ne modifie ses propres rôles (attribution, date de fin, retrait :
  `403 SOI_MEME`), ni les permissions d'un rôle qu'il détient. Un administrateur qui a besoin d'un
  rôle le demande à un autre administrateur. L'administrateur ne reçoit aucun rôle métier : on crée
  un compte dédié.
- **Porte d'entrée de l'agent** (Orelus, 28 déc.) : rien ne se fait pour un agent sans dossier du personnel enregistré
  par la RH. `PorteEntreeAgents` refuse (`DOSSIER_REQUIS`) d'ouvrir un compte à la main (`POST /api/utilisateurs`),
  de donner un rôle à un compte sans dossier et de le nommer responsable ou adjoint dans l'organigramme. Les comptes
  plus anciens gardent leur accès, leurs rôles et leurs responsabilités ; ils sont listés sur les accueils de
  l'administrateur (`sansDossier`) et de la RH (`comptesSansDossier`), qui les relie à un dossier. Exceptions : le
  premier administrateur, les comptes `demo.*`, et la mise en service (aucun dossier et aucun titulaire de
  `RH_DOSSIER_GERER`, `GET /api/utilisateurs/mise-en-service`), pour ouvrir le premier compte de la RH, qui
  enregistre ensuite son propre dossier et le relie. Les autres modules désignent un agent par son dossier (`rh.agent`).
- **Voir comme cet agent** (aperçu) : `POST /api/utilisateurs/{id}/apercu` (`SOCLE_UTILISATEUR_GERER`,
  compte actif, pas soi-même, dans le périmètre) remplace les droits de la session par ceux de l'agent,
  sans son mot de passe ; `POST /api/apercu/fin` rend ceux de l'administrateur. Pendant l'aperçu,
  `ApercuLectureSeuleFiltre` refuse toute requête autre que GET/HEAD/OPTIONS (`403 APERCU_LECTURE_SEULE`),
  sauf la sortie et la déconnexion ; `GET /api/auth/session` renvoie `apercuPar` et l'interface affiche
  un bandeau. Début et fin (`DEBUT_APERCU`, `FIN_APERCU`, migration V1_06) et toute ligne du journal
  écrite pendant l'aperçu (consultations tracées comprises) sont au nom de l'administrateur, avec la
  mention « [aperçu comme « agent »] ». Une expiration de session pendant l'aperçu n'écrit pas de fin.
- Contrôle des comptes : chaque création de compte, attribution de rôle et prolongation d'un rôle
  (date de fin repoussée ou supprimée) envoie une notification aux titulaires actifs des rôles
  Direction générale et Auditeur interne (types `CONTROLE_COMPTE_CREE`, `CONTROLE_ROLE_ATTRIBUE`,
  `CONTROLE_ROLE_PROLONGE`), en plus du journal d'audit. Ni l'auteur ni l'agent concerné ne reçoivent cette alerte ; le
  lien vers la fiche n'est donné qu'à qui peut consulter les comptes.

## Délégation de signature du DG au DGA

Texte suivi (Orelus, 29 déc. 2026) : décret du 17 mai 2005 portant organisation de l'administration centrale de l'État. Aucun
article ne donne de pouvoirs au DGA : il ne décide rien en son nom. Pendant une absence, le DG peut lui faire signer des
affaires courantes (art. 167). La délégation dit son objet et sa durée (art. 169), est personnelle et retirable à tout moment
(art. 169.1), publiée au Journal officiel (art. 169.2) ; le DG signe toujours lui-même s'il le veut (art. 168).

- `permission.signature_deleguee` (V1_12) nomme une affaire courante délégable : congés et réparations de véhicules (V6_34,
  lecture du décret acceptée par Orelus). Postes, plan de formation, prêts et intérims reviennent au DG seul.
  `socle.delegation_signature` garde chaque délégation : personne, période, absence, publication, précisions, retrait.
- `DroitsService` ôte au rôle DGA toute affaire non déléguée ce jour-là : menus, `@PreAuthorize`, périmètres et files suivent.
  Les droits du DGA sont relus à chaque requête : un retrait est immédiat. Les recherches de destinataires en SQL passent par
  `socle.role_exerce(role, permission, compte, jour)`.
- `/api/delegation-signature` (page `/delegation-signature`) : le DG délègue et retire (`SOCLE_SIGNATURE_DELEGUER`), jamais un
  DGA, même s'il assure l'intérim du DG ; le DGA et l'auditeur interne lisent. Ce qui est déjà signé reste valable, et les
  documents portent « par délégation de signature » (art. 170).
- **Nouvelle permission sensible pour le DGA** : remplir `signature_deleguee` dans la même migration ;
  `DelegationSignatureTest` échoue sinon.
- **Un subalterne n'autorise pas un supérieur** (`HierarchieService`) : personne dans SIGA ne décide du congé ou du prêt du DG, pas
  même un DG par intérim (son prêt revient au ministre, ci-dessous) ; la demande du DGA va droit au DG ; un agent de la RH ne contrôle pas la demande de son propre chef.

### Décisions signées sur papier par l'intérimaire extérieur ou le ministre

L'intérimaire que le DG choisit hors de l'ARCA n'a aucun accès à SIGA. Il signe sur papier ; le service concerné enregistre sa
décision, à son nom, avec le document signé (Orelus, 29 déc. 2026).

- `DecisionPapierService` dit quel intérimaire a pu signer et garde le document (`rh.decision_papier`, V6_35, fichier hors base).
  Chaque module garde ses contrôles et applique la décision par le même code que celle du DG, avec le titre `INTERIM`.
- Qui enregistre : la DRH pour les congés, prêts, postes et le plan de formation ; la logistique pour les réparations. Personne
  n'enregistre la décision de son propre congé ou prêt ; le congé du DG n'attend aucune décision.
- **Prêt interne du DG** (Orelus, 30 déc. 2026) : seul le ministre peut le refuser, et il n'a pas de compte. La DRH enregistre son
  accord ou son refus, à son nom, avec sa lettre signée ou le procès-verbal du Conseil d'administration, dont il est membre (`enregistrerMinistre`, titre `MINISTRE`, sans intérim).
- La demande doit attendre le DG. La date de signature tombe pendant l'intérim ; l'enregistrement peut suivre le retour du DG,
  si la demande existait avant la fin de l'intérim.
- `POST …/{id}/decision-papier` (formulaire `SaisieDecisionPapier`) et `GET …/{id}/decision-papier` (le document, pour qui voit la
  demande). `actions.papier` dit à l'écran s'il montre le bouton ; `papier` dit qui a signé et qui a enregistré.
- **Nouvelle décision du DG dans un module** : ajouter un `Objet`, admettre `INTERIM` dans la contrainte du titre, et appeler
  `interimaire` puis `enregistrer`.

## Notifications, profil et journal

- `NotificationService.notifier(destinataire, module, type, titre, message, lien)` : à appeler
  dans la transaction de l'action (demande à valider, seuil de stock, échéance…). Le socle
  prévient déjà l'agent quand un rôle lui est attribué. L'interface recharge les notifications
  à chaque changement de page, sans interrogation périodique, pour ne pas empêcher l'expiration
  de la session après 30 minutes d'inactivité.
- `JournalAudit.tracerConsultation(module, type, id, résumé)` : à appeler par les modules RH et
  Certificats à chaque ouverture d'une fiche sensible (SOC-11, D-16).
- `GET /api/profil`, `GET /api/notifications`, `POST /api/notifications/{id}/lue`,
  `POST /api/notifications/lues` : espace personnel, sans permission particulière.
- `GET /api/journal` (`SOCLE_AUDIT_LIRE`) et `GET /api/journal/export` (`SOCLE_AUDIT_EXPORTER`, CSV
  « ; » en UTF-8, 50 000 lignes au plus, export lui-même tracé). Hors portée « toute l'ARCA »,
  seules les lignes des agents des directions couvertes sont visibles.

## Module Stock (phase 3, dossier sections 4.5 et 5.3)

Schéma `stock`, migrations `V3_xx`, paquetage `ht.arca.plateforme.stock`.

- **Magasin** (D-30) : un seul magasin actif en V1 (`arca.stock.plusieurs-magasins: false`), mais chaque
  quantité et chaque mouvement porte son magasin. Le magasin appartient au service qui le gère
  (`direction_id`) : le rôle « Gestionnaire de stock » limité à ce service donne les droits sur ce magasin.
  Il se crée dans l'interface (`POST /api/stock/magasins`, `STOCK_MAGASIN_GERER`).
- **Catalogue** (STK-01) : catégories et articles communs à toute l'ARCA (`/api/stock/categories`,
  `/api/stock/articles`). Code unique, unité, seuil d'alerte (0 = pas d'alerte). Rien ne se supprime.
- **Quantités et mouvements** : tout changement de quantité passe par `MouvementsStock.appliquer(...)`,
  qui verrouille la ligne `stock.stock_article`, refuse un stock négatif (RG-14, contrôlé aussi par la
  base), inscrit un `stock.mouvement` (ajout seul, un déclencheur refuse `UPDATE`, `DELETE`, `TRUNCATE`)
  et prévient les gestionnaires quand l'article atteint son seuil (STK-04). L'alerte part une fois, au
  passage du seuil, et va aux titulaires de `STOCK_GERER` dont le rôle est limité au service du magasin
  (`DroitsService.titulaires`) : les rôles « toute l'ARCA » (auditeur, DG) ne sont pas dérangés.
- **Entrées** (STK-02) : `POST /api/stock/magasins/{id}/entrees` (fournisseur, bon de livraison, date de
  réception, lignes). Prix unitaire facultatif (D-32).
- **Factures des livraisons** (D-70, Orelus, 28 déc. 2026 : garder les factures de tous les achats, chaque module gérant
  les siens), `/api/stock/entrees/{id}/factures`, table `stock.facture_entree` (V3_07), page « Livraisons et factures ».
  Le gestionnaire du magasin joint, ceux qui voient le magasin consultent ; `.../entrees?sansFacture=true` donne les
  livraisons sans facture. Règles communes avec le Patrimoine dans `StockageFactures` : photo ou PDF, 10 fichiers au plus,
  retrait possible le jour de l'ajout seulement (`FACTURE_CONSERVEE`). Une facture retirée garde sa ligne (`retiree_le`)
  et son fichier. Fichiers sous `stock/entrees`, dans le volume à sauvegarder.
- **Consultation** : `GET /api/stock/magasins/{id}/etat` (`sousSeuil=true` pour les articles à
  réapprovisionner), `.../mouvements`, `.../entrees`. `STOCK_CONSULTER` est donné en lecture à la DG, à
  l'auditeur interne et à l'administrateur (D-12).
- **Demandes de fournitures** (STK-03, D-31, D-43, RG-15), `/api/stock/demandes` :
  `SOUMISE` → (chef de service) `VALIDEE_CHEF` → (directeur) [`VALIDEE_DIRECTION` → (directeur de la
  direction du magasin, validation finale)] `VALIDEE` → (gestionnaire)
  `PARTIELLEMENT_SERVIE` / `SERVIE`, ou `REFUSEE` (motif obligatoire), `ANNULEE` (par le demandeur,
  avant tout service), `CLOTUREE` (le gestionnaire renonce au reste, motif obligatoire).
  Le service demandeur (`direction_id`) désigne les valideurs : `STOCK_DEMANDE_VALIDER_SERVICE`
  (rôle « Chef de service », limité à son service) puis `STOCK_DEMANDE_VALIDER_DIRECTION` (rôle
  « Directeur », limité à sa direction). Chacun valide pour sa direction ou son service : quand le
  magasin relève d'une autre direction que la demandeuse (la logistique de la DA, par exemple), la
  validation finale revient au directeur de la direction du magasin (`VALIDEE_DIRECTION`, étape
  `VALIDATION_FINALE`). Personne ne valide sa propre demande : celle d'un chef de service va directement
  au directeur ; celle d'un directeur est validée d'office pour sa direction, puis part en validation
  finale si le magasin relève d'une autre direction ; une demande faite au niveau d'une direction (sans
  service) commence chez le directeur. L'historique (`stock.etape_demande`) le dit.
  Le service peut se faire en plusieurs fois ; chaque article servi est une `SORTIE` liée à la ligne de
  la demande, au bénéfice du service demandeur. Chaque étape notifie l'agent suivant et le demandeur.
  Vues : `?vue=MES_DEMANDES`, `A_VALIDER`, `A_SERVIR`, `TOUTES` ; la réponse détaillée donne les
  `actions` possibles pour l'agent connecté (le serveur revérifie toujours).
- **Inventaires** (STK-05), `/api/stock/magasins/{id}/inventaires` puis `/api/stock/inventaires/{id}` :
  à l'ouverture, la quantité théorique des articles du magasin est relevée ; tant que l'inventaire est
  en cours, les entrées et les sorties du magasin sont refusées (`GardeInventaire`). Les comptages se
  saisissent (`PUT .../comptages`) ou s'importent (`POST .../import`, CSV). À la validation, chaque
  écart devient un mouvement `AJUSTEMENT` ; dans un inventaire périodique, tout article doit être
  compté et tout écart justifié. L'abandon (motif obligatoire) ne change aucune quantité.
- **Reprise de l'inventaire initial** (STK-06) : catalogue importé par `POST /api/stock/articles/import`
  (CSV `code;libellé;catégorie;unité;seuil;description`, catégorie donnée par son code), puis un
  inventaire de nature `REPRISE`, possible seulement tant que le magasin n'a aucun mouvement, dont les
  comptages s'importent (CSV `code;quantité`). Les mouvements créés sont de type `REPRISE`.
  Les fichiers CSV sont en UTF-8 avec « ; » (format d'Excel en français), en-tête facultatif, et
  s'importent en tout ou rien : la réponse liste les lignes en erreur.
- **Eau : dotations régulières** (D-50), `/api/stock/magasins/{id}/dotations` et `/api/stock/dotations/{id}` :
  une dotation fixe, pour un service (ou une direction, une unité…), une quantité d'un article par semaine
  ou par mois (`HEBDOMADAIRE`, `MENSUELLE`). Le gestionnaire la remet sans demande ni validation
  (`POST .../distribution`), une seule fois par période (« 2026-12 » ou « 2026-S50 »,
  `stock.distribution_dotation`) ; la sortie porte `distribution_dotation_id` et le bénéficiaire.
  `POST /api/stock/magasins/{id}/dotations/distribution` remet en une fois toutes les dotations de la
  période et signale celles que le stock ne couvre pas. Les besoins ponctuels en plus passent par une
  demande de fournitures ordinaire. `GET /api/stock/beneficiaires` liste les entités actives.
- **Gallons consignés** (D-47, STK-08, RG-28), `/api/stock/magasins/{id}/consignes` : un article marqué
  `consigne` (montant de consigne facultatif) est suivi par magasin : reçus (entrées et reprise), rendus
  (`stock.retour_consigne`), détenus (reçus − rendus), vides à rendre (détenus − pleins en stock).
  `POST .../consignes/retours` enregistre un retour au fournisseur ; on ne rend jamais plus de vides
  qu'il n'y en a, donc jamais plus que les pleins reçus.
- **Interface** (`frontend/src/stock/`) : menu « Stock » selon les permissions (`stock/acces.ts`).
  Demandes (onglets Mes demandes, À valider, À servir, Toutes ; fiche avec articles, historique et
  boutons selon `actions`), État du stock (articles à réapprovisionner, livraisons), Mouvements,
  Inventaires (comptage à l'écran ou par fichier, validation, abandon), Dotations, Gallons consignés,
  Catalogue (articles, case « contenant consigné », import).
  Si aucun magasin n'existe, le gestionnaire l'ouvre depuis l'État du stock, rattaché à son service.
  Les liens des notifications (`/stock/demandes/{id}`, `/stock/etat?...&sousSeuil=true`) ouvrent ces pages.

## Module Certificats d'agrément (phase 3, dossier sections 4.4 et 5.2)

Schéma `agrement`, migrations `V2_xx`, paquetage `ht.arca.plateforme.agrement`. Les migrations `V2_xx`
arrivent après les `V3_xx` du Stock : Flyway est réglé en `out-of-order: true` pour les accepter.

- **Compagnies** (CER-03), `/api/agrement/compagnies` : la plateforme n'instruit pas les dossiers, elle
  enregistre une compagnie déjà approuvée, avec la référence et la date de la décision (`POST`, corps
  `{ compagnie, approbation }`). La fiche appartient à la direction en charge de l'agrément (`direction_id`,
  par défaut la direction de l'agent) : le cloisonnement suit cette direction. Statuts : `AGREEE`,
  `SUSPENDUE`, `RETIREE`, `ANNULEE` (fiche saisie par erreur, motif obligatoire).
- **Décisions** (D-26), `POST /api/agrement/compagnies/{id}/decisions` : `APPROBATION` (nouvel agrément
  après un retrait, ou approbation d'une fiche reprise de SYSADEC), `SUSPENSION`, `LEVEE_SUSPENSION`,
  `RETRAIT`, jamais datées dans le futur. Table `agrement.decision_agrement` en ajout seul (déclencheur).
  L'« approbation en vigueur » est la dernière approbation sans retrait après elle : c'est elle qui permet
  de générer un certificat (RG-09). Les autres parties du module réagissent aux décisions par
  `ObservateurDecision` et peuvent refuser l'annulation d'une fiche par `GardeAnnulationFiche`.
- **Noms** (RG-08, D-27) : `NormalisationNom` met le nom en majuscules, retire accents, ponctuation
  (les points sont supprimés : « S.A. » devient « SA ») et formes juridiques (SA, SARL, SAS, CIE, « & Cie »,
  « Société anonyme »…), puis ramène les espaces à un seul. Deux fiches non annulées ne portent jamais le
  même nom normalisé ni le même identifiant légal (index uniques partiels) ; une fiche suspendue ou
  retirée garde son nom. En cas de doublon, la réponse 409 liste les fiches en cause (`doublons`).
- **Disponibilité d'un nom** (CER-02), `GET /api/agrement/disponibilite?nom=` : `DISPONIBLE`,
  `INDISPONIBLE` (même nom normalisé) ou `A_VERIFIER` (noms proches). La ressemblance se mesure par
  trigrammes (`Similarite`, même définition que pg_trgm, calculée en Java : aucune extension PostgreSQL
  n'est nécessaire), comparée au seuil réglable (0,50 par défaut). Toutes les directions sont comparées.
- **Consultations tracées** (D-16) : chaque ouverture d'une fiche (`GET /api/agrement/compagnies/{id}`)
  écrit une ligne `CONSULTATION_SENSIBLE` au journal.
- **Paramétrage** (CER-05, CER-06), permission `AGREMENT_PARAMETRER` : types de compagnie
  (`/api/agrement/types`, chaque nouveau type reçoit un modèle à adapter), modèles de certificat
  (`/api/agrement/modeles`, un actif par type, champs entre accolades listés par
  `/api/agrement/modeles/champs` ; un champ inconnu est refusé ; un passage entre crochets,
  comme `[, représentée par {representant}]`, n'est imprimé que si tous ses champs ont une valeur), paramètres (`/api/agrement/parametres` :
  nom et fonction du signataire, seuil de ressemblance, format du numéro avec `{AAAA}` ou `{AA}` et `{NNNN}`).
  Un modèle est livré pour chaque type (assureur, courtier, agent général ; pas de réassureur en Haïti) ; il reste modifiable.
- **Certificats** (CER-04, RG-09, RG-10), `POST /api/agrement/certificats` `{ compagnieId }` : pour l'approbation
  en vigueur d'une compagnie agréée et contrôlée, avec un signataire paramétré. Le numéro vient de
  `agrement.compteur_certificat` (une ligne par année, verrouillée par `UPDATE … RETURNING` jusqu'à la fin de la
  transaction : pas de trou, jamais réutilisé). Le certificat garde une copie du texte rempli, du titre et du
  signataire : une réimpression reproduit l'original. Une approbation n'a qu'un certificat en cours (index unique
  partiel) ; un déclencheur refuse la suppression et toute modification du contenu imprimé.
- **PDF** (`CertificatPdf`, Apache PDFBox) : page A4, logo et nom de l'ARCA, numéro, titre, texte, date
  d'émission, fonction et nom du signataire, cadre pour la signature et le sceau apposés à la main. La génération
  et la réimpression renvoient directement le PDF (`application/pdf`, en-têtes `X-Certificat-Id` et
  `X-Certificat-Numero`) : il n'y a pas de lien de téléchargement, donc chaque exemplaire remis est une ligne de
  `agrement.impression` (empreinte SHA-256, auteur, heure) et une ligne `IMPRESSION` ou `REIMPRESSION` au journal.
- **Réimpression** (CER-07), `POST /api/agrement/certificats/{id}/reimpression` `{ motif }` : certificat `VALIDE`
  seulement, mention et filigrane DUPLICATA, même numéro. **Annulation** (CER-08, RG-11),
  `POST .../{id}/annulation` `{ motif }` : le certificat reste au registre (`ANNULE`), son numéro n'est jamais
  réattribué, et l'approbation peut recevoir un nouveau certificat. Une fiche qui a reçu un certificat non annulé
  ne s'annule plus.
- **Suivi des décisions** (B.12) : suspension → `SUSPENDU`, levée → `VALIDE`, retrait → `RETIRE`. Un nouvel
  agrément après retrait demande une nouvelle approbation, puis un nouveau certificat.
- **Registre** (CER-09), `GET /api/agrement/certificats` (texte : nom ou numéro, compagnie, type, statut, période
  d'émission) : chaque recherche et chaque ouverture d'un certificat sont tracées (D-16).
  `GET /api/agrement/certificats/export` (`AGREMENT_REGISTRE_EXPORTER`) : CSV « ; » en UTF-8, 50 000 lignes au plus,
  export tracé, formules neutralisées.
- **Reprise SYSADEC** (CER-01, section 8.4), `/api/agrement/sysadec` (`AGREMENT_COMPAGNIE_GERER`) : chaque nuit
  à 2 h 30 et à la demande (`POST .../imports`), `SourceCompagnies` se connecte à SYSADEC (`POST /auth/login`,
  jeton JWT) puis lit `GET /api/compagnies` (assureurs, identifiants `C-…`, inactifs si `statutAgrement` = RETIRE) et
  `GET /api/intermediaires` (courtiers et agents généraux, identifiants `I-…`, inactifs si la licence est RETIRE) ;
  contrat vérifié dans le code de SYSADEC le 10 déc. 2026 (`SysadecClient`). Sans adresse : un bouchon de cinq
  compagnies fictives. La lecture compare SYSADEC au registre par l'identifiant SYSADEC gardé sur chaque fiche et produit des
  **écarts** (`agrement.ecart_sysadec`) : `NOUVELLE`, `CHANGEMENT` (nom, sigle, identifiant, coordonnées, type) ou
  `DISPARUE` (inactive ou absente). Rien n'est écrit dans le registre sans un agent : `POST .../ecarts/{id}/acceptation`
  (`typeId` si SYSADEC ne donne pas de type reconnu, `rattacherA` pour relier une fiche déjà saisie du même nom au lieu
  de créer un doublon) ou `.../rejet` (motif). Un écart rejeté ne revient pas tant que SYSADEC ne change pas.
  `DISPARUE` n'entraîne jamais de retrait : celui-ci s'enregistre avec sa décision. Reprise initiale :
  `POST .../ecarts/acceptation-groupee` crée les fiches « à contrôler » (`fiche_controlee = false`), contrôlées une par
  une (`POST /api/agrement/compagnies/{id}/controle`) ; pas de certificat avant ce contrôle. Chaque lot
  (`agrement.import_sysadec`) garde ses compteurs, et son message en cas d'échec, pour la supervision ; les agents des
  directions qui gèrent déjà des compagnies sont notifiés des nouveaux écarts.
- **Site web** (CER-10, D-28), `/api/agrement/site-web` (`AGREMENT_COMPAGNIE_GERER`) : chaque nuit à 3 h,
  la liste des noms bloqués (raison sociale, sigle, nom normalisé, type, statut ; rien d'autre) part vers le site
  par `PUT` signé (HMAC-SHA256). Envoi immédiat (`POST /publications`), historique (`GET /publications`, table
  `agrement.publication_site`, audit `EXPORT`), aperçu du fichier (`GET /liste`). Format et règles de recherche
  à reproduire sur le site : [site-web-noms.md](site-web-noms.md).
- **Rôles** : « Agent habilité Certificats » (tout sauf le paramétrage), « Agent au guichet (agréments) »
  (recherche de nom et consultation), « Responsable des agréments » (tout le module). DG, auditeur interne
  et administrateur consultent ; l'auditeur exporte aussi le registre.

## Module Ressources humaines (phase 6, dossier sections 4.7 et 5.5)

Schéma `rh`, migrations `V6_xx`, paquetage `ht.arca.plateforme.rh`.

- **Dossiers du personnel** (RH-01, RH-05), `/api/rh/agents` : tout employé a un dossier, avec ou sans
  compte sur la plateforme (décision d'Orelus, 10 déc.). Le compte s'y relie par
  `PUT /api/rh/agents/{id}/compte` (un compte au plus par dossier) ; `GET /api/rh/comptes-a-relier` propose
  les comptes encore libres. C'est `rh.agent.utilisateur_id` qui pointe vers le compte : le socle ne
  dépend d'aucun module. Le matricule est attribué par la plateforme à la création (Orelus, 14 déc.) : 3 premières lettres du nom, initiale du prénom et numéro de la séquence `rh.matricule_seq` (V6_10), par exemple `PIEM-00012` ; un agent déjà en poste peut garder son matricule (reprise). Il est unique et ne change plus (`MATRICULE_FIGE`) : le même sur le badge et dans tous les dossiers. Rien ne se supprime.
  Saisie unique (Orelus, 14 déc.) : le dossier tient la fiche du compte relié (nom, prénom, poste = fonction, rattachement, courriel, téléphone). L'administrateur ouvre le compte depuis le dossier (`GET /api/rh/comptes/agents-sans-compte`, `POST /api/rh/comptes/agents/{id}`, permission `SOCLE_UTILISATEUR_GERER`, sans rien voir d'autre du dossier) ; chaque modification du dossier est recopiée dans le compte (`CompteService.synchroniserFiche`). Le socle ne dépend pas de RH : il interroge l'interface `FicheTenueAilleurs` et refuse alors de modifier ces champs (`FICHE_DU_DOSSIER`). La photo du dossier est recopiée dans le compte relié (`PhotoService.recopier`, rattrapage V6_11).
- **Accès** (RG-20, RH-04) : seuls l'agent lui-même et le rôle « Gestionnaire RH » (`RH_DOSSIER_LIRE`,
  `RH_DOSSIER_GERER`, portée habituelle : toute l'ARCA) voient un dossier. La DG, l'auditeur interne et
  l'administrateur n'y ont pas accès. Chaque ouverture d'un dossier ou d'une pièce par un autre que
  l'agent passe par `JournalAudit.tracerConsultation`. Une mise à jour inscrit au journal la liste des
  champs modifiés, jamais leurs valeurs. `GET /api/rh/mon-dossier` : le dossier de l'agent connecté
  (204 s'il n'en a pas), sans trace.
- **Avis du matin à la RH** (Orelus, 12 déc., `AvisRhService`, 9 h depuis le 29 déc., heure d'Haïti, `arca.rh.avis-planification`) :
  « Retour de congé » pour chaque congé accordé dont la reprise tombe ce jour, « Anniversaire » pour
  chaque agent actif né ce jour (29 février fêté le 28 les années ordinaires). Destinataires : titulaires
  de `RH_DOSSIER_LIRE` dont la portée couvre l'affectation de l'agent, sauf l'agent lui-même ; un avis
  par objet et par jour (`rh.avis_envoye`, V6_09). Le retour de congé prévient aussi le chef de service de l'agent
  (`RH_CONGE_AVIS_SERVICE`), ou son directeur (`RH_CONGE_AVIS_DIRECTION`) s'il n'a pas de chef de service ou s'il l'est
  lui-même (Orelus, 28 déc.) ; leur avis mène à la demande de congé, pas au dossier.
- **Échéances du personnel** (Orelus, 28 déc., `EcheancesRhService`, V6_25) : fin de contrat (`date_fin_contrat`,
  contractuel ou consultant), de stage (six mois après l'entrée, ou fin de la dernière prolongation), de détachement ou
  de disponibilité, et retraite (date fixée par la RH, sinon 58 ans et 60 mois cotisés). La RH est
  prévenue à 9 h une fois à l'approche (60, 30, 90 et 180 jours, `arca.rh.alerte-*-jours`) et une fois la date passée ;
  une date repoussée est annoncée de nouveau. L'accueil RH les liste (« Échéances à suivre ») jusqu'à la mise à jour du
  dossier. Une suite déjà enregistrée (renouvellement, réintégration, titularisation) ou un départ en cours arrête l'alerte.
- **Droits par niveau** (Orelus, 11 déc., V6_08) : « Directeur RH » (`DIRECTEUR_RH`) a tout et SEUL
  supprime (`RH_DOSSIER_SUPPRIMER` : retrait d'une période, d'une photo, d'une pièce, annulation d'un
  départ, droits et jours fériés) ; « Chef de service RH » (`CHEF_SERVICE_RH`) crée et modifie
  (`RH_DOSSIER_MODIFIER`) et valide les demandes (`RH_MODIFICATION_VALIDER`) ; « Gestionnaire RH »
  lit, crée les dossiers et ajoute les pièces (`RH_DOSSIER_GERER`) mais sa modification est une demande
  (`RH_MODIFICATION_PROPOSER`, table `rh.demande_modification`) : `POST /api/rh/agents/{id}/demandes-modification`
  ou `.../periodes/{pid}/demandes-modification` {saisie, motif}, `GET /api/rh/demandes-modification`
  (à trancher), `POST /api/rh/demandes-modification/{id}/decision` {accepter, motifRefus}. Acceptée, la
  saisie est appliquée telle quelle et tracée ; personne ne tranche sa propre demande ; refus motivé.
- **Carrière** : périodes de service (`/periodes`), base de l'ancienneté (`Anciennete`, chevauchements
  comptés une fois ; sans période, depuis la date d'entrée).
- **Famille** (Orelus, 22 déc., V6_18, table `rh.proche`, `/proches`) : conjoint, enfants, parents , à
  charge ou non. La personne à prévenir en cas d'urgence n'est que dans la fiche d'identité
  (`personne_a_prevenir`, `telephone_urgence`) : un seul endroit (Orelus, 22 déc.). Le journal ne garde jamais le nom d'un proche.
  Les bénéficiaires de la pension en cas de décès sont des proches cochés (`beneficiaire_pension`, V6_22), rappelés dans
  « Paie et retraite », où le bouton « Ajouter » désigne un proche déjà saisi ou une nouvelle personne ; seulement les noms, une autre direction décide du partage (Orelus, 22 déc.).
  Seuls le conjoint marié et les enfants (moins de 25 ans, ou en incapacité de travailler) peuvent l'être
  (`BENEFICIAIRE_NON_PREVU`, décret de 2015, art. 12).
- **Événements de carrière** (Orelus, 22 déc., V6_18, table `rh.evenement_carriere`, `/carriere`) : prolongation de
  stage, titularisation, promotion, détachement, disponibilité, réintégration. `ReglesCarriere` applique le
  décret de 2005 : détachement deux ans au plus (art. 130) ; disponibilité pour convenances personnelles un an,
  renouvelable une fois (art. 138) ; disciplinaire trois mois (art. 140) ; prolongation de stage six mois (art. 59
  et 63) ; positions sans chevauchement et réservées aux fonctionnaires. `GET .../carriere` donne aussi la position
  du jour. Avec `appliquerAuDossier`, une titularisation (statut, poste) ou une promotion (poste) met à jour le
  dossier : droit `RH_DOSSIER_MODIFIER`, date d'effet passée. Les périodes de service et l'ancienneté ne changent pas.
  Famille et événements suivent les droits par niveau ci-dessus ; les demandes de modification ont les natures
  `PROCHE` et `EVENEMENT`.
- **Discipline** (Orelus, 22 déc., V6_19, table `rh.sanction`, `/sanctions`) : sanctions de l'art. 188 du décret de
  2005, motif obligatoire, durées contrôlées par `ReglesDiscipline`. L'avertissement n'est pas proposé (seul le
  blâme est inscrit dans le premier groupe, art. 189). Un blâme n'est plus renvoyé trois ans après la décision si
  aucune sanction n'est intervenue entre-temps ; la ligne reste en base, car une sanction saisie en retard peut le
  faire revenir. La mise en disponibilité d'office se saisit dans la carrière (motif `DISCIPLINE`) et s'affiche ici.
  Le journal ne garde ni la nature de la sanction ni son motif.
- **Formations suivies** (V6_19, table `rh.formation_suivie`, `/formations`) : un certificat suppose une date de
  fin passée (`FORMATION_EN_COURS`).
- **Assurance et retraite** (V6_19, table `rh.protection_sociale`, une fiche par agent, `/protection`) : `POST` la
  première fois, `PUT` ensuite. `ReglesRetraite` applique le décret du 9 octobre 2015 sur la pension civile
  (Le Moniteur n° 205 ; Orelus, 29 déc., V6_26) : 58 ans ET 60 mois cotisés (art. 4), la plus tardive des deux dates,
  pour les fonctionnaires et les contractuels seulement (art. 2 et 5). Les mois sont présumés depuis l'entrée, moins les
  disponibilités (décret de 2005, art. 135) ; la RH saisit ceux d'une autre institution et ceux sans cotisation. De 55 à
  58 ans, une date de retraite ou un départ « Retraite » demande la date de la demande de l'agent (art. 2, 12), sinon
  `DEMANDE_AGENT_OBLIGATOIRE` ; plus tôt, `RETRAITE_TROP_TOT`. L'incapacité permanente (`INCAPACITE`) est un motif de
  départ sans condition d'âge (art. 20 à 22). La fiche liste les pièces de la demande (art. 8). À 58 ans, SIGA alerte et ne
  bloque rien ; aucun montant n'est calculé (Orelus, 29 déc.).
  Ces trois rubriques suivent les droits par niveau (natures de demande `SANCTION`, `FORMATION`, `PROTECTION`).
  Discipline et assurance sont masquées en « Voir comme cet agent ».
- **Prêts** (Orelus, 22 déc., V6_19, table `rh.pret`, `/prets`) : à une banque de la liste BRH, ou interne (accordé
  par l'ARCA) ; montant obligatoire, dates du prêt et du remboursement facultatives. L'agent
  saisit lui-même son prêt et sa mensualité (`POST /prets/demandes`, dossier de l'appelant seulement) : à la banque, il
  est enregistré aussitôt ; interne, il attend l'accord de la DRH (`RH_PRET_VISER`), puis du DG (`RH_PRET_DECIDER`),
  sur `/rh/demandes-pret` ; les demandes de la DRH et du DGA lui vont directement, et il ne voit pas le salaire (RG-20).
  Il peut encore revenir, avec un motif, sur un prêt décidé par le DGA avant le 29 décembre 2026 (`/revision`). `ReglesPret` : un prêt
  interne est sans intérêt, sa mensualité est retenue sur le salaire (sans le dépasser) et le solde baisse chaque
  mois ; pour une banque, la mensualité comprend capital et intérêts fixés par elle, donc rien n'est calculé ni
  retenu. Rien de calculé n'est enregistré. Même confidentialité que la
  rémunération, nature de demande `PRET`, ni banque ni montant dans le journal.
- **Onglets du dossier** (Orelus, 22 déc. : « Regroupe par onglet », « Évite le doublon ») : Identité et famille,
  Carrière (avec l'emploi), Paie et retraite, Formation, Congés, Discipline, Pièces. Chaque information n'a qu'un
  endroit.
- **Pièces** (`/pieces`, multipart) : PDF, ou photo JPEG ou PNG (Word et Excel refusés, choix d'Orelus du 11 déc.) ; 10 Mo au plus. Fichiers hors base dans
  `ARCA_FICHIERS_REPERTOIRE` (défaut `./donnees/fichiers`), nom tiré au hasard ; en base le nom d'origine,
  la taille et l'empreinte SHA-256. Une pièce se retire avec un motif ; le fichier est gardé.
  Le dossier garde tout ce qui concerne l'agent (Orelus, 11 déc.). Natures : carte d'identité (CIN) ou
  passeport, acte ou extrait de naissance, diplôme ou relevé de notes, CV, contrat, nomination ou promotion,
  affectation ou mutation, évaluation, formation, attestation de travail, lettre ou courrier, avertissement
  ou sanction, certificat médical, congé, autre. Date et référence du document facultatives
  (`dateDocument`, `reference`).
- **Signature de l'agent** (`/signatures`, `SignatureAgentService`, table `rh.signature_agent`, V6_23, Orelus, 28 déc.) :
  tracée une fois, le jour de la photo de badge. Tout gestionnaire RH enregistre la première ; la remplacer demande
  `RH_DOSSIER_MODIFIER` et une raison. L'ancienne reste avec ses dates, et la base refuse de la modifier ou de la supprimer.
  Appareil : tablette ou écran tactile, ou tablette à stylet branchée à l'ordinateur, vus par le navigateur comme un pointeur
  ordinaire. Les boîtiers de signature (Wacom STU) demandent leur propre bibliothèque (WebHID, Chrome ou Edge) : non pris en charge.
- **Réceptions signées du Stock et du Patrimoine** (`ReceptionService`, table `rh.reception_signee`, V6_24, Orelus, 28 déc.),
  `/api/receptions/{objet}` : mêmes règles que pour les bons (à l'écran avec comparaison, avec son compte, ou depuis sa session ;
  celui qui remet ne signe jamais ; le reçu ne change plus). Le module RH ne connaît pas les autres : chaque module donne ses
  remises et ses droits dans un composant `RemisesASigner`. Objets : `services` (chaque service d'une demande de fournitures ; ce
  qui est remis est gardé dans `stock.etape_demande.articles_remis`, V3_08), `distributions` (dotation régulière remise) et
  `affectations` (bien confié à un agent, un service ou une direction ; pas à un lieu). `GET ?ids=` donne l'état de plusieurs
  remises en un appel. Les services d'avant V3_08 ne se signent pas ; les dotations déjà remises et les biens déjà confiés
  apparaissent « À signer ». Un doute prévient le directeur dont relève le magasin ou le bien. Écran commun :
  `composants/SignatureReception.tsx`, aussi utilisé par les bons ; reçu en pleine page : `/receptions/{objet}/{id}`.
- **Photo du dossier** (`/photo`, multipart, 1 Mo, JPEG/PNG/WebP, table `rh.agent_photo`) : aussi pour les
  agents sans compte ; vue par l'agent et les gestionnaires RH, posée ou retirée par un gestionnaire RH.
- **Statut d'emploi** : fonctionnaire, contractuel, stagiaire, consultant, autre. Le consultant a le congé
  annuel de son contrat (`conge_annuel_contrat`, 0 si vide), choix d'Orelus du 10 déc. **Niveau d'étude**
  (fondamental à doctorat) et diplôme le plus élevé.
- **Identité et état civil** (Orelus, 11 déc.) : **NINU** (numéro d'identification nationale unique, colonne
  `ninu`, ex-`nin`) ; état civil (célibataire, marié(e), placé(e), divorcé(e), veuf ou veuve) ; courriel
  vérifié (`nom@domaine.ext`, `COURRIEL_INVALIDE`, rangé en minuscules). NIF à dix chiffres rangé au format `000-000-000-0` (saisi avec ou sans tirets, `NIF_INVALIDE`) ; téléphones avec indicatif du pays (`+509 3712-3456`, `TELEPHONE_INVALIDE`), choisi dans une liste à l'écran. À la création d'un dossier, le formulaire peut joindre des pièces, envoyées juste après l'enregistrement. **Lieu de naissance** : commune de
  la table `rh.commune` (10 départements, 42 arrondissements, 148 communes, choix en cascade à l'écran) ;
  le texte libre `lieu_naissance` ne sert qu'à une naissance à l'étranger. **Compte bancaire** : banque de
  `rh.banque` (banques agréées par la BRH) et numéro de compte (`BANQUE_OBLIGATOIRE` si numéro sans banque).
  **Paiement du salaire** (Orelus, 22 déc., V6_22, `mode_paiement`) : `CHEQUE` ou `VIREMENT` ; un virement exige la
  banque et le compte (`COMPTE_OBLIGATOIRE`).
  Les deux listes viennent de `GET /api/rh/referentiels` ; une commune ou une banque nouvelle s'ajoute
  par une migration.
- **Départ** (processus 4.3, RG-26) : `POST .../depart` (date, motif) → `DEPART_EN_COURS` ;
  `GET .../depart/biens` liste les biens encore affectés ; `POST .../depart/cloture` est refusé tant qu'il
  en reste (`BIENS_NON_RESTITUES`), puis l'agent passe `SORTI` et les administrateurs sont prévenus de
  désactiver son compte. Si la date de départ est passée sans clôture, `DepartService.rappelerComptesOuverts` les
  prévient le lendemain matin, une fois (`DEPART_ECHU`). Les comptes concernés restent sur leur accueil
  (`GET /api/rh/comptes/a-desactiver`, nom et date seulement). Les modules qui confient des biens (Patrimoine, Véhicules) fournissent chacun un
  composant `rh.service.BiensAffectes` ; RH les interroge tous sans dépendre d'eux.
- **Congés** (RH-02, RG-18, D-41), `/api/rh/conges` : l'agent demande pour lui-même ; pour un employé
  sans compte, son chef de service (ou son directeur) ou la RH saisit « pour son compte »
  (`agentId`, `RH_CONGE_SAISIR_POUR_AUTRUI`), formulaire papier signé obligatoire (décision d'Orelus,
  10 déc. ; sinon `FORMULAIRE_OBLIGATOIRE`). Le justificatif se dépose d'abord par
  `POST /api/rh/conges/justificatifs` (multipart, `agentId` facultatif ; rangé dans le dossier de l'agent,
  nature « Congé »), puis son `id` passe en `pieceJointeId`. Ceux qui voient la demande, circuit d'avis
  compris, l'ouvrent par `GET /api/rh/conges/{id}/justificatif` (ouverture tracée). `POST /api/rh/conges/simulation` donne jours ouvrables, date de reprise, exercice et solde.
  Le circuit suit les étapes de `rh.etape_circuit_conge`, dans l'ordre : avis du supérieur immédiat
  (portée SERVICE), du directeur (DIRECTION, D-44), du DGA (rôle `DGA`), contrôle et approbation de la
  DRH (`RH_CONGE_CONTROLER`), décision de la DG (`RH_CONGE_DECIDER`, seule écriture de la DG, D-41).
  `POST .../traitement` (`avis` FAVORABLE ou DEFAVORABLE, motif obligatoire si défavorable) traite
  l'étape en attente quelle que soit sa nature. Un avis défavorable n'arrête pas le circuit ; un refus de
  la DRH ou de la DG le clôt. Une étape d'avis est passée (et l'historique le dit) si elle ne s'applique
  pas (agent rattaché à une direction), si le demandeur en est titulaire, ou si personne ne l'est ; le
  contrôle et la décision ne se passent jamais. Nul ne traite sa propre demande ni celle de
  son supérieur. Le DG informe de son congé : il est enregistré sans accord, la RH est prévenue, lui seul peut y renoncer
  (Orelus, 29 déc.). Historique en ajout
  seul (`rh.etape_demande_conge`, déclencheur).
- **Calendrier des absences** (Orelus, 28 déc., `AbsencesService`, art. 108) : `GET /api/rh/conges/calendrier?mois=AAAA-MM`
  (`directionId` facultatif) donne les congés accordés et les demandes en cours des entités dont la personne connectée
  traite les demandes, quelle que soit l'étape (chef de service, directeur, DGA, DRH, DG). `GET .../conges/{id}/absences` :
  collègues de la même entité absents pendant la demande, affichés à celui qui doit la traiter. Rien ne bloque l'avis.
- **Intérim d'un responsable en congé** (Orelus, 29 déc., `InterimService`, V6_32, `/api/rh/interims`). Texte suivi : décret
  du 17 mai 2005 portant organisation de l'administration centrale de l'État, art. 172 (remplaçant de même rang, mêmes
  pouvoirs, jusqu'au retour) ; le décret du même jour sur la fonction publique n'en parle pas. Un responsable
  (tête d'entité ou adjoint dans l'organigramme, ou rôle de responsable au jour du départ) propose son remplaçant dans sa
  demande de congé, parmi ceux de même rang présents à ces dates (`GET /api/rh/conges/remplacants?du=&au=`, champ
  `remplacantId`, colonne `demande_conge.remplacant_propose_id`). Le DG voit ce nom avec la
  demande. L'art. 172 réserve la désignation au chef de l'administration : l'accord signé du DG sur le congé vaut désignation
  (`congeAccorde`). Si le DGA accorde le congé, le DG confirme le nom sur la page Intérims
  (`RH_INTERIM_DESIGNER`, DG seul). Sans nom, le congé suit son cours ; le responsable en propose un après coup
  (`PUT /api/rh/conges/{id}/remplacant`) et le DG confirme de même. Il peut aussi choisir
  quelqu'un d'autre avant l'ouverture des accès (`/designation`, motif obligatoire pour un autre rang) ou écarter l'intérim
  (`/sans-interim`). Le DG choisit lui-même son intérimaire, d'habitude un homologue du MEF
  (Orelus, 29 déc.) : `/exterieur` garde son nom, sa fonction et la référence de la lettre (`exterieur_*`, V6_34), sans compte
  ni accès à SIGA ; une personne de l'ARCA reste possible. L'administrateur, seul à donner des
  rôles (D-14), ouvre ensuite ceux du responsable (`/activation`) : attributions ordinaires, datées du départ à la veille
  de la reprise, jamais `ADMIN_PLATEFORME`. Il peut les arrêter avant (`/fin`, motif). Congé annulé ou refusé après coup :
  les rôles ouverts pour l'intérim sont retirés avec lui (`CompteService.retirerFinInterim`), les autres restent. Rappel
  unique à 9 h, à partir de trois jours avant le départ. Le type du congé n'est jamais montré (RG-20) ; l'organigramme ne
  change pas. La décision est en base (`rh.interim`) : ce qui reste à désigner se déduit des congés accordés.
- **Soldes** : par exercice et par type « à solde » (congé annuel). Droit par défaut = échelle
  `rh.droit_conge` selon le statut d'emploi et les années de service accomplies au début de l'exercice
  (décret du 17 mai 2005, art. 110 : 15 jours ouvrables les 5 premières années, 20 de la 6e à la 10e,
  25 ensuite ; même échelle pour les contractuels, aucun jour pour les stagiaires, décisions d'Orelus du
  10 déc.), à défaut `jours_par_exercice` du type. L'échelle se règle par `GET|PUT /api/rh/conges/droits`
  et `DELETE /api/rh/conges/droits/{id}` (`RH_CONGE_PARAMETRER`). Ajustable par agent
  (`PUT /api/rh/agents/{id}/soldes`, droit et report). Sans aucun jour acquis, la demande est refusée
  (`SANS_DROIT`).
- **Types** (art. 107 à 126) : annuel ; maladie (22 jours ouvrables par exercice, art. 120) ; maternité
  (60 jours ouvrables, 12 semaines) ; paternité et présence parentale (5 jours par demande) ; formation ;
  autorisation d'absence, déduite du congé annuel (`impute_sur_id`, art. 109) ; sans solde. Un plafond
  (`plafond_jours`, par demande ou par exercice) est vérifié à la simulation et à l'envoi
  (`PLAFOND_DEPASSE`). Pris = demandes accordées. RG-18 : au contrôle, une demande qui dépasse le solde restant exige
  une `derogation` motivée. Exercice : `ARCA_RH_DEBUT_EXERCICE` (MM-JJ, défaut `10-01`, exercice fiscal).
- **Jours ouvrables** : lundi au vendredi, hors `rh.jour_ferie` (fériés 2026 et 2027 fournis, à compléter
  chaque année : `/api/rh/conges/jours-feries`, `RH_CONGE_PARAMETRER`). Les types de congé et les étapes
  d'avis se modifient aussi (`/api/rh/conges/types`, `/api/rh/conges/circuit`) ; le contrôle DRH et la
  décision DG ne se désactivent pas.
- **Présences** (RH-03, D-36), `/api/rh/presences` : feuille du jour (`?date=`, `directionId` facultatif)
  avec, pour chaque agent en activité, sa présence saisie ou le congé accordé qui couvre le jour.
  La RH saisit (`PUT`, `RH_PRESENCE_SAISIR`) ; chefs de service et directeurs consultent leur périmètre
  (`RH_PRESENCE_CONSULTER`). Pas de saisie pour un jour à venir ; une absence justifiée a un motif.
  Import de pointeuse (`POST .../import`, CSV `matricule;date;arrivée;départ`, date AAAA-MM-JJ ou
  JJ/MM/AAAA) en tout ou rien ; une arrivée après `ARCA_RH_HEURE_LIMITE_ARRIVEE` (défaut 08:15) est un
  retard. `GET .../recapitulatif?mois=AAAA-MM` : jours par statut, jours de congé, jours ouvrables et jours
  non renseignés, par agent. `GET /api/rh/agents/{id}/presences?du=&au=` : l'agent voit les siennes.
- **Postes prévus, occupés et vacants** (Orelus, 29 déc., V6_28, `/api/rh/postes`, `PostesService`) : `rh.poste_prevu`
  tient le nombre de places par entité et intitulé (décret du 17 mai 2005, art. 87 et 88). Les places occupées ne sont
  pas saisies : elles viennent des dossiers, par entité et intitulé comparé sans accents, majuscules ni ponctuation
  (`IntitulePoste`). Vacants = prévus moins occupés. Un poste peut avoir plusieurs façons de s'écrire
  (`rh.poste_intitule`) ; un intitulé inconnu apparaît « pas encore prévu », à ajouter ou à rattacher. Aucune liste
  officielle n'existait : la migration part des postes des dossiers et la RH corrige (`RH_POSTE_GERER`) ; seul le DRH
  retire un poste. Un agent en détachement ou en disponibilité n'occupe pas sa place (art. 132 et 143 : réintégré s'il
  y a une vacance). « Bientôt libre » = départ enregistré ou retraite dans les 180 jours (`EcheancesRhService`) ; la
  date d'une retraite, qui révèle l'âge, n'est montrée qu'à la RH (RG-20). `GET /api/rh/postes/vacants` donne à tout le
  personnel les postes vacants, sans aucun nom (art. 34).
- **Demande de poste** (Orelus, 29 déc., `/api/rh/demandes-poste`, `DemandePosteService`) : 1. chaque matin
  (`AvisPostesService`), SIGA prévient une fois la direction et la RH d'un poste libéré ou bientôt libre ; 2. le directeur
  demande de pourvoir ou de créer (`RH_POSTE_DEMANDER`), et peut corriger ou retirer sa demande jusqu'à la réponse de
  la RH ; 3. la RH vérifie (`RH_POSTE_VERIFIER`), propose un recrutement interne ou externe et dit si l'argent est prévu
  au budget (art. 56) ; 4. le DG décide (`RH_POSTE_DECIDER`, `DecisionDirectionGenerale`) ; une création accordée ajoute les places ; 5. la RH désigne la
  personne retenue, dont le dossier doit porter ce poste (`AGENT_PAS_AU_POSTE`). Pour un recrutement externe, la date
  d'envoi du besoin à l'OMRH est exigée avant (`OMRH_OBLIGATOIRE`, art. 55 ; arrêté du 2 avril 2013, art. 14).
  Écran `/rh/postes` (`PagePostes.tsx`), `?vue=demandes`, `?demander=<poste>`.
- **Plan de formation** (Orelus, 29 déc., V6_30, `/api/rh/plans-formation/{exercice}` et `/api/rh/formations-prevues`,
  `PlanFormationService`) : formations à venir, un plan par exercice fiscal (décret du 17 mai 2005, art. 42 et 45) ; les
  formations suivies restent dans `rh.formation_suivie`. 1. le directeur propose pour l'exercice en cours ou le suivant
  (`RH_FORMATION_PROPOSER`), à partir s'il le veut des besoins notés dans les évaluations (art. 73 ; interface
  `BesoinsFormation`, fournie par le module Évaluation avec ses propres limites de lecture) ; 2. la RH retient ou écarte
  avec un motif (`RH_FORMATION_GERER`) ; ce qu'elle ajoute est retenu d'office ; 3. elle soumet le plan, alors figé ; le
  coût est exigé (`COUT_MANQUANT`) ; 4. le DG approuve ou renvoie avec un motif (`RH_FORMATION_DECIDER`,
  `DecisionDirectionGenerale`) ; 5. la RH fixe les dates, puis note les présents : la formation s'ajoute à leur
  dossier. Une formation retenue après l'approbation remet le plan en préparation sans toucher aux formations déjà
  approuvées. La RH n'annule jamais une formation approuvée : seul le DG le fait. Moins de deux
  ans de service (art. 115) : signalé, pas bloqué. Date d'envoi à l'OMRH notée, sans bloquer (art. 45). Rappel unique à
  9 h quand une formation finie n'est pas enregistrée. L'agent voit ses formations approuvées dans son dossier. Une
  formation à titre personnel reste une disponibilité (art. 116 à 119). Écran `/rh/formations` (`PageFormations.tsx`).
- **Écrans** (`frontend/src/rh`), menu « Ressources humaines » : « Mon dossier » et « Congés » pour tous
  les agents ; « Personnel » (`RH_DOSSIER_LIRE`, gestion avec `RH_DOSSIER_GERER`), « Présences »
  (`RH_PRESENCE_*`) et « Paramètres des congés » (`RH_CONGE_PARAMETRER`) selon les droits.
  `GET /api/rh/entites` fournit l'organigramme aux listes de choix du module, et
  `GET /api/rh/conges/agents-sans-compte` les agents pour qui l'on peut saisir.

## Module Patrimoine et équipements (phase 5, dossier sections 4.9, D-19, D-20, D-22 à D-25)

Schéma `patrimoine`, migrations `V5_xx`, paquetage `ht.arca.plateforme.patrimoine`. C'est le « parc
informatique » élargi à tous les biens durables (D-20).

- **Deux gestionnaires** (D-25) : `GESTIONNAIRE_PARC_INFORMATIQUE` (`PATRIMOINE_INFORMATIQUE_GERER`) gère
  les catégories du domaine `INFORMATIQUE` ; `GESTIONNAIRE_PATRIMOINE` (`PATRIMOINE_LOGISTIQUE_GERER`,
  logistique) celles du domaine `LOGISTIQUE`. Chacun pour les services que couvre sa portée : un bien
  appartient à un service gestionnaire (`bien.direction_id`, par défaut celui de son auteur). La DG et
  l'auditeur interne consultent (`PATRIMOINE_CONSULTER`) ; l'administrateur n'a aucun droit métier.
  Hors de vue, un bien est « introuvable ». Matrice : `patrimoine/DroitsParRolePatrimoineTest`.
- **Catégories** (INF-11), `/api/patrimoine/categories` : code (2 à 10 majuscules, préfixe des numéros),
  domaine et `champsInformatiques` (nom réseau, adresse MAC, système, processeur, mémoire, stockage ; ces
  champs sont vidés pour les autres catégories). Code et domaine ne changent plus. Fournies : INF, MOB,
  BUR, TEC, GEN (V5_05). **Lieux** : `/api/patrimoine/lieux`, communs aux deux gestionnaires.
- **Biens** (INF-01), `/api/patrimoine/biens` : numéro **généré** pour un bien nouveau,
  `ARCA-<code>-<année>-0001`, sans trou par catégorie et par année (`patrimoine.compteur_inventaire`,
  `INSERT … ON CONFLICT … RETURNING`) ; numéro **repris** tel quel (`numeroInventaire` dans la saisie,
  `numero_repris`) pour un bien d'un inventaire existant (décision d'Orelus, 10 déc.). RG-21 : numéro
  unique sans égard à la casse, jamais modifié (`NUMERO_FIGE`), jamais réattribué (rien ne se supprime).
  Un bien ne change pas de domaine (`CHANGEMENT_DOMAINE`). Statuts : `EN_SERVICE`, `EN_REPARATION`,
  `REFORME`.
- **Réforme** (INF-07, RG-24) : `POST .../biens/{id}/reforme` avec la référence de la décision
  (obligatoire), la date et le motif. Refusée tant que le bien est affecté (`BIEN_AFFECTE`). Le bien
  reste à l'inventaire et ne peut plus être affecté (`BIEN_REFORME`).
- **Affectations** (INF-02, RG-22, RG-25) : `POST .../biens/{id}/affectations` (`type` AGENT, DIRECTION
  ou LIEU, `beneficiaireId`, `dateDebut`), une seule en cours par bien (`DEJA_AFFECTE`, index unique
  partiel) ; `POST /api/patrimoine/affectations/{id}/restitution` la clôt. L'historique reste sur la fiche.
  Un agent est désigné par son dossier RH (`rh.agent`, choisi par `GET /api/patrimoine/agents?q=`) ; il
  doit être actif (`AGENT_EN_DEPART` sinon) et, s'il a un compte, il est prévenu. Pas de clé étrangère
  vers `rh.agent` : les migrations V5 peuvent passer avant les V6 ; Flyway est en `out-of-order`.
- **Mes biens** (RG-25) : `GET /api/patrimoine/mes-biens`, ouvert à tous, biens confiés à l'agent connecté.
- **Départ** (INF-08, RG-26) : `BiensAffectesPatrimoine` implémente `rh.service.BiensAffectes` ; le départ
  RH ne se clôt qu'une fois rendus les biens confiés à l'agent (ceux de son service ou d'un lieu ne
  comptent pas).
- **Logiciels et licences** (INF-03, RG-23), service informatique seul (D-25) : `/api/patrimoine/logiciels`,
  `/api/patrimoine/licences` (perpétuelle ou abonnement, date d'expiration obligatoire pour un
  abonnement, nombre de postes, service gestionnaire). Un poste se prend sur un bien informatique ou au
  nom d'un agent (`POST .../licences/{id}/postes`, `bienId` ou `agentId`) et se libère par
  `POST /api/patrimoine/postes-licence/{id}/liberation`. Les postes utilisés ne dépassent jamais les
  postes achetés (`POSTES_EPUISES`, ligne de la licence verrouillée pendant le comptage) ; on ne réduit
  pas les postes sous l'usage (`POSTES_INSUFFISANTS`). La clé d'activation n'est pas gardée, seulement
  une référence (contrat, facture).
- **Échéances** (INF-04) : `GET /api/patrimoine/echeances?jours=` liste les fins de garantie des biens en
  usage et les expirations de licences, échues comprises. Chaque matin à 9 h
  (`ARCA_PATRIMOINE_ALERTE_PLANIFICATION`), les gestionnaires concernés reçoivent une notification par
  échéance à moins de `ARCA_PATRIMOINE_ALERTE_JOURS` jours (30 par défaut), une seule fois par échéance
  (`patrimoine.alerte_echeance`).
- **Demandes d'intervention** (INF-05, D-22, forme simple) : tout agent fait `POST /api/patrimoine/interventions`
  sur un bien qui lui est confié ou confié à son entité (`bienId`, le domaine en découle), ou sans bien en
  choisissant le domaine (`INFORMATIQUE` ou `LOGISTIQUE`). Les gestionnaires du domaine sont prévenus et
  voient leur file (`GET /api/patrimoine/interventions`, à traiter d'abord, urgentes en tête). Cycle :
  `OUVERTE` → `.../prise-en-charge` → `EN_COURS` → `.../resolution` (texte obligatoire) → `RESOLUE` ; le
  demandeur est prévenu à chaque étape et retrouve ses demandes sur `GET /api/patrimoine/mes-interventions`.
  Il retire une demande encore ouverte ; le gestionnaire peut l'annuler avec un motif.
- **Maintenances** (INF-06) : `POST /api/patrimoine/biens/{id}/maintenances` (préventive ou corrective,
  prestataire facultatif, coût, demande liée). Une maintenance en cours met le bien `EN_REPARATION` ;
  `POST /api/patrimoine/maintenances/{id}/fin` le remet `EN_SERVICE` quand plus rien n'est en cours.
- **Pièces de rechange** (INF-06, décision d'Orelus du 10 déc.) : le gestionnaire du bien les demande
  depuis une maintenance en cours (`POST /api/patrimoine/maintenances/{id}/pieces`, article du catalogue
  du Stock choisi par `GET /api/patrimoine/articles?q=`). Le gestionnaire de stock du magasin principal
  est prévenu, voit `GET /api/patrimoine/pieces-a-servir` (`STOCK_GERER`) et sert
  (`POST /api/patrimoine/pieces/{id}/service`, tout ou partie) ou refuse avec un motif
  (`.../refus`), sans validation du chef ni du directeur. Le service passe par `MouvementsStock` : sortie
  inscrite (motif « Maintenance n° … du bien … »), jamais de stock négatif (RG-14), seuil d'alerte
  surveillé. Le demandeur est prévenu.
- **Factures** (D-70, Orelus, 28 déc. 2026), `/api/patrimoine/{biens|licences|maintenances}/{id}/factures`, table
  `patrimoine.facture` (V5_06), mêmes règles que celles du Stock. `GET /api/patrimoine/achats` (page « Factures ») réunit
  les achats et les réparations, `sansFacture=true` ceux dont la facture manque. N'attendent pas de facture : un bien
  sans date d'achat, valeur ni fournisseur (inventaire repris) et une maintenance interne sans coût. Une facture s'ajoute
  aussi à un bien réformé.
- **Import Excel** (INF-10, D-23) : `GET /api/patrimoine/imports/modele` donne le classeur modèle ;
  `POST /api/patrimoine/imports` (multipart `fichier`, `simulation=true` par défaut) vérifie chaque ligne
  puis, avec `simulation=false`, importe **tout ou rien** : une seule erreur et rien n'est créé, le
  rapport donne la ligne Excel et la cause. En-têtes lus sans égard aux accents ni à la casse, avec des
  synonymes courants (« N° d'inventaire », « Emplacement »…). Numéro du fichier conservé, généré s'il est
  vide ; catégorie par code ou libellé, du domaine de l'importateur ; lieu inconnu créé ; « Matricule de
  l'agent » affecte le bien à son dossier RH. Apache POI ; 5 000 lignes au plus.
- **Étiquettes QR** (INF-09, D-24) : le code QR porte le numéro d'inventaire (ZXing, rendu en SVG).
  `GET /api/patrimoine/biens/{id}/qr` (image SVG) ; `POST /api/patrimoine/etiquettes` (`biens` : liste
  d'identifiants, 200 au plus, biens gérés) renvoie la planche à imprimer ; l'impression est tracée.
- **Écrans** (`frontend/src/patrimoine`) : « Mes biens » ouvert à tous (biens confiés, demande
  d'intervention) ; pour les gestionnaires, biens (recherche, fiche, affectation, restitution, réforme,
  maintenance et pièces), demandes d'intervention, logiciels et licences (service informatique et
  lecteurs), échéances, catégories et lieux, import, planche d'étiquettes à imprimer. Le magasinier sert
  les pièces dans Stock › « Pièces de maintenance ».

## Module Véhicules (phase 4, dossier sections 4.6, D-33, D-45, D-46, D-48, D-49, D-51 à D-53)

Schéma `vehicules`, migrations `V4_xx`, paquetage `ht.arca.plateforme.vehicules`.

- **Qui voit quoi** (Orelus, 22 déc.) : la logistique gère le parc (`GESTIONNAIRE_PARC`,
  `VEHICULES_GERER`) et le directeur administratif voit tout. Il n'a pas de rôle à part : c'est le
  directeur dont la portée couvre le **service gestionnaire du parc** (`vehicules.parametres`, fixé par
  le premier véhicule enregistré, modifiable dans les paramètres). Règle dans `ParcService` ;
  l'interface la lit par `GET /api/vehicules/acces`. La DG et l'auditeur interne consultent
  (`VEHICULES_CONSULTER`). Matrice : `vehicules/DroitsParRoleVehiculesTest`.
- **Parc** : `/api/vehicules/parc`. Statuts `EN_SERVICE`, `EN_ENTRETIEN`, `HORS_SERVICE`, `REFORME`. Un
  véhicule ne se supprime pas, il se réforme avec la référence de la décision. Affectation à un agent
  (dossier RH) ou à une entité, une seule en cours ; `BiensAffectesVehicules` bloque la clôture du
  départ RH tant qu'un véhicule n'est pas rendu (RG-26).
- **Kilométrage** (D-48) : il ne baisse jamais, sauf `.../correction-compteur` avec un motif. Relevé au
  retour de chaque mission, à la sortie du garage ou à la main ; rappel si rien depuis un mois.
- **Demandes de véhicule** (D-51 à D-53), `/api/vehicules/demandes` : un chef de service, un directeur ou
  son adjoint demande ; le gestionnaire du parc aussi, pour lui-même ou au nom d'une entité (Orelus, 28 déc.), dont
  le directeur valide alors (sans directeur désigné, la validation finale suffit). `SOUMISE` → `VALIDEE_DIRECTION` → `VALIDEE` → `ATTRIBUEE` → `CLOTUREE`, ou
  `REFUSEE` / `ANNULEE`. La demande d'un directeur ou d'un adjoint est validée d'office pour sa
  direction ; la validation finale revient au directeur administratif, puis la logistique attribue un
  véhicule et un chauffeur. RG-29 : ni véhicule ni chauffeur réservé deux fois ; un véhicule affecté, au
  garage ou trop petit n'est pas proposé (`GET .../demandes/{id}/vehicules` donne la raison).
- **Contrôle au départ et au retour** (Orelus, 29 déc. 2026, V4_20) : le chauffeur, le demandeur ou la logistique répond
  « Bon », « À signaler » (remarque obligatoire) ou « Sans objet » pour dix points (`PointControle`), avec la jauge en
  quarts et 10 photos au plus. `POST .../demandes/{id}/controle-depart`, au plus tôt 24 heures avant le départ ; il
  n'empêche pas le retour s'il manque, mais la fiche dit que la comparaison est impossible. Le contrôle du retour est
  obligatoire et part avec `POST .../demandes/{id}/retour` (`controle`). Un contrôle ne change plus ; son auteur ajoute ou
  retire ses photos le jour même et, pour le départ, avant le retour. Ce qui est à signaler devient un signalement à la
  logistique (`ControlesMission`), sauf s'il est déjà connu et pas encore traité. Un point bon au départ et à signaler au
  retour ressort sur la mission et dans l'onglet Missions du véhicule (`GET .../parc/{id}/controles`).
- **Mes missions** : `GET /api/vehicules/mes-vehicules`, ouvert à tous ; le chauffeur y enregistre le
  retour et l'agent y relève le compteur du véhicule qui lui est confié.
- **Entretiens** (D-45), **pièces changées** (D-46), **documents** (assurance, vignette, plaque, vitres teintées, inspection) : chacun
  peut porter une prochaine échéance. `EcheanceVehicules` prévient chaque matin
  (`ARCA_VEHICULES_ALERTE_PLANIFICATION`) à moins de 500 km ou 15 jours (réglable), 30 jours pour les
  documents, une fois quand l'échéance est proche et une fois quand elle est dépassée.
- **Stock de bons** (Orelus, 23 déc., V4_07), `/api/vehicules/stock-bons` : chaque achat est un paquet de numéros qui se
  suivent, et `bon_numerote` garde une ligne par bon : au stock, remis (dotation), donné (bon du chauffeur) ou perdu.
  Une valeur est suivie dès son premier achat enregistré ; avant, rien ne bloque. Sans numéros saisis, SIGA prend les
  plus anciens. Un bon perdu ne compte plus dans ce qui reste à l'entité. Le contrôle du coffre compare sans rien changer.
- **Enregistrement et réception** (Orelus, 28 déc., V4_17) : l'enregistrement est la porte d'entrée d'un véhicule. Tout usage
  (affectation, mission, carburant, entretien, réparation, accident, papier) porte un `vehicule_id` obligatoire, jamais un
  nom en texte libre. La logistique ou le directeur dont elle relève enregistre (`ParcService.peutEnregistrer`), avec le mode
  d'arrivée, la date, l'état, le compteur et qui a reçu ; ces champs peuvent manquer pour `DEJA_AU_PARC`. Reçu avant sa
  plaque, il porte « ATTENTE » et la fin de son châssis. Papiers de réception : `parc/{id}/reception/fichiers`.
- **Réserve de carburant** (Orelus, 28 déc., V4_15), `/api/vehicules/reserve` : carburant acheté en gros, avec sa facture
  (`RESERVE`). `mouvement_reserve` garde les achats et les contrôles à la jauge (l'écart, avec sa part du prix) ; les
  sorties sont des bons `de_reserve`. Une sortie prend le prix moyen de ce qui reste et ne dépasse jamais le reste : la
  dépense compte une seule fois, sur le véhicule ou la génératrice, et la facture reste celle de l'achat.
  Écart accepté au contrôle (V4_16) : 1 % des gallons sortis en 30 jours plus 5 gallons, réglable par le directeur seul
  (`PUT parametres/reserve`). Les écarts s'additionnent sur 30 jours ; au-dessus, la logistique et ce directeur sont
  prévenus (`ECART_RESERVE`). La règle vient de 40 CFR 280.43(a), 1 % plus 130 gallons par mois : la partie fixe est
  réduite ici, car 130 gallons cacheraient une vraie perte dans une petite citerne.
- **Accidents et pannes** (Orelus, 23 déc., V4_08), `/api/vehicules/incidents` : déclarés par celui qui utilise le
  véhicule (`parc/{id}/incidents`) ou, pour tout le parc, par la logistique et le directeur dont elle relève (Orelus, 28 déc.), avec photos JPEG, PNG ou PDF sur le volume des pièces
  (`StockageFichiers`). Un accident se déclare à l'assurance avant la clôture. La réparation passe par une demande et devient un entretien lié :
  son coût reste là, et `cout` ne porte que les autres frais. Un accident non déclaré ou une panne sans réparation
  apparaît dans les échéances. Un dossier clos ne change plus, sauf s'il est rouvert.
- **Permis des chauffeurs** (Orelus, 23 déc., V4_09), `/api/vehicules/permis` : un permis par agent. La logistique et
  le chauffeur sont prévenus une fois avant l'expiration (délai des papiers) et une fois après. À l'attribution d'une
  mission, un permis absent ou expiré avant le retour est signalé sans bloquer.
- **Coût total** (Orelus, 23 déc.), `CoutsVehicules`, `/api/vehicules/parc/{id}/couts` et tableau du rapport : carburant,
  entretien, pièces, assurance, autres papiers et frais d'accident, chacun compté une fois à sa date. Un papier compte
  au début de sa validité. Le remboursement de l'assurance est montré à part, non déduit.
- **Fréquence des entretiens** (Orelus, 23 déc.), `/api/vehicules/intervalles` et `.../parc/{id}/intervalles` : vidange,
  freins, pneus et batterie, en kilomètres et en mois. La première échéance atteinte compte. Le compte part de la
  dernière opération, ou de l'entrée au parc si elle n'a jamais été faite dans SIGA. Un véhicule peut avoir sa propre
  fréquence. Ce que le garage a fixé (D-45) passe avant. Les valeurs de V4_05 sont des valeurs de départ.
- **Signalements**, `POST .../parc/{id}/signalements` : l'agent à qui le véhicule est confié, le chauffeur en mission ou
  le secrétariat de l'entité signale un bruit, un voyant ou une fuite. Le véhicule passe aussitôt dans la liste à
  entretenir, jusqu'à ce que la logistique dise ce qu'elle a fait. Un problème noté au retour d'une mission crée aussi
  un signalement.
- **Papiers** (Orelus, 23 déc., V4_06) : assurance, vignette, plaque et autorisation de vitres teintées, chacune avec sa
  date d'expiration. Alerte 30 jours avant (réglable). Le rapport et la fiche montrent les papiers expirés et ceux qui
  ne sont pas enregistrés ; l'autorisation de vitres teintées est facultative.
- **Papiers scannés et photo** (Orelus, 23 déc., V4_10) : `documents/{id}/scans` (10 fichiers au plus par papier) et
  `parc/{id}/photo` (une seule, la nouvelle remplace l'ancienne). La logistique ajoute et retire, ceux qui voient le parc
  consultent. `FichiersJoints` écrit sur le volume des pièces, aussi pour les photos d'accident. L'écran allège les
  photos de plus de 2 Mo avant l'envoi.
- **Filtres et directions du rapport** (Orelus, 23 déc.) : `FiltreRapport` (véhicule, type, direction ou service,
  chauffeur, carburant), dans l'adresse de la page, donc aussi à l'impression et dans Excel. `SelectionVehicules` dit à
  qui revient chaque bon, mission ou dépense **à sa date** : l'entité qui a donné le bon, sinon celle à qui le véhicule
  était affecté. Le tableau « Par direction » s'additionne donc sans doublon. Un véhicule confié à un agent compte pour
  l'entité de cet agent. Un chauffeur a ses véhicules, ses missions et les bons retirés à son nom (texte libre comparé
  mot à mot). Les génératrices ne relèvent d'aucune direction.
- **Hors service** (Orelus, 23 déc., V4_11) : la logistique ou le directeur dont elle relève (DAB), avec motif et date. Le
  véhicule n'a plus ni mission ni bon. Une décision du directeur (`hors_service_dab`) ne se lève que par lui, même après
  une réparation.
- **Demandes de réparation** (Orelus, 23 déc., V4_12), `/api/vehicules/reparations` : toute réparation passe par une
  demande, faite par celui qui utilise le véhicule ou par la logistique, une seule ouverte par véhicule. La logistique
  choisit le garage et saisit le devis. Deux montants, réglés par le seul directeur dont elle relève
  (`PUT parametres/reparations`), disent qui accorde : la logistique seule jusqu'au premier, ce directeur (DAB)
  ensuite, puis aussi le DG, ou le DGA qui a sa signature, au-delà du second (`DecisionDirectionGenerale`). Vides, tout passe par le DAB.
  Une demande garde les montants en vigueur à son dépôt. Au garage, elle ouvre un entretien, qu'elle seule termine : le
  coût reste là, et les pièces changées s'ajoutent sans coût. Le retour règle le signalement lié.
- **Consommation anormale** (`ConsommationVehicules`) : les 3 derniers pleins comparés aux précédents du même véhicule,
  sur un an, à partir de 7 bons complets. Écart toléré réglable (25 % au départ). La logistique est prévenue.
- **Pièces changées** (`remplacement_piece`) : batterie, pneu, filtre, freins, courroie, bougie, amortisseur ou
  autre pièce (nom obligatoire), avec quantité, coût et prochaine échéance facultative.
- **Pièces du Stock** : même circuit que pour les biens du Patrimoine, servies par le magasinier dans
  Stock › « Pièces de maintenance ».
- **Distribution des bons** (D-33, précisée par Orelus le 23 déc.), `/api/vehicules/dotations` : chaque mois, la
  logistique remet des bons par valeur à une direction ou un service, à un agent (DG, directeur, chef de
  service) ou à un membre du Conseil, désigné par son nom. Reprise du mois précédent. Une dotation compte à
  partir de sa date de remise. Celles d'avant V4_03 n'ont qu'un nombre de bons, sans valeurs.
- **Bons d'une entité** (`BonsEntiteService`, `GET /api/vehicules/mes-bons`) : le rôle `SECRETAIRE`, le chef de
  service, le directeur et son adjoint (`VEHICULES_BONS_ENTITE`) saisissent les bons donnés au chauffeur, par
  `POST /api/vehicules/bons` avec `directionId`. Le véhicule doit être affecté à l'entité, ou à une entité de la
  même direction au-dessus ou au-dessous d'elle. Le solde se calcule par valeur (bons remis moins bons donnés),
  se reporte d'un mois à l'autre et ne passe jamais sous zéro. Les bons personnels sont seulement affichés.
- **Réception signée des bons** (`SignatureBonsService`, V4_18, Orelus, 28 déc.) : la personne qui reçoit une
  dotation ou des bons pour un véhicule signe, quelle qu'elle soit. Trois façons : dans le cadre à l'écran de celui
  qui remet (`POST .../{dotations|bons}/{id}/signature`, image PNG) ; sur ce même écran avec son propre compte
  (`.../signature/compte`, `ConnexionService.confirmerIdentite` : mot de passe, plus le code si le compte a la double
  authentification ; échecs comptés, aucune session ouverte, mot de passe provisoire refusé) ; depuis sa session
  (`.../confirmation`). Celui qui remet ne signe jamais. `signature_bons` garde le signataire, l'heure, les bons, leurs
  numéros et qui les a remis ; la base refuse de modifier ou de supprimer une signature. Une dotation signée ne change
  plus (`REMISE_SIGNEE`) : d'autres bons le même mois sont une nouvelle dotation. Un bon signé garde ses bons, sa date et
  son chauffeur ; il s'annule avec un motif et sa signature reste. Sans signature, la remise est marquée « À signer ».
- **Signature du dossier RH à la réception des bons** (V4_19, Orelus, 28 déc.) : quand la personne confirme avec un compte,
  SIGA appose la signature de son dossier (copiée dans `signature_bons.image`). À l'écran, celui qui remet voit la signature
  du dossier et la photo (`GET .../signature/modele?agentId=`, consultation tracée) et donne son avis : `CONFORME`, ou
  `A_VERIFIER` avec une raison obligatoire. SIGA ne compare jamais lui-même. `A_VERIFIER` marque la remise « Signature à
  vérifier » et prévient le directeur dont relève la logistique. Sans signature au dossier, aucun avis n'est demandé.
- **Personnes nommées** : chauffeur d'un bon et d'un accident, choisis dans les dossiers RH (`ChoixPersonne`) ; le nom
  libre est réservé à une personne sans dossier du personnel. Les anciens noms restent affichés.
- **Bons** (Orelus, 22 déc.),
  `/api/vehicules/bons`, numéro `BC-2026-0001` sans trou ; un bon s'annule avec un motif, il ne se
  supprime pas.
  - Véhicule (`vehiculeId`) : des bons de valeur fixe, 250, 500, 1 000, 2 500, 5 000 ou 10 000 gourdes
    (`CarburantService.VALEURS` et `VALEURS_BONS` dans l'interface). `coupures` donne le nombre remis par
    valeur, le serveur calcule le montant. Gallons et kilométrage sont **obligatoires au retour du
    chauffeur** (Orelus, 23 déc.) : `POST .../bons/{id}/retour`, s'ils n'étaient pas connus à la remise. Tant
    qu'ils manquent, le véhicule ne reçoit pas d'autre bon (`RETOUR_A_SAISIR`). Le kilométrage fait avancer
    le compteur et ne se modifie plus ensuite. Le carburant doit être celui du véhicule.
  - Plein payé à la station, sans bons (`achatDirect`, V4_14, Orelus, 28 déc.) : montant libre, gallons et kilométrage
    obligatoires, saisi par la logistique seule. Il a sa facture (`PLEIN`) et compte dans le coût, la consommation et
    le rapport, à part des bons remis.
  - Pris dans la réserve (`deReserve`) : pour un véhicule ou une génératrice, au prix moyen des achats.
  - Génératrice (`bienId`) : montant libre et gallons obligatoires. Une génératrice est un **bien du
    Patrimoine** de la catégorie `GEN` (V5_05) : elle n'est pas ressaisie ici.
- **Rapport** (Orelus, 23 déc.), `GET /api/vehicules/rapport?du=&au=` et `.../rapport/excel`, pour ceux qui
  consultent le parc, sur 3 ans au plus : par véhicule, entité, personne, génératrice et mois, en gallons et en
  montant ; véhicules qui demandent un service (situation du jour) ; pièces changées, celles du Stock comprises.
  Les bons annulés ne comptent pas et chaque total dit combien de bons n'ont pas leurs gallons.
- **Factures** (Orelus, 28 déc. 2026 : garder les factures de tous les achats et réparations, chaque module gérant ses
  propres achats) : page « Factures », `FactureService`, table `vehicules.facture` (V4_13). Elle réunit l'achat des
  véhicules, les paquets de bons, les pleins payés sans bons, le carburant de la réserve, le carburant des génératrices, les entretiens, les pièces, les papiers payants, les
  frais d'accident et les réparations, et montre ceux dont la facture manque. Les bons donnés pour un véhicule n'ont pas
  de facture à eux : c'est celle du paquet. La facture d'une réparation reste jointe à sa demande (`fichier_reparation`).
  La logistique joint, ceux qui voient le parc consultent. Une facture ne se retire que le jour de son ajout
  (`FACTURE_CONSERVEE`) et un achat qui en a une ne se supprime plus (`FACTURE_ENREGISTREE`). Les fichiers sont dans le
  répertoire `arca.fichiers`, sous `vehicules/factures` : à inclure dans la sauvegarde du serveur.
- **Écrans** : `frontend/src/vehicules`, menu « Véhicules ».

## Module Évaluation du personnel

Schéma `evaluation`, migrations `V8_xx`, paquetage `ht.arca.plateforme.evaluation`. Évaluation annuelle
prévue par le décret du 17 mai 2005 (art. 71 à 75). Le module lit les dossiers du module RH ; RH ne
dépend pas de lui.

- **Questionnaires** (`/api/evaluations/questionnaires`) : questions rangées sous les quatre critères de
  l'article 72 (connaissances professionnelles, efficacité, organisation et méthode, qualités dans
  l'exécution du service) et une rubrique « Bilan et entretien ». Réponse : note de 1 à 5, texte ou
  oui/non ; répond l'agent, le supérieur ou les deux. `V8_01` fournit un modèle de départ, **proposé et à
  valider par la DRH**. Les questions sont recopiées dans chaque évaluation à sa création : modifier un
  questionnaire ne change pas les évaluations déjà ouvertes.
- **Campagnes** (`/api/evaluations/campagnes`) : brouillon, ouverte, close. L'ouverture crée une évaluation
  par agent en activité des statuts d'emploi choisis (une seule par agent et par exercice) ; la relancer
  ajoute les agents arrivés depuis.
- **Évaluateur** : le supérieur immédiat, soit le responsable de l'entité de l'agent dans l'organigramme,
  sinon celui de l'entité au-dessus. La DRH en désigne un autre au besoin (poste vacant, intérim).
- **Circuit** : `A_REMPLIR` (l'agent répond), `A_EVALUER` (le supérieur mène l'entretien, note et signe),
  `A_SIGNER` (l'agent prend connaissance, ajoute ses observations et signe), `CLOTUREE`. Passé la date
  limite, ou si l'agent n'a pas de compte, le supérieur évalue sans ses réponses ; la DRH constate alors
  la prise de connaissance sur papier. La DRH peut renvoyer une évaluation au supérieur avec un motif.
  Signatures : mot de passe ou code à 6 chiffres, comme pour les congés.
- **Questions du supérieur** : il ajoute ses propres questions à un subordonné, ou à tous ceux de la
  campagne qui n'ont pas encore répondu.
- **Confidentialité** : une évaluation n'est vue que par l'agent, son évaluateur et la DRH
  (`EVALUATION_CONSULTER`) ; ni la DG, ni l'auditeur, ni l'administrateur. Les réponses de l'agent restent
  cachées jusqu'à l'envoi, celles du supérieur jusqu'à la remise. Nul n'agit comme DRH sur sa propre
  évaluation. `EVALUATION_GERER` : DRH et chef de service RH ; `EVALUATION_SUPPRIMER` : DRH seulement.
- **Résultats** : la note est la moyenne des notes du supérieur. Trois exercices négatifs de suite
  (art. 75) lèvent une alerte sur l'accueil de la DRH, sans aucune suite automatique.
- **Écrans** (`frontend/src/evaluation`), menu « Évaluation du personnel » : « Mes évaluations » pour tous,
  « Campagnes » et « Questionnaires » pour la DRH, fiche individuelle à imprimer (art. 71.2).
