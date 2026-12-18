# HAI704I — TP4 gRPC (Système de réservation hôtelière)

Architecture multi-processus en **Java 17**, **Maven 3.9**, **gRPC / Protobuf** et **Spring Boot 4.1.3** :
- `contrats/` : contrat `hotel.proto` partagé (aucune logique métier).
- `hotel/` : serveurs gRPC Hôtel (réflexion, photo binaire, intercepteur auth, JPA/H2, idempotence).
- `agence/` : contrat `agence.proto`, client `HotelClientPool` (deadlines, incidents nommés) et flux serveur `AgenceGrpcService`.
- `comparateur/` : processus client agrégeant plusieurs agences + CLI sans gRPC.
- `releves/` : traces A0, A3, A4 et A7.
- `docs/` : compte rendu d'ingénierie (`Compte-Rendu.md`).

## État d'avancement
- [x] **A0** — Validation `bonjour-grpc` (`releves/A0-bonjour-grpc.txt`)
- [x] **A1–A3** — `hotel.proto`, intercepteur, tarifs partenaires, photo, JPA/H2 idempotent
- [x] **A4–A5** — Pool de canaux, `agence.proto`, flux serveur, routage multi-hôtels
- [ ] **A6** — Comparateur multi-agences, CLI sans gRPC, tests canal en mémoire
- [ ] **A7** — Compatibilité ascendante & relevés finaux (`A3`, `A4`, `A7`)
