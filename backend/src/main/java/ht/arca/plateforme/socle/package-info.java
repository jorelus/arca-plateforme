/**
 * Socle commun : organigramme (directions et services), utilisateurs, rôles et permissions,
 * cloisonnement par direction, authentification, journal d'audit et notifications.
 *
 * <p>Le socle ne dépend d'aucun autre module. Découpage interne :
 * {@code api} (contrôleurs REST), {@code service} (règles métier, transactions),
 * {@code domaine} (entités JPA), {@code depot} (accès aux données).
 */
package ht.arca.plateforme.socle;
