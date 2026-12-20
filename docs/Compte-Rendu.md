# Compte rendu — TP 4 : Services gRPC

- **Université :** Université de Montpellier — Master 1 Génie Logiciel (parcours GL)
- **UE :** HAI704I — Architectures logicielles distribuées (2026–2027, resp. Bachar Rima)
- **Date :** 20 décembre 2026
- **Étudiant :** SILGA Jean-Marie Aurélien (22619832, `jean-marie.silga@etu.umontpellier.fr`, travail individuel)
- **Dépôt GitHub :** https://github.com/Aurelien01codeur/HAI704I-TP4-gRPC
- **Vidéo de démonstration :** https://drive.google.com/file/d/1skbfPBKjDBZJHKYploUHVwVX8cTq4O5G/view?usp=sharing

## Table des matières
1. Introduction et démarche
2. Étape A0 — Mise en route et comparaison (gRPC, REST, SOAP)
3. Contrat A1 — Conception, tableaux et écarts à l'implémentation
4. Étapes A2–A6 — Architecture, flux, résilience, persistance et CLI
5. Étape A7 — Évolution du contrat et compatibilité
6. Relevés commentés (A0, A3, A4, A7) et tests automatisés
7. Extraits et justifications de code
8. Parties bonus (B, C, D, E)
9. Synthèse, limites et regard critique
10. Usage des outils d'IA générative
11. Références

## 1. Introduction et démarche
Reconstruction en **gRPC** de l'application de réservation hôtelière multi-processus (`contrats`, `hotel`, `agence`, `comparateur`) en Java 17, Maven 3.9+, Spring Boot 4.1.3, gRPC 1.84.1, Protobuf 4.36.2 et JPA/H2. Chaque niveau ne communique qu'avec le niveau inférieur via des contrats `.proto` distincts.

## 2. Étape A0 — Mise en route et comparaison
- **Repli local (`bonjour-grpc`, à la place de `grpcb.in:443`) :** validation sur `hai704i.bonjour.v1` (`java_multiple_files = true`, `java_package = "hai704i.bonjour.contrat"`, service `Accueil`, compilation `test-compile: OK`). Appels unaires et flux serveur vérifiés (`Ada` → 3 messages, `Grace` → 2 messages), rejet `INVALID_ARGUMENT` (`le prénom est obligatoire`) sur prénom vide (`releves/A0-bonjour-grpc.txt`).
- **Conduite des statuts observés :** `INVALID_ARGUMENT` (corriger la requête), `NOT_FOUND` (ressource/identifiant absent, ne pas réessayer), `UNAVAILABLE` (serveur arrêté/injoignable, délai borné / repli / réessai prudent).
- **Comparaison :** gRPC (contrat Protobuf strict, HTTP/2, streaming, statut unique par appel) vs REST (ressources JSON, codes HTTP) vs SOAP/WSDL (contrats XML plus verbeux).
- **Transport vs service :** la réflexion expose services et types ; une coupure canal ou TLS relève du transport, tandis que les statuts gRPC qualifient l'exécution de l'appel.

## 3. Contrat A1 — Conception, tableaux et écarts à l'implémentation
- **Fichiers & paquets (hors `target/`) :**
  - `contrats/src/main/proto/hai704i/hotel/v1/hotel.proto` (`HotelService`, `fr.umontpellier.hai704i.hotel.contrat.v1`, `java_multiple_files = true`, 6 RPC dont `PublierDisponibilitesSaison` en flux client et `TelechargerPhoto` en flux serveur).
  - `agence/src/main/proto/hai704i/agence/v1/agence.proto` (`AgenceService`, `fr.umontpellier.hai704i.agence.contrat.v1`, 5 RPC, `oneof evenement` dans `EvenementRecherche`, `optional int64 prix_max_centimes = 5`).
- **Avant implémentation vs ajustements constatés :** conception initiale centrée sur messages dédiés par RPC (sans secrets, paiements ni entités JPA) ; ajout en cours de TP de `optional bool petit_dejeuner_inclus = 10` sur `OffreResume` (A7) et de `PublierDisponibilitesSaison` (Bonus B, `DisponibiliteSaisonItem.tarif_centimes` sans `devise` explicite, d'où l'écart avec la capture `A7` du 19 déc. à 5 RPC).
- **Règles de contrat A1 :** un couple requête/réponse dédié par RPC évite le couplage entre opérations ; les données sensibles (secrets, paiements, entités JPA) restent hors messages ; la présence explicite (`optional`) distingue l'absence d'une valeur par défaut.
- **Quatre décisions explicites (sujet § 4.1.5) :**
  1. **Prix, dates, photo :** `Montant` en `int64` centimes + `devise` (évite les flottants), dates ISO-8601 `YYYY-MM-DD`, photo en flux binaire `bytes` (`MorceauPhoto` / `TelechargerPhoto`) pour ne pas alourdir les recherches (malgré l'affichage base64 dans Postman).
  2. **Statuts de refus :** chaque cas métier/transport a un statut distinct (`UNAUTHENTICATED`, `PERMISSION_DENIED`, `INVALID_ARGUMENT`, `NOT_FOUND`, `FAILED_PRECONDITION`, `DEADLINE_EXCEEDED`/`UNAVAILABLE`) afin de ne jamais masquer un refus en panne ou l'inverse.
  3. **Rejeu sans doublon :** clé `(code_agence, id_requete)` persistée en JPA/H2 (`findByCodeAgenceAndIdRequete`) et index concurrent côté agence (`ConcurrentHashMap`).
  4. **Apport du flux serveur :** `AgenceService.RechercherOffres` diffuse chaque offre dès qu'un hôtel répond et signale les incidents (`EvenementRecherche`), sans attendre le plus lent ni bloquer tout l'appel.

| Métadonnée | Rôle | Justification |
| --- | --- | --- |
| `x-agence-id` | Identité de l'agence | Hors charge utile métier |
| `x-agence-secret` | Secret partenaire | Vérifié en amont par intercepteur |
| `x-correlation-id` | Corrélation (Bonus C) | Traçage comparateur → agence → hôtel |

| Situation / Cas | Statut gRPC | Réaction client |
| --- | --- | --- |
| Identifiants absents / invalides | `UNAUTHENTICATED` | Arrêt / correction config, pas de rejeu |
| Réservation d'une autre agence (`annulerReservation`) | `PERMISSION_DENIED` | Refus d'autorisation explicite |
| Paramètres / dates invalides | `INVALID_ARGUMENT` | Corriger la saisie avant nouvel appel |
| Offre / réservation absente | `NOT_FOUND` | Pas de réessai |
| Chevauchement de dates | `FAILED_PRECONDITION` | Pas de réessai aveugle |
| Délai dépassé / hôtel injoignable | `DEADLINE_EXCEEDED` / `UNAVAILABLE` | Isoler l'incident ; rejeu si idempotent |

## 4. Étapes A2–A6 — Architecture, flux, résilience, persistance et CLI
- **Topologie :** `ComparateurCli` / `ComparateurSwingGui` → `Agence` (`9081`, `9082`) → `Hotel` (`9091`, `9092`), sans partage de code métier ni de base H2.
- **Photo & autorisation :** `TelechargerPhoto` relaie `MorceauPhoto` → `MorceauPhotoAgence` jusqu'à un fichier `Path` côté `ComparateurClient` ; `autoriseReservation` (`PERMISSION_DENIED`) distingue l'autorisation de l'authentification (`UNAUTHENTICATED`).
- **Pool et deadlines :** `HotelClientPool` garde un `ManagedChannel` par hôtel, applique `withDeadlineAfter` et traduit les statuts (`REFUS_METIER`, `HOTEL_LENT`, `HOTEL_ARRETE`).
- **Flux et annulation :** `AgenceGrpcService.rechercherOffres` vérifie `Context.current().isCancelled()` et émet `EvenementRecherche` (`offre` ou `incident`).
- **Idempotence JPA/H2 :** `findByCodeAgenceAndIdRequete` évite les doublons au rejeu ; `existsChevauchement` bloque les créneaux `CONFIRMEE` concurrents.
- **Unicité & clés :** contrainte `@UniqueConstraint(columnNames = {"code_agence", "id_requete"})` sur `reservations`, base H2 fichier par hôtel (`jdbc:h2:file:./data/hotel-${HOTEL_CODE:H1};AUTO_SERVER=FALSE`), et clé composite `agence#hotel#offreId` (`lastIndexOf('#')`) pour éviter les collisions.

| Niveau | Ports / Cibles | Persistance / Auth | Frontière |
| --- | --- | --- | --- |
| Hôtels (`H1`, `H2`) | `9091`, `9092` (incidents `9093`, `9099`) | JPA/H2 par hôtel, métadonnées `x-agence-*` | Aucun accès direct agence/comparateur |
| Agences (`AG1`, `AG2`) | `9081`, `9082` | Config/marges propres, `HotelClientPool` | Partage uniquement des `.proto` |
| Comparateur | CLI / GUI (`swing-grpc-io`) | Sans BDD, `ComparateurClient` | Agrégation, tri et incidents |

```text
[Comparateur CLI/GUI] --(flux EvenementRecherche / annulation)--> [Agence AG1:9081 / AG2:9082]
                                                                        |
                                           (pool + withDeadlineAfter 1500ms + x-agence-* + x-correlation-id)
                                                                        v
                                                               [Hôtel H1:9091 / H2:9092] (JPA/H2, incidents 9093/9099)
```

- **Séquence appel unaire (réservation / rejeu) :** `Comparateur` -> `Agence` (`Reserver` + `id_requete`) -> `Hotel` (`AgenceAuthInterceptor` + `CorrelationLogInterceptor` -> `findByCodeAgenceAndIdRequete` / JPA H2).
- **Séquence flux serveur (recherche) :** `Comparateur` -> `Agence` (`RechercherOffres` stream) -> appels parallèles bornés vers `H1`/`H2`/`H_LENT`/`H_ARRETE` -> émissions `EvenementRecherche` au fil de l'eau ; si `Context.current().isCancelled()`, l'agence stoppe l'envoi.

## 5. Étape A7 — Évolution du contrat et compatibilité
- **Compatible :** `optional bool petit_dejeuner_inclus = 10` côté hôtel n'empêche pas une agence antérieure de lire les offres.
- **Cassant :** réutiliser un tag provoque une désynchronisation/corruption silencieuse ; changer un type casse la désérialisation (`INVALID_PROTOCOL_BUFFER`).

## 6. Relevés commentés (A0, A3, A4, A7) et tests automatisés
- `A0-bonjour-grpc.txt` : appel unaire, flux serveur et rejet `INVALID_ARGUMENT` sur prénom vide.
- `A3-hotel-persistance-auth.txt` : commits et vérifications auth, persistance JPA/H2 et idempotence.
- `A4-agence-resilience.txt` : pool de canaux, deadlines, incidents et flux serveur.
- `A7-evolution-contrat.txt` : compatibilité ascendante (`petit_dejeuner_inclus`) vs cas cassants.
- **Tests vérifiés :** `AgenceAuthInterceptorTest`, `ContratEvolutionTest`, `ReservationIdempotencePersistenceTest`, `AgenceResilienceTest`, `HotelClientPoolTest`, `ComparateurInProcessTest`.
- **Preuves datées (19–20 déc. 2026) :** `AgenceAuthInterceptorTest` (`BUILD SUCCESS`, 1/1), `ReservationIdempotencePersistenceTest` (OK), `AgenceResilienceTest` (OK), `ContratEvolutionTest` (OK) et relai photo `A2.3` + build (OK) ; commits tracés `98ffbd8`, `6364bfc`, `1ab76ea` et `e041b96`.
| Relevé | RPC / Cible | Métadonnées | Statut | Lecture critique |
| --- | --- | --- | --- | --- |
| `A0-bonjour-grpc.txt` | `Accueil` (unaire + flux) | Repli local | `OK` / `INVALID_ARGUMENT` | Prénom vide rejeté |
| `A3-hotel-persistance-auth.txt` | `CreerReservation` | `x-agence-id/secret` | `UNAUTHENTICATED` / `OK` | Persistance JPA/H2 + rejeu |
| `A4-agence-resilience.txt` | `RechercherOffres` | `x-correlation-id`, deadline | Flux + incidents | Isolation pannes (voir section 9) |
| `A7-evolution-contrat.txt` | `RechercherOffres` | Auth agence | `OK` / casse copie | `optional` ok ; tags/types cassants |

- **Cycle de vie & tests :** `@PreDestroy` ferme le pool sans `Thread.sleep` ; la CLI reste isolée des types gRPC ; `ComparateurInProcessTest` ne couvre pas tout le routage/flux.

## 7. Extraits et justifications de code
1. **Authentification en amont (`AgenceAuthInterceptor.interceptCall`) :** contrôle `x-agence-id` et `x-agence-secret` hors du service métier, renvoie `Status.UNAUTHENTICATED` en cas d'absence/erreur et propage le partenaire via `PARTENAIRE_CTX` (`Context`).
2. **Canal mutualisé, deadline et typage d'incidents (`HotelClientPool.stubPour` / `traduireErreur`) :** réutilise le `ManagedChannel` par hôtel, propage `x-correlation-id`, borne avec `withDeadlineAfter(props.deadlineMs(), TimeUnit.MILLISECONDS)` et distingue `REFUS_METIER`, `HOTEL_LENT` (`DEADLINE_EXCEEDED`) et `HOTEL_ARRETE` (`UNAVAILABLE`).
3. **Rejeu idempotent et arrêt de flux (`HotelGrpcService` / `ReservationRepository` / `AgenceGrpcService`) :** `findByCodeAgenceAndIdRequete` évite les doublons au rejeu, `existsChevauchement` signale les conflits (`FAILED_PRECONDITION`), et `Context.current().isCancelled()` interrompt l'envoi dès l'annulation appelant. Côté droits, `partenaireCourant(true)` et `annulerReservation` isolent les refus `PERMISSION_DENIED`.
## 8. Parties bonus (B, C, D, E)
- **Bonus B :** `PublierDisponibilitesSaison` (flux client) côté `HotelGrpcService` et `HotelClientPool` avec contrôle des valeurs négatives et fin de flux.
- **Bonus C :** `CorrelationLogInterceptor` (`x-correlation-id`) et propagation de deadline.
- **Bonus D :** TLS opt-in (`HOTEL_TLS_ENABLED=false` par défaut, `PKCS12` / `SslContext`, aucune clé privée versionnée).
- **Bonus E :** `ComparateurSwingGui` réutilisant `ComparateurClient` sur `swing-grpc-io`, sans appel gRPC dans les listeners.

## 9. Synthèse, limites et regard critique
| Décision | Option retenue | Alternative écartée / écart TP 3 |
| --- | --- | --- |
| Clé d'idempotence | `(code_agence, id_requete)` unique en JPA/H2 | Pas de contrôle d'empreinte SHA-256 du corps (contrairement au TP 3) |
| Canal & transport | `HotelClientPool` (`ManagedChannel` mutualisé + TLS opt-in) | Nouveau canal par appel ou `SimpleClientHttpRequestFactory` |
| Identification offre | Clé `agence#hotel#id` (`lastIndexOf('#')`) | Identifiant nu sujet à collision multi-hôtels |
- **Acquis :** chaîne multi-processus fonctionnelle (`H1`, `H2`, `AG1`, `AG2`, CLI/GUI), double tarification, rejeu idempotent, persistance H2 après redémarrage, tests au vert.
- **Limites réelles :** en démo, `9093` et `9099` ont remonté sous `HOTEL_ARRETE` ; secrets de démo en clair en local ; couverture de test à renforcer sur `rechercherEnFlux()`.
- **Concurrence / photo :** pas de verrou pessimiste explicite autour de `existsChevauchement` ; `TelechargerPhoto` en flux binaire évite le base64 dans les recherches.
- **Pistes :** affiner la classification timeout vs arrêt, ajouter des tests multi-processus et durcir TLS/secrets.

## 10. Usage des outils d'IA générative
Appui ponctuel de **Gemini** (relecture, cadrage technique et cohérence) ; conception, implémentation et validation personnelles :
- **Part personnelle :** conception multi-modules, contrats `.proto`, implémentation Java/JPA/gRPC, tests et exécution locale.
- **Appuis techniques vérifiés :** (1) cadrage `Context`/`Metadata` des intercepteurs (`AgenceAuthInterceptor`, `CorrelationLogInterceptor`), (2) garde-fous de clôture du flux client `PublierDisponibilitesSaison`, (3) diagnostic du classpath `comparateur` et du périmètre des tests `InProcess`, ainsi que la relecture et la cohérence code/relevés/vidéo.
- **Contrôle humain :** chaque point a été relu, testé et vérifié directement dans les sources et via `mvn test`.

## 11. Références
- Sujet `HAI704I_TP4_gRPC_2026-2027.pdf` (Bachar Rima), Annexes 1–2, `bonjour-grpc` et relevés `releves/*.txt`.
- Références techniques : documentation officielle gRPC Java / Protobuf (`proto3`), Spring Boot 4.1.3 (`spring-boot-starter-grpc-server`), Spring Data JPA / H2, 
