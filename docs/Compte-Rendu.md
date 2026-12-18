# Compte Rendu — HAI704I TP4 gRPC

**Université / UE :** Faculté des Sciences (Montpellier) — HAI704I Architectures logicielles distribuées  
**Enseignant :** Bachar Rima  
**Année universitaire :** 2026–2027  
**Auteur :** Jean-Marie Aurélien SILGA  
**Dépôt Git :** https://github.com/Aurelien01codeur/HAI704I-TP4-gRPC

## 1. Introduction et démarche
Système de réservation hôtelière distribué en **Java 17**, **Maven 3.9**, **gRPC / Protobuf** et **Spring Boot 4.1.3**, structuré en réacteur multi-modules (`contrats`, `hotel`, `agence`, `comparateur`). L'objectif du TP4 (périmètre A0–A7) est de séparer strictement les contrats, l'authentification partenaire, la persistance idempotente, la résilience réseau (deadlines, pool de canaux, traduction d'incidents, streaming serveur), l'agrégation multi-agences et l'évolution compatible des schémas.

## 2. Étape A0 — Mise en route et comparaison
- **Environnement vérifié :** JDK 17, Maven 3.9.6, Git 2.43.0.
- **Repli local :** `grpcbin.in:443` non résolu sur le poste ; validation effectuée sur `bonjour-grpc` (`releves/A0-bonjour-grpc.txt`) :
  - Appel unaire (`Ada`, `Grace`) : `OK`.
  - Flux serveur : réception séquentielle complète.
  - Refus typé (prénom vide) : `INVALID_ARGUMENT -- le prénom est obligatoire`.
- **Comparaison rapide (SOAP / REST / gRPC) :**
  - **gRPC / Protobuf :** contrat binaire typé, HTTP/2, streaming natif, deadlines et codes d'erreur normalisés ; moins lisible directement qu'un JSON REST.
  - **REST / JSON :** outillage universel et lisibilité immédiate, mais contrat moins strict sans schéma imposé et streaming applicatif plus lourd.
  - **SOAP / XML :** contrats formels (WSDL/XSD), mais verbosité élevée et latence/surcharge supérieures.

## 3. Contrat A1 et décisions clés
- **Paquets :** Protobuf `hai704i.hotel.v1` ; Java engendré `fr.umontpellier.hai704i.hotel.contrat.v1` (`java_multiple_files = true`).
- **Modes de communication :** appels unaires pour recherche, consultation, création et annulation ; flux serveur pour `TelechargerPhoto` (découpage en morceaux binaires typés).
- **Messages dédiés :** chaque RPC possède sa requête et sa réponse afin de limiter le couplage.
- **Types retenus :**
  - Prix : `Montant` (`int64 centimes`, `string devise`).
  - Dates / séjour : `Sejour` (`date_arrivee`, `date_depart` en ISO-8601 `YYYY-MM-DD`, `personnes`).
  - Présence explicite : `optional int64 prix_max_centimes`.
  - Photo : flux binaire (`bytes contenu`, `type_media`, `index`, `dernier`) hors de la recherche liste.
- **Exclus des messages :** identité/secret d'agence, prix de base interne de l'hôtel, entités JPA et données de paiement.

### A1.2.1 — Métadonnées de transport
| Clé métadonnée | Rôle | Justification |
| --- | --- | --- |
| `x-agence-id` | Identifiant de l'agence partenaire | Associer l'appel à un tarif partenaire et vérifier l'appartenance |
| `x-agence-secret` | Secret partagé (hors dépôt) | Authentifier l'appelant sans exposer le secret dans le corps Protobuf |

### A1.2.2 — Statuts gRPC côté hôtel
| Situation réelle | Statut gRPC | Réaction attendue du client |
| --- | --- | --- |
| Identité ou secret absent/invalide | `UNAUTHENTICATED` | Ne pas réessayer ; corriger la configuration |
| Agence connue mais non autorisée pour l'RPC | `PERMISSION_DENIED` | Ne pas réessayer ; signaler le refus d'autorisation |
| Dates incohérentes, séjour ou `id_requete` invalide | `INVALID_ARGUMENT` | Corriger la requête avant tout envoi |
| Offre ou réservation introuvable | `NOT_FOUND` | Ne pas réessayer ; informer de l'absence |
| Chambre indisponible / chevauchement de nuits | `FAILED_PRECONDITION` | Ne pas réessayer sur le même créneau |
| Délai expiré / hôtel injoignable | `DEADLINE_EXCEEDED` / `UNAVAILABLE` | Isoler l'incident ; rejeu prudent uniquement si `id_requete` est portée |

### A1.2.3 — Rejeu idempotent des réservations
Chaque création de réservation porte `id_requete` associée à l'agence. L'hôtel persiste `(code_agence, id_requete)` en JPA/H2 (`ReservationRepository`) : un rejeu identique restitue la référence existante sans modifier la disponibilité ni créer de doublon.

- **Écart Maven constaté :** `io.github.ascopes:protobuf-maven-plugin:5.1.12` nécessitait l'héritage du parent multi-modules Spring Boot `4.1.3` (`pom.xml` racine).

## 4. Implémentation et relevés (A2–A7)
- **A2 (hôtel gRPC) :** module `tp4-hotel` sur ports configurables (`9091`, `9092`), réflexion activée, `TelechargerPhoto` en flux binaire (`photos/chambre-standard.png`).
- **A3 (sécurité & persistance JPA/H2) :** `AgenceAuthInterceptor` (`UNAUTHENTICATED`), contrôle d'écriture (`PERMISSION_DENIED`), vérification de chevauchement (`existsChevauchement`), idempotence (`findByCodeAgenceAndIdRequete`), trace archivée dans `releves/A3-hotel-persistance-auth.txt`.
- **A4–A5 (agence, résilience & flux) :** `HotelClientPool` (un canal par hôtel, `withDeadlineAfter`, `traduireErreur`, fermeture `@PreDestroy`), `agence.proto`, flux `EvenementRecherche` (`offre` / `incident`), vérification `Context.current().isCancelled()`, routage d'annulation via `indexHotelsParReference`, trace archivée dans `releves/A4-agence-resilience.txt`.
- **A6 (comparateur multi-agences) :** module `tp4-comparateur` rattaché au parent, `ComparateurClient` (flux parallèle, classement par prix), `ComparateurCli` sans logique gRPC ni statuts, test `ComparateurInProcessTest` sur canal en mémoire. Correctif multi-modules : ajout de `<classifier>exec</classifier>` sur `spring-boot-maven-plugin` (`hotel/pom.xml` et `agence/pom.xml`) pour éviter le masquage des classes lors du `testCompile` dépendant.
- **A7 (évolution du contrat) :** ajout de `optional bool petit_dejeuner_inclus = 10;` sur `OffreResume` dans `hotel.proto`, reconstruction ciblée de `contrats` et `hotel` sans casser `agence`, analyse des cas cassants (changement de tag ou de type) dans `releves/A7-evolution-contrat.txt`.

## 5. Synthèse et regard critique
- **Points solides :** séparation nette des contrats, authentification hors payload, idempotence JPA, isolation des pannes d'hôtels en `EvenementRecherche`, couverture de test en mémoire sur `tp4-comparateur`.
- **Limites identifiées :**
  1. `indexHotelsParReference` est conservé en mémoire dans `AgenceGrpcService` (perdu au redémarrage de l'agence, avec repli sur le préfixe de référence si présent).
  2. L'interrogation des hôtels dans `AgenceGrpcService` est séquentielle (acceptable avec des deadlines courtes, mais plus sensible à la latence cumulée qu'un éventail parallèle borné).
  3. Les violations de contrainte d'unicité concurrentes côté base gagneraient à être explicitement interceptées pour éviter tout repli générique en `UNKNOWN`.
- **Reste à faire avant remise :** renseigner `video_demo` dans `liens.txt` après capture vidéo et vérifier l'export PDF final.

## 6. Usage des outils d'intelligence artificielle générative
- **Outil utilisé :** assistant conversationnel IA (appui méthodologique, relecture de commandes, structuration documentaire).
- **Vérification :** commandes, compilations Maven, tests JUnit et relevés exécutés et vérifiés localement sur le poste ; le code métier et les explications restent sous responsabilité de l'auteur.

## 7. Références
- Sujet `HAI704I_TP4_gRPC_2026-2027.pdf` et annexes 1 & 2.
- Relevés : `releves/A0-bonjour-grpc.txt`, `releves/A3-hotel-persistance-auth.txt`, `releves/A4-agence-resilience.txt`, `releves/A7-evolution-contrat.txt`.
