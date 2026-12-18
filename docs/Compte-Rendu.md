# Compte Rendu — HAI704I TP4 gRPC

**Université / UE :** Faculté des Sciences (Montpellier) — HAI704I Architectures logicielles distribuées  
**Enseignant :** Bachar Rima  
**Année universitaire :** 2026–2027  
**Auteur :** Jean-Marie Aurélien SILGA  
**Dépôt Git :** https://github.com/Aurelien01codeur/HAI704I-TP4-gRPC

## 1. Introduction et démarche
*À compléter progressivement (contexte, objectifs, périmètre A0–A7, choix d'outillage).*

## 2. Étape A0 — Mise en route et comparaison
- **Environnement vérifié :** JDK 17, Maven 3.9.6, Git 2.43.0.
- **Repli local :** `grpcbin.in:443` non résolu sur le poste ; validation effectuée sur `bonjour-grpc` (`releves/A0-bonjour-grpc.txt`) :
  - Appel unaire (`Ada`, `Grace`) : `OK`.
  - Flux serveur : réception séquentielle complète.
  - Refus typé (prénom vide) : `INVALID_ARGUMENT -- le prénom est obligatoire`.
- *À compléter : observations Postman sur `grpcbin.in` si accessible ailleurs, erreur de transport sans TLS, comparaison SOAP/REST.*

## 3. Contrat A1 et décisions clés

- **Paquets :** Protobuf `hai704i.hotel.v1` (versionnement du contrat sur le fil) ; Java engendré `fr.umontpellier.hai704i.hotel.contrat.v1` (`java_multiple_files = true`).
- **Modes de communication :** appels unaires pour recherche, consultation, création et annulation ; flux serveur pour `TelechargerPhoto` (découpage en morceaux binaires typés).
- **Messages dédiés :** chaque RPC possède sa requête et sa réponse afin d'éviter le couplage entre opérations et de maîtriser l'évolution des champs.
- **Types retenus :**
  - Prix : `Montant` (`int64 centimes`, `string devise`) pour éviter les erreurs d'arrondi des flottants.
  - Dates / séjour : `Sejour` (`date_arrivee`, `date_depart` en ISO-8601 `YYYY-MM-DD`, `personnes`).
  - Présence explicite : `optional int64 prix_max_centimes` pour distinguer l'absence de filtre d'une valeur nulle.
  - Photo : flux binaire (`bytes contenu`, `type_media`, `index`, `dernier`) hors de la recherche liste pour ne pas alourdir les réponses.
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
Chaque création de réservation porte `id_requete` (associée à l'identité d'agence). L'hôtel persiste la clé `(agence, id_requete)` avec la référence créée en JPA/H2 : un rejeu identique restitue la référence existante sans modifier le stock ni créer de doublon.

- **Écart Maven constaté :** `io.github.ascopes:protobuf-maven-plugin:5.1.12` nécessitait l'héritage du parent multi-modules Spring Boot `4.1.3` (`pom.xml` racine) pour résoudre la configuration `protoc`.

## 4. Implémentation et relevés (A2–A7)
- **A2 (hôtel gRPC) :** module `tp4-hotel` compilé et démarré sur ports configurables (`9091`, `9092`) avec réflexion activée ; `TelechargerPhoto` en flux binaire typé (`image/png`, pas de base64 dans le contrat). Écart provisoire : contrôle d'identité/tarifs partenaires et persistance JPA/H2 reportés à A3.
*À compléter au fil des étapes (`A3`, `A4`, `A7`).*

## 5. Synthèse et regard critique
*À compléter en fin de TP.*

## 6. Usage des outils d'intelligence artificielle générative
- **Outil utilisé :** assistant conversationnel IA (appui méthodologique, relecture de commandes, structuration documentaire).
- **Vérification :** toutes les commandes, compilations Maven et relevés sont exécutés et vérifiés localement sur le poste ; le code métier et les explications restent sous responsabilité de l'auteur.

## 7. Références
- Sujet `HAI704I_TP4_gRPC_2026-2027.pdf` et annexes 1 & 2.
