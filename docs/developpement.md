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

| Variable | Défaut (développement) |
|---|---|
| `ARCA_DB_URL` | `jdbc:postgresql://localhost:5432/arca` |
| `ARCA_DB_USER` / `ARCA_DB_PASSWORD` | `arca` / `arca` |
| `ARCA_PORT` | `8080` |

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
