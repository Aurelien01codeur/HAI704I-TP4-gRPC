# HAI704I — TP4 gRPC (Système de réservation hôtelière)

Architecture distribuée multi-processus en **Java 17**, **Maven 3.9**, **gRPC / Protobuf** et **Spring Boot** :
- `contrats/` : fichiers `.proto` versionnés (aucune logique métier).
- `hotel/` : serveurs gRPC Hôtel (offres, consultation, photo binaire, réservation idempotente).
- `agence/` : serveurs/clients gRPC Agence (agrégation multi-hôtels, flux serveur, tolérance aux pannes).
- `comparateur/` : client gRPC Comparateur.
- `releves/` : traces de tests et validations d'étapes (`A0`, `A3`, `A4`, `A7`).
- `docs/` : décisions de conception et compte rendu progressif.

## Environnement validé
- JDK : `17.0.21.1`
- Maven : `3.9.6`
- Git : `2.43.0`
- Pile gRPC de référence (`bonjour-grpc` / `employe-grpc-demo`) : `grpc-java 1.84.1`, `protobuf 4.36.2`, `protobuf-maven-plugin 5.1.12`.

## État d'avancement
- [x] Socle Git/GitHub (`origin/main`) et arborescence initiale
- [x] **A0** — Validation environnement sur `bonjour-grpc` (`releves/A0-bonjour-grpc.txt`)
- [ ] **A1** — Contrats `.proto` et documentation des décisions
- [ ] **A2** — Build Maven multi-modules et génération `protoc`
- [ ] **A3** — Service Hôtel (JPA/H2, tarifs partenaires, rejeu idempotent)
- [ ] **A4** — Service Agence (client hôtels, deadlines, défaillance partielle)
- [ ] **A5** — Flux serveur de l'Agence et annulation
- [ ] **A6** — Comparateur (CLI, multi-agences) et tests automatisés
- [ ] **A7** — Évolution compatible du contrat

## État d'avancement (A0–A1)
- **A0 :** relevé `releves/A0-bonjour-grpc.txt` validé.
- **A1 :** contrat `contrats/src/main/proto/hai704i/hotel/v1/hotel.proto` généré via `mvn -f pom.xml -pl contrats generate-sources` (parent multi-modules Spring Boot `4.1.3`).
