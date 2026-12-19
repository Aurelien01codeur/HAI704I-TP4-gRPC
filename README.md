# HAI704I - TP4 gRPC (Systeme de reservation hoteliere)

Systeme distribue multi-modules en Java 17, Maven 3.9, gRPC / Protobuf et Spring Boot 4.1.3 (UE HAI704I - Faculte des Sciences de Montpellier).

## Architecture
- `contrats/` (`tp4-contrats`) : contrat `hotel.proto` partage et generation Java.
- `hotel/` (`tp4-hotel`) : serveurs gRPC Hotel (reflexion, flux binaire photo, intercepteur auth, JPA/H2, idempotence).
- `agence/` (`tp4-agence`) : contrat `agence.proto`, `HotelClientPool`, flux `AgenceGrpcService`.
- `comparateur/` (`tp4-comparateur`) : `ComparateurClient`, `ComparateurCli` (sans dependance gRPC) et `ComparateurInProcessTest` (serveur factice `AgenceService`).
- `releves/` : traces A0, A3, A4 et A7.
- `docs/` : `Compte-Rendu.md`.

## Etat d'avancement (audit A0-A7)
- [x] A0 - Validation `bonjour-grpc` (`releves/A0-bonjour-grpc.txt`, bruit `MissingProjectException` a nettoyer)
- [x] A1-A3 - `hotel.proto`, auth metadonnees, tarifs, photo en flux, JPA/H2 idempotent
- [x] A4-A5 - Pool de canaux, `agence.proto`, flux `EvenementRecherche`, routage
- [x] A6 - Module comparateur, CLI sans gRPC, `<classifier>exec</classifier>`, test `InProcess` (1/1)
- [x] A7 - Champ optionnel `petit_dejeuner_inclus = 10` et trace `A7-evolution-contrat.txt`

## Compilation et tests
1. `mvn -pl contrats,hotel,agence -am -DskipTests install`
2. `mvn -f pom.xml test-compile test`

## Configuration et limites connues
- Ports, identifiants d'agence et deadlines dans `application.yml` ; secrets de demonstration en clair en local (a externaliser en production), transport en `usePlaintext()`.
- `indexHotelsParCle` et `indexHotelsParReference` en memoire (repli `:` inoperant sur `RES-<code>-...`), recherche sequentielle des hotels, `Math.max(1, personnes)` masquant les valeurs `<= 0`, `telechargerPhoto` en memoire (`readAllBytes()`).
- `ComparateurInProcessTest` ne couvre ni `ComparateurClient.rechercherEnFlux()` ni le routage `reserver()`.
- Exclure `target/`, `*.mv.db` et `*.trace.db` des archives (verifier `./data/` face a `donnees/` dans `.gitignore`) ; voir `liens.txt` pour `video_demo`.
