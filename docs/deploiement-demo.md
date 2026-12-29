# Déploiement de démonstration (Render, Vercel, Neon)

Environnement de **développement et de démonstration**, avec des données fictives.
La production reste dans les locaux de l'ARCA.

| Élément | Service | Fichier |
|---|---|---|
| Base PostgreSQL | Neon | — |
| Backend Spring Boot | Render (Docker) | `render.yaml`, `backend/Dockerfile`, profil `demo` |
| Interface React | Vercel | `frontend/vercel.json` |

## Principe

Le navigateur ne parle qu'à Vercel. Vercel sert l'interface et relaie `/api/*` vers Render
(réécriture dans `frontend/vercel.json`). Pour le navigateur, tout vient donc de la même
adresse : le cookie de session (`SameSite=Strict`) et le jeton CSRF fonctionnent comme en local,
sans configuration CORS.

## 1. Base sur Neon

1. Créer un projet sur <https://console.neon.tech> (PostgreSQL 16, région la plus proche :
   *AWS US East*), base `arca`.
2. Ouvrir **Connect**, désactiver **Connection pooling** (Flyway a besoin d'une connexion directe)
   et relever l'hôte, l'utilisateur et le mot de passe.
3. L'URL JDBC prend la forme :
   `jdbc:postgresql://ep-xxxx.us-east-1.aws.neon.tech/arca?sslmode=require`

Les schémas (`socle`, `stock`, ...) et les tables sont créés par Flyway au premier démarrage.

## 2. Backend sur Render

1. Sur <https://dashboard.render.com> : **New > Blueprint**, choisir le dépôt `arca-plateforme`.
   Render lit `render.yaml` et prépare le service `arca-plateforme-api` (offre gratuite).
2. Saisir les valeurs demandées :
   - `ARCA_DB_URL` : l'URL JDBC de Neon ci-dessus ;
   - `ARCA_DB_USER` / `ARCA_DB_PASSWORD` : le compte Neon ;
   - `ARCA_ADMIN_MOT_DE_PASSE_INITIAL` : mot de passe provisoire du compte `admin`
     (8 caractères au moins, une lettre et un chiffre) ;
   - `ARCA_DEMO_MOT_DE_PASSE` : mot de passe provisoire commun des comptes de démonstration
     (même règle). Vide : aucun compte de démonstration n'est créé.
   `ARCA_CLE_CHIFFREMENT` est générée par Render : ne plus la changer ensuite, sinon les
   applications d'authentification déjà enregistrées ne fonctionnent plus.
3. Attendre la fin du déploiement, puis vérifier
   `https://arca-plateforme-api.onrender.com/actuator/health` → `{"status":"UP"}`.

Si Render attribue une autre adresse (nom déjà pris), la reporter dans `frontend/vercel.json`.

Chaque fusion dans `main` redéploie le backend, à condition que l'auto-deploy soit actif : sur
Render, Settings > Build & Deploy > Auto-Deploy = « On Commit ». Sinon, onglet Events : la dernière
version déployée reste ancienne ; corriger le réglage puis Manual Deploy > Deploy latest commit.
Chaque démarrage écrit dans les logs une ligne « Comptes de démonstration : … présent(s) sur … ».

## 3. Interface sur Vercel

1. Sur <https://vercel.com/new>, importer le dépôt `arca-plateforme`.
2. **Root Directory** : `frontend`. Vercel détecte Vite ; aucune variable d'environnement.
3. Déployer. Chaque fusion dans `main` redéploie l'interface, et chaque PR reçoit une adresse
   d'aperçu (qui utilise le même backend).

## 4. Première connexion

Ouvrir l'adresse Vercel et se connecter avec `admin` et le mot de passe provisoire.
La plateforme demande un nouveau mot de passe, puis l'enregistrement d'une application
d'authentification (Google Authenticator ou équivalent, D-18). Aux connexions suivantes, cocher
« Se souvenir de cet appareil pendant 7 jours » à l'étape du code : ce navigateur ne le redemandera
plus pendant 7 jours (le mot de passe, si). Cette case n'existe que sur la démo.

## 5. Comptes de démonstration (un par rôle)

Avec le profil `demo` et `ARCA_DEMO_MOT_DE_PASSE` renseignée, le démarrage crée ce qui manque :
quelques entités marquées « (démo) » dans l'organigramme, puis un compte par rôle, chacun avec ce
seul rôle. Mot de passe provisoire commun, à changer à la première connexion. Le module servi figure
dans le nom affiché (ex. « Gestionnaire de stock (démo Stock) ») et dans la fonction. Au démarrage
suivant, un compte existant ne voit changer que ce nom et cette fonction : son mot de passe et ses
rôles restent ceux qu'on lui a donnés. Ce chargement n'existe pas en production : il est lié au profil `demo` et refusé si un
profil `prod` ou `production` est actif. Le compte `admin` ne reçoit aucun rôle métier.

| Identifiant | Module | Rôle | Portée | Pour essayer |
|---|---|---|---|---|
| `demo.dg` | Direction (tous modules) | Direction générale | toute l'ARCA | lecture seule ; alertes de contrôle des comptes ; accorde les congés |
| `demo.auditeur` | Contrôle (journal, comptes) | Auditeur interne | toute l'ARCA | journal d'audit, comptes, alertes de contrôle |
| `demo.demandeur` | Stock | Demandeur de fournitures | Service comptabilité (démo) | faire une demande |
| `demo.chef` | Stock, Congés et Véhicules | Chef de service | Service comptabilité (démo) | 1re validation des demandes ; avis sur les congés ; demande un véhicule |
| `demo.directeur` | Stock, Congés et Véhicules | Directeur | Direction administrative (démo) | 2e validation des demandes ; avis sur les congés ; voit tout le parc et valide les demandes de véhicule en dernier |
| `demo.magasinier` | Stock | Gestionnaire de stock | Service logistique (démo) | magasin, entrées, service des demandes, inventaires |
| `demo.guichet` | Certificats | Agent au guichet (agréments) | Direction des agréments (démo) | recherche de nom |
| `demo.agent-certificats` | Certificats | Agent habilité Certificats | Direction des agréments (démo) | compagnies, certificats |
| `demo.resp-agrement` | Certificats | Responsable des agréments | Direction des agréments (démo) | tout le module, paramétrage |
| `demo.rh` | RH | Gestionnaire RH | toute l'ARCA (rattaché à la Direction des ressources humaines (démo)) | crée les dossiers et ajoute les pièces ; ses modifications sont des demandes à valider ; contrôle et approbation des congés |
| `demo.chef-rh` | RH | Chef de service RH | toute l'ARCA | crée et modifie les dossiers, valide les demandes de modification |
| `demo.drh` | RH | Directeur des ressources humaines | toute l'ARCA | tout le module RH, seul à supprimer ; paramètres des congés, jours fériés |
| `demo.dga` | Congés | Directeur général adjoint | toute l'ARCA | ce que le DG absent lui délègue : congés et réparations (page Délégation de signature) |
| `demo.informatique` | Patrimoine | Gestionnaire du parc informatique | Service informatique (démo) | matériel informatique : inventaire, affectations, réforme |
| `demo.patrimoine` | Patrimoine | Gestionnaire du patrimoine | Service logistique (démo) | mobilier et équipements non informatiques : inventaire, affectations, réforme |
| `demo.parc` | Véhicules | Gestionnaire du parc de véhicules | Service logistique (démo) | véhicules, demandes (pour lui ou un service), attribution aux missions, entretiens, dotations et bons de carburant |
| `demo.adjoint` | Véhicules | Directeur adjoint | Direction des agréments (démo) | demande un véhicule, sans validation de sa direction |
| `demo.secretaire` | Véhicules | Secrétaire | Direction des agréments (démo) | bons de carburant de sa direction, bons donnés au chauffeur |

Les trois comptes Certificats apparaissent au premier démarrage qui suit l'arrivée du module en
base. Scénario Stock conseillé : `demo.magasinier` crée le magasin pour le Service logistique
(démo) et enregistre une entrée ; `demo.demandeur` fait une demande ; `demo.chef` puis
`demo.directeur` la valident ; `demo.magasinier` la sert. Scénario Congés : `demo.rh` crée un
dossier pour `demo.demandeur` et y relie son compte ; `demo.demandeur` demande un congé ;
`demo.chef` et `demo.directeur` donnent leur avis ; `demo.rh` contrôle et approuve ;
`demo.dg` accorde. Scénario Droits RH : `demo.rh` demande une modification d'un dossier ;
`demo.chef-rh` ou `demo.drh` l'accepte ou la refuse dans « Modifications à valider ». Scénario Véhicules :
`demo.parc` enregistre un véhicule (le parc est alors rattaché au Service logistique (démo)) ;
`demo.chef` ou `demo.adjoint` demande un véhicule ; `demo.directeur` valide ; `demo.parc` attribue le
véhicule, puis le retour est enregistré avec le kilométrage. Un rôle qui exige la double
authentification demande l'enregistrement d'une application à la première connexion.

Pour remettre un compte de démonstration à son état de départ, l'administrateur réinitialise son
mot de passe depuis sa fiche.

## Limites de l'offre gratuite

- Render met le service en veille après 15 minutes sans requête ; le réveil prend environ une
  minute. Avant une démonstration, ouvrir l'adresse `/actuator/health` de Render pour le réveiller.
- Neon met la base en veille après quelques minutes sans activité ; le réveil prend moins d'une
  seconde.
- Le journal d'audit enregistre l'adresse IP transmise par les relais (Vercel puis Render),
  pas toujours celle du poste : sans conséquence pour une démonstration.

## Remettre la démo à zéro

Dans Neon, créer une nouvelle branche vide (ou supprimer puis recréer la base `arca`), mettre à
jour `ARCA_DB_URL` sur Render et redémarrer le service : Flyway recrée les tables et le compte
`admin` et les comptes de démonstration sont recréés avec leurs mots de passe provisoires.
