# Guide de développement

## Architecture

Une seule application Spring Boot, une seule base PostgreSQL, une interface React
(dossier de conception, section 8).

- Un paquetage Java par module sous `ht.arca.plateforme` : `socle`, puis `agrement`, `stock`,
  `vehicules`, `patrimoine`, `rh`, `archives`. Le paquetage `commun` ne contient que de la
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
  `V5_xx` patrimoine, `V6_xx` rh, `V7_xx` archives.
- Une migration publiée ne se modifie jamais : on en ajoute une nouvelle.
- Dates en `timestamptz`, stockées en UTC et affichées à l'heure d'Haïti (ENF-07).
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
- Commits courts et explicites ; une demande de fusion par sujet.
- Toute règle de gestion (RG-xx) a au moins un test automatisé.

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
  Implantation : `departement` (les dix départements d'Haïti) et `localite`, facultatifs ; vides,
  l'entité suit celle de son rattachement (`Direction.departementEffectif()`). Prévu pour de futures
  directions régionales ; le cloisonnement reste celui de l'arbre.
- Circuits de validation : quand une règle vise « le directeur », prendre le responsable de
  `OrganigrammeService.entiteDeRangDirection(directionId)`, qui renvoie la direction ou l'unité
  dont relève un service ou une section (le coordonnateur pour une unité).
- Comptes : `GET/POST /api/utilisateurs`, `GET/PUT /api/utilisateurs/{id}`, puis
  `/mot-de-passe-provisoire`, `/deverrouillage`, `/double-authentification/reinitialisation`, `/statut`.
  Le mot de passe provisoire n'est renvoyé qu'une fois, dans la réponse, jamais journalisé.
- Rôles d'un compte : `POST /api/utilisateurs/{id}/roles`, `PUT .../roles/{a}/date-fin`,
  `POST .../roles/{a}/retrait` (retrait immédiat, l'attribution reste dans l'historique).
- Rôles : `GET/POST /api/roles`, `PUT /api/roles/{id}`, `GET /api/permissions`.
- Garde-fou : aucune opération ne peut laisser la plateforme sans administrateur actif.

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
