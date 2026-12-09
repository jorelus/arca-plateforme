# Plateforme de gestion interne – ARCA

Plateforme interne de l'Autorité de Régulation et de Contrôle des Assurances (ARCA).
Monolithe modulaire : un socle commun (organigramme, comptes, rôles, audit, notifications)
et des modules métier (certificats d'agrément, stock, véhicules, patrimoine et équipements,
ressources humaines, archives).

La conception de référence est le *Dossier de conception – Plateforme de gestion interne ARCA*
(v0.9). Les références D-xx, SOC-xx, RG-xx et ENF-xx citées dans le code renvoient à ce dossier.

## Organisation du dépôt

| Dossier | Contenu |
|---|---|
| `backend/` | Application Spring Boot (Java 21), migrations Flyway, tests |
| `frontend/` | Interface React (Vite, TypeScript) |
| `docs/` | Notes de développement |
| `outils/` | Scripts d'appoint (initialisation de la base locale) |

## Démarrage rapide

Prérequis : Java 21, Node.js 22, Docker (ou PostgreSQL 16 installé localement).

```bash
docker compose up -d                 # base PostgreSQL de développement
cd backend && ./mvnw spring-boot:run # API sur http://localhost:8080
cd frontend && npm install && npm run dev   # interface sur http://localhost:5173
```

Voir [docs/developpement.md](docs/developpement.md) pour les conventions et les tests.
