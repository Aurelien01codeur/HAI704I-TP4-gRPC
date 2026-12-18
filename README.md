# HAI704I - TP4 gRPC (Systeme de reservation hoteliere)

Systeme distribue multi-modules en Java 17, Maven 3.9, gRPC / Protobuf et Spring Boot 4.1.3 (UE HAI704I - Faculte des Sciences de Montpellier).

## Architecture
- contrats/ (tp4-contrats) : contrat hotel.proto partage et generation Java.
- hotel/ (tp4-hotel) : serveurs gRPC Hotel (reflexion, flux binaire photo, auth, JPA/H2, idempotence).
- agence/ (tp4-agence) : contrat agence.proto, HotelClientPool, flux AgenceGrpcService.
- comparateur/ (tp4-comparateur) : ComparateurClient, ComparateurCli et tests InProcess.
- releves/ : traces A0, A3, A4 et A7.
- docs/ : Compte-Rendu.md.

## Etat d'avancement
- [x] A0 - Validation bonjour-grpc (releves/A0-bonjour-grpc.txt)
- [x] A1-A3 - hotel.proto, auth metadonnees, tarifs, photo, JPA/H2 idempotent
- [x] A4-A5 - Pool de canaux, agence.proto, flux EvenementRecherche, routage
- [x] A6 - Module comparateur, CLI sans gRPC, classifier exec, test InProcess
- [x] A7 - Champ optionnel petit_dejeuner_inclus et trace A7-evolution-contrat.txt

## Compilation et tests
1. mvn -pl contrats,hotel,agence -am -DskipTests install
2. mvn -pl comparateur test

## Configuration et limites connues
- Ports, identifiants d'agence et deadlines dans application.yml ; secrets hors depot.
- Exclure target/, *.mv.db et *.trace.db des archives ; voir liens.txt pour video_demo.
- Index d'annulation en memoire dans AgenceGrpcService ; recherche sequentielle des hotels.
