# Compte Rendu — HAI704I TP4 gRPC

**Université / UE :** Faculté des Sciences (Montpellier) — HAI704I Architectures logicielles distribuées  
**Enseignant :** Bachar Rima  
**Année universitaire :** 2026–2027  
**Auteur :** Jean-Marie Aurélien SILGA  
**Dépôt Git :** https://github.com/Aurelien01codeur/HAI704I-TP4-gRPC

## 1. Introduction et démarche
Système de réservation hôtelière distribué en **Java 17**, **Maven 3.9**, **gRPC / Protobuf** et **Spring Boot 4.1.3**, structuré en réacteur multi-modules (`contrats`, `hotel`, `agence`, `comparateur`). L'audit manuel A0–A7 a vérifié les contrats, l'authentification, la persistance idempotente, la résilience réseau, l'isolation de la CLI, la compilation Maven et la cohérence des relevés.

## 2. Étape A0 — Mise en route et comparaison
- **Environnement vérifié :** JDK 17, Maven 3.9.6, Git 2.43.0.
- **Repli local :** `grpcbin.in:443` non résolu sur le poste ; validation effectuée sur `bonjour-grpc` (`releves/A0-bonjour-grpc.txt`) : appels unaires (`Ada`, `Grace`), flux serveur et refus `INVALID_ARGUMENT -- le prénom est obligatoire`.
- **Hygiène du relevé :** bruit `MissingProjectException` présent en fin de `releves/A0-bonjour-grpc.txt` (à nettoyer avant remise).
- **Comparaison rapide :** gRPC/Protobuf (contrat typé, HTTP/2, streaming, deadlines) vs REST/JSON (lisibilité, schéma moins contraint) vs SOAP/XML (contrats formels, surcharge plus élevée).

## 3. Contrat A1 et décisions clés
- **Paquets :** `hai704i.hotel.v1` -> `fr.umontpellier.hai704i.hotel.contrat.v1` (`java_multiple_files = true`).
- **RPC & types :** unaires pour recherche, consultation, création et annulation ; flux serveur pour `TelechargerPhoto` ; `Montant` en centimes ; `Sejour` en ISO-8601 ; `optional int64 prix_max_centimes`.

### A1.2.1 — Métadonnées de transport
| Clé métadonnée | Rôle | Justification |
| --- | --- | --- |
| `x-agence-id` | Identifiant de l'agence partenaire | Associer l'appel à un tarif partenaire et vérifier l'appartenance |
| `x-agence-secret` | Secret partagé | Authentifier l'appelant hors corps Protobuf (valeurs de démo en clair dans `application.yml` en local, à externaliser en production) |
| `x-correlation-id` | Identifiant de corrélation | Tracer un même appel à travers comparateur, agence et hôtel (Bonus C) |

### A1.2.2 — Statuts gRPC côté hôtel
| Situation réelle | Statut gRPC | Réaction attendue du client |
| --- | --- | --- |
| Identité ou secret absent/invalide | `UNAUTHENTICATED` | Corriger la configuration ; ne pas réessayer |
| Agence non autorisée pour l'RPC | `PERMISSION_DENIED` | Signaler le refus d'autorisation |
| Dates incohérentes / champs manquants | `INVALID_ARGUMENT` | Corriger la requête avant envoi |
| Offre ou réservation introuvable | `NOT_FOUND` | Informer de l'absence |
| Chevauchement de nuits | `FAILED_PRECONDITION` | Ne pas réessayer sur le même créneau |
| Délai expiré / hôtel injoignable | `DEADLINE_EXCEEDED` / `UNAVAILABLE` | Isoler l'incident ; rejeu prudent si `id_requete` est portée |

- **Idempotence :** `creerReservation` vérifie `findByCodeAgenceAndIdRequete` ; `annulerReservation` porte `id_requete` dans le contrat mais repose sur la transition idempotente vers `ANNULEE`.
- **Écart Maven :** héritage du parent Spring Boot `4.1.3` requis pour `protobuf-maven-plugin:5.1.12`.

## 4. Implémentation, tests et relevés (A2–A7)
- **A2 (hôtel) :** `tp4-hotel` (ports configurables `9091`/`9092`, réflexion activée) ; `telechargerPhoto` charge l'image complète en mémoire (`readAllBytes()`) avant découpage en blocs de 4096 octets.
- **A3 (sécurité & persistance) :** `AgenceAuthInterceptor`, `existsChevauchement` filtrant `statut = 'CONFIRMEE'` sur intervalles stricts, trace dans `releves/A3-hotel-persistance-auth.txt`.
- **A4–A5 (agence) :** `HotelClientPool` (canal par hôtel, `withDeadlineAfter`, `traduireErreur`, `@PreDestroy`), `agence.proto` (`ChercherOffresRequest` à champs aplatis), flux `EvenementRecherche`, `Context.current().isCancelled()`, trace dans `releves/A4-agence-resilience.txt`.
- **A6 (comparateur) :** `ComparateurCli` découplé de gRPC et des contrats ; `<classifier>exec</classifier>` sur `spring-boot-maven-plugin` ; `mvn -f pom.xml test-compile test` en `BUILD SUCCESS` (`ComparateurInProcessTest` 1/1 sur serveur factice `AgenceService`).
- **A7 (évolution) :** `optional bool petit_dejeuner_inclus = 10` sur `OffreResume`, reconstruction ciblée, analyse des cas cassants dans `releves/A7-evolution-contrat.txt`.

### Bonus C — Corrélation et propagation des deadlines (`x-correlation-id`)
- **Métadonnée ajoutée :** `x-correlation-id` généré côté `ComparateurClient`, propagé par `CorrelationContext` / `HotelClientPool` vers `hotel`, journalisé côté agence et hôtel (`CorrelationLogInterceptor`).
- **Deadlines :** conservation du `Context` gRPC courant afin que la borne temporelle initiale reste visible (`deadlineRemainingMs`).
- **Limites conservées :** transport en clair (`usePlaintext()`) et secrets de démonstration inchangés hors TLS.

### Bonus D — TLS sur le maillon agence → hôtel
- **Certificat / stores :** générés hors dépôt dans `/tmp/tp4-tls` (`hotel-keystore.p12`, `hotel-cert.pem`, `agence-truststore.p12`), couverts par `.gitignore` (`*.p12`, `*.pem`, `*.key`, `*.jks`) ; aucune clé privée versionnée.
- **Activation opt-in :** configurée via variables d'environnement (`HOTEL_TLS_ENABLED`, `HOTEL_TLS_KEYSTORE`, `HOTEL_TLS_KEYSTORE_PASSWORD`) et propriétés `agence.tls-enabled` / `agence.truststore-path` afin de préserver le mode clair par défaut de la Partie A.
- **Portée et limites :** TLS chiffre le canal et authentifie le serveur (`localhost` / `127.0.0.1`), mais ne remplace ni l'authentification agence (`x-agence-id` / `x-agence-secret`) ni l'autorisation métier ; un client en texte clair est refusé côté transport.

## 5. Synthèse, limites et actions avant remise
- **Points forts :** séparation des modules, contrats typés, isolation des pannes partielles en flux, CLI découplée.
- **Limites identifiées :**
  1. Sécurité : `usePlaintext()`, secrets de démo en clair dans `application.yml`, comparaison de secrets non à temps constant.
  2. Persistance & validation : pas de verrou pessimiste sur `existsChevauchement`, contrainte d'unicité composite `(code_agence, id_requete)` non explicite dans le dépôt, `Math.max(1, personnes)` masque les valeurs `<= 0`, référence `RES-<code>-<8 hex>` sans contrôle de collision.
  3. État & réseau : `indexHotelsParCle` et `indexHotelsParReference` en mémoire (repli `:` inopérant sur `RES-<code>-...`), recherche séquentielle dans `AgenceGrpcService`, `stubPour` non gardé si hôtel inconnu, `shutdownNow()` sans `awaitTermination`, `newCachedThreadPool()` par recherche dans `ComparateurClient`.
  4. Tests : `ComparateurInProcessTest` ne couvre ni `ComparateurClient.rechercherEnFlux()` ni le routage `reserver()`, et le canal `InProcess` n'est pas fermé dans un `finally`.
- **Actions avant remise :** nettoyer `releves/A0-bonjour-grpc.txt`, vérifier l'absence de fichiers H2 dans `./data/` (à comparer à `donnees/` dans `.gitignore`), renseigner `video_demo` dans `liens.txt`, vérifier l'export PDF final.

## 6. Usage de l'IA générative
Assistant conversationnel utilisé pour la structuration et la relecture critique ; exécution, compilation, tests et vérifications effectués localement sous la responsabilité de l'auteur.

## 7. Références
- Sujet `HAI704I_TP4_gRPC_2026-2027.pdf`.
- Relevés : `releves/A0-bonjour-grpc.txt`, `releves/A3-hotel-persistance-auth.txt`, `releves/A4-agence-resilience.txt`, `releves/A7-evolution-contrat.txt`.
