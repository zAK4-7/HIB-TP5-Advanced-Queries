# TP5 — Requêtes avancées avec JPA

Application de gestion de salles : salles disponibles par créneau (JPQL), recherche multi-critères dynamique (Criteria API) et pagination côté serveur.

## Résultat d'exécution

```
=== 1. Rooms available on 2024-06-01T09:00 -> 2024-06-01T11:00 ===
  - Labo Reseaux (capacity 18, building B)
  - TD 2 (capacity 25, building B)
  - TP Java (capacity 22, building A)

=== 2. Dynamic search: name contains 'a', capacity >= 20 ===
  Page 1/1 (1 elements, 2 per page)
  - TP Java (22)

=== 3. Pagination walk over all rooms, 2 per page ===
  Page 1/3 (5 elements, 2 per page) -> [Amphi A, Labo Reseaux]
  Page 2/3 (5 elements, 2 per page) -> [TD 1, TD 2]
  Page 3/3 (5 elements, 2 per page) -> [TP Java]

=== 4. Building filter (A) vs building filter (B) ===
  A: [Amphi A, TD 1, TP Java]
  B: [Labo Reseaux, TD 2]
```

La requête de disponibilité exclut bien **Amphi A** (réservée 9-11) et **TD 1** (réservée 10-12), et conserve **TD 2** (réservée 14-16, hors créneau).

## Structure

```
src/main/java/com/example/
├── model/          Salle, Reservation
├── repository/     SalleRepository + implémentation JPQL / Criteria
├── service/        SalleService + logique métier
├── util/           PaginationResult<T>
└── App.java        démonstration Java SE
src/main/resources/META-INF/persistence.xml
```

## Points techniques

**Chevauchement de créneaux** — deux intervalles se chevauchent si `debut < r.fin AND fin > r.debut` :

```java
SELECT s FROM Salle s WHERE s.id NOT IN (
    SELECT r.salle.id FROM Reservation r
    WHERE :debut < r.fin AND :fin > r.debut
) ORDER BY s.nom
```

**Recherche dynamique** — une liste de `Predicate` construite conditionnellement, avec une sous-requête pour la disponibilité :

```java
if (nom != null && !nom.isBlank())
    predicates.add(cb.like(cb.lower(salle.get("nom")), "%" + nom.toLowerCase() + "%"));
if (capaciteMin != null)
    predicates.add(cb.greaterThanOrEqualTo(salle.get("capacite"), capaciteMin));
```

**Pagination** — `setFirstResult((page - 1) * size)` et `setMaxResults(size)`, avec une requête de comptage qui **réutilise les mêmes prédicats** (méthode `buildPredicates` partagée) pour éviter les incohérences entre page et total.

## Installation

```bash
mvn clean test        # 17 tests
mvn exec:java         # exécute App et affiche la démonstration
```

Aucune base externe : H2 en mémoire via `persistence.xml`.

## Tests (17)

| Catégorie | Couverture |
|---|---|
| JPQL disponibilité | aucune réservation, salle réservée exclue, chevauchement, créneau adjacent non bloquant, chevauchement partiel, créneau invalide |
| Criteria | nom partiel insensible à la casse, capacité minimale, bâtiment, critères combinés (avec et sans résultat), exclusion des salles occupées, aucun critère |
| Pagination | découpage, absence de doublon entre pages, calcul de `totalPages`, page au-delà de la fin |

## Points durs rencontrés

- **Le TP utilise `javax.persistence` 2.2 + Hibernate 5.4.30**, qui ne compile pas sur JDK 17 (modules JAXB supprimés). Le projet utilise **Jakarta Persistence 3.1 + Hibernate 6.5**, avec un code JPA identique — seuls les imports changent. C'est documenté dans le `pom.xml`.
- **`persistence.xml` doit lister les entités explicitement** : sans `exclude-unlisted-classes`, Hibernate scanne le classpath et échoue sur les dépendances de test.
- **La requête de comptage doit réutiliser les mêmes prédicats** que la requête de données, sinon `totalPages` ne correspond pas au contenu réel. D'où l'extraction de `buildPredicates`.
- **Un créneau adjacent ne doit pas bloquer** : une réservation 10-12 n'empêche pas de réserver 12-14. Le test `adjacentSlotIsNotAnOverlap` verrouille cette règle, et une comparaison stricte (`<`, `>`) plutôt que `<=`/`>=` est indispensable.
- **`page` invalide** (0 ou négatif) provoquerait un `setFirstResult` négatif et une exception Hibernate : le repository normalise `page < 1` en `1` et `size < 1` en `10`.
- **Un test initialement faux** attendait 1 résultat pour « bâtiment A ET capacité ≥ 30 » alors que `TD 1` a exactement 30 places. Corrigé en 2 résultats + ajout d'un test « aucun résultat » sur le bâtiment B.
