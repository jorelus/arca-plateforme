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
     (8 caractères au moins, une lettre et un chiffre).
   `ARCA_CLE_CHIFFREMENT` est générée par Render : ne plus la changer ensuite, sinon les
   applications d'authentification déjà enregistrées ne fonctionnent plus.
3. Attendre la fin du déploiement, puis vérifier
   `https://arca-plateforme-api.onrender.com/actuator/health` → `{"status":"UP"}`.

Si Render attribue une autre adresse (nom déjà pris), la reporter dans `frontend/vercel.json`.

Chaque fusion dans `main` redéploie le backend.

## 3. Interface sur Vercel

1. Sur <https://vercel.com/new>, importer le dépôt `arca-plateforme`.
2. **Root Directory** : `frontend`. Vercel détecte Vite ; aucune variable d'environnement.
3. Déployer. Chaque fusion dans `main` redéploie l'interface, et chaque PR reçoit une adresse
   d'aperçu (qui utilise le même backend).

## 4. Première connexion

Ouvrir l'adresse Vercel et se connecter avec `admin` et le mot de passe provisoire.
La plateforme demande un nouveau mot de passe, puis l'enregistrement d'une application
d'authentification (Google Authenticator ou équivalent, D-18). Créer ensuite les directions,
services et comptes de démonstration depuis l'administration.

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
`admin` est recréé avec le mot de passe provisoire.
