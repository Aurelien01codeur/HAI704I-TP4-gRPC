# HAI704I - TP4 : Services gRPC (Hôtels, Agences, Comparateur)

- **Auteur** : SILGA Jean-Marie (22619832, `jean-marie.silga@etu.umontpellier.fr`, Master 1 Génie Logiciel)
- **UE** : HAI704I - Architectures logicielles distribuées (2026-2027, resp. Bachar Rima)
- **Liens** : voir `liens.txt` (dépôt GitHub TP 4 et `video_demo` si externe).

## 1. Architecture multi-modules
- `contrats/` (`tp4-contrats`) : `hotel.proto` partagé et génération Java.
- `hotel/` (`tp4-hotel`) : serveurs gRPC Hôtel (réflexion, flux photo, auth métadonnées, JPA/H2, idempotence).
- `agence/` (`tp4-agence`) : `agence.proto` (avec relai `TelechargerPhoto` A2.3), `HotelClientPool`, flux `AgenceGrpcService`.
- `comparateur/` (`tp4-comparateur`) : `ComparateurClient`, `ComparateurCli` (sans dépendance gRPC directe), tests `InProcess`.
- `releves/` : traces A0, A3, A4/A5 et A7.

Classes engendrées par `protoc` : dans `target/generated-sources/protobuf/...` — ne jamais modifier ni versionner.

## 2. Environnement, build et tests
- JDK 17 minimum (testé sous OpenJDK 17.0.21.1), Maven 3.9+, éditeur + CLI `mvn`.
- Build : `mvn -q -DskipTests package`
- Tests ciblés :
  - `HOTEL_GRPC_PORT=0 mvn -q -pl hotel -Dtest=ReservationIdempotencePersistenceTest,ContratEvolutionTest test`
  - `mvn -q -pl agence -Dtest=AgenceResilienceTest test`

## 3. Configuration et ports
- Hôtel : `HOTEL_GRPC_PORT` (défaut `9091`), `HOTEL_CODE` (défaut `H1`), JDBC `jdbc:h2:file:./data/hotel-${HOTEL_CODE:H1};AUTO_SERVER=FALSE`.
- Agence : hôtels configurés dans `application.yml` (`9091`, `9092`, `9093`, `9099`), deadlines et identifiants/secrets de démo (`secret-ag1-demo`, `secret-ag2-demo` ; aucune clé privée TLS versionnée).

## 4. Ordre de démarrage et CLI
1. Hôtels : `HOTEL_CODE=H1 HOTEL_GRPC_PORT=9091 java -jar hotel/target/tp4-hotel-0.1.0-SNAPSHOT-exec.jar`
2. Agences : `java -jar agence/target/tp4-agence-0.1.0-SNAPSHOT-exec.jar`
3. Comparateur : voir la section **Lancement vérifié** ci-dessous (classpath complet avec `agence` et `contrats`).

Menu CLI : `1) Chercher  2) Reserver  3) Consulter  4) Photo  0) Quitter`
- `4) Photo` : flux `TelechargerPhoto` relayé par l'agence, écrit dans `/tmp/tp4-photo-<timestamp>.bin`.

## 5. Métadonnées, conventions CLI et Postman
- Métadonnées gRPC : `x-agence-id`, `x-agence-secret` (auth hôtel) et `x-correlation-id` (corrélation).
- Conventions CLI : dates `YYYY-MM-DD`, `id_requete` réutilisable pour rejeu idempotent ; `4) Photo` écrit dans `/tmp/tp4-photo-<timestamp>.bin`.
- Postman : réflexion activée côté hôtel ou import `.proto`, en plaintext/TLS (`HOTEL_TLS_ENABLED=false` par défaut) avec les métadonnées ci-dessus.

## 6. Base H2, arrêt propre et archive
- H2 : `sa` / mot de passe vide ; pour repartir à zéro, arrêter l'hôtel puis supprimer `data/hotel-*.mv.db`, `data/hotel-*.trace.db` et `hotel/data/hotel-*.mv.db`.
- Arrêt propre : `Ctrl+C` / `SIGTERM` sur chaque processus (persistance JPA/H2 conservée au redémarrage).
- Archive ZIP : exclure `target/`, classes `protoc`, `*.mv.db`, `*.trace.db` et caches IDE (vérifier `./data/` vs `donnees/` dans `.gitignore`).

## 7. Multi-instances et bonus
- Multi-instances : lancer au moins deux hôtels (`HOTEL_CODE=H1 HOTEL_GRPC_PORT=9091`, `HOTEL_CODE=H2 HOTEL_GRPC_PORT=9092`) et inclure un hôtel lent/arrêté (`9093`, `9099` dans `application.yml`) pour A4/A5. Côté agence, `AgenceProperties` expose `agence.code`, `agence.secret`, `agence.deadline-ms` et `agence.hotels` (sans variable `AGENCE_GRPC_PORT` dédiée dans le code actuel) : pour deux agences simultanées, utiliser des configurations/répertoires distincts (`spring.config.location` / ports gRPC dédiés).
- Bonus (B–E) : intercepteurs/corrélation (`x-correlation-id`) présents dans le code ; le détail du périmètre retenu est documenté dans `docs/Compte-Rendu.md`.

## 8. Arborescence détaillée et versions
- **Versions** : Java `17`, Maven `3.9+`, Spring Boot `4.1.3`, gRPC `1.84.1`, Protobuf `4.36.2`, H2 (version gérée par le BOM Spring Boot).
- **Packages / fichiers clés** :
  - `contrats/` : `hotel.proto`
  - `hotel/` : `HotelApplication`, `HotelGrpcService`, `HotelProperties`, `GrpcServerConfig`, `AgenceAuthInterceptor`, `CorrelationLogInterceptor`, `ReservationEntity`, `ReservationRepository`, `photos/chambre-standard.png`
  - `agence/` : `agence.proto`, `AgenceApplication`, `AgenceGrpcService`, `AgenceRechercheService`, `AgenceReservationService`, `AgenceProperties`, `GrpcServerConfig`, `HotelClientPool`, `CorrelationContext`
  - `comparateur/` : `ComparateurClient`, `ComparateurCli`, `ComparateurSwingGui`, `OffreVue`, `IncidentAgence`

## 9. Alignement bonus (B–E) et cohérence de lancement
- **Bonus B (`PublierDisponibilitesSaison`)** : flux client câblé côté `HotelGrpcService` et `HotelClientPool` ; onglet dédié dans `ComparateurSwingGui`.
- **Bonus C (Corrélation & deadlines)** : `x-correlation-id` propagé et `deadlineRemainingMs` journalisé (`CorrelationContext`, `CorrelationLogInterceptor`).
- **Bonus D (TLS opt-in)** : désactivé par défaut (`HOTEL_TLS_ENABLED=false`) ; aucune clé privée versionnée.
- **Bonus E (`ComparateurSwingGui`)** : réutilise `ComparateurClient` sur un exécuteur dédié (`swing-grpc-io`) ; vérifier la cohérence des ports (`9081`/`9082` via `-Dag1.port`/`-Dag2.port` alignés sur `application.yml`).

## 10. Lancement vérifié (CLI, GUI et multi-agences)

Le module `comparateur` produit un JAR standard (`tp4-comparateur-0.1.0-SNAPSHOT.jar`) sans `Main-Class` dans son manifeste ; il se lance donc avec le classpath complet (incluant `contrats` et les dependances Maven).

### Construction
```bash
mvn -q -DskipTests package
mvn -q -pl comparateur dependency:build-classpath -Dmdep.outputFile=/tmp/cp.txt
```

### Ordre de démarrage des processus
1. Hotel H1 : `HOTEL_CODE=H1 HOTEL_GRPC_PORT=9091 java -jar hotel/target/tp4-hotel-0.1.0-SNAPSHOT-exec.jar`
2. Hotel H2 : `HOTEL_CODE=H2 HOTEL_GRPC_PORT=9092 java -jar hotel/target/tp4-hotel-0.1.0-SNAPSHOT-exec.jar`
3. Agence AG1 : `AGENCE_GRPC_PORT=9081 java -jar agence/target/tp4-agence-0.1.0-SNAPSHOT-exec.jar`
4. Agence AG2 : config/repertoire separe sur `AGENCE_GRPC_PORT=9082` (ex. `/tmp/tp4-ag2/application.yml`)
5. Comparateur CLI : `java -Dag1.port=9081 -Dag2.port=9082 -cp "comparateur/target/tp4-comparateur-0.1.0-SNAPSHOT.jar:agence/target/tp4-agence-0.1.0-SNAPSHOT.jar:contrats/target/tp4-contrats-0.1.0-SNAPSHOT.jar:$(cat /tmp/cp.txt)" fr.umontpellier.hai704i.comparateur.ComparateurCli`
6. Comparateur GUI (Bonus E) : idem avec `fr.umontpellier.hai704i.comparateur.ComparateurSwingGui`

### Validations CLI
- Dates strictes `YYYY-MM-DD` (`ISO_LOCAL_DATE`) et `depart > arrivee`.
- Entiers bornes (chiffres uniquement), champs texte non vides, selection par index ou cle, gestion `EOF` et statuts gRPC lisibles.

### Vidéo de démonstration
- Démonstration vidéo : https://drive.google.com/file/d/1skbfPBKjDBZJHKYploUHVwVX8cTq4O5G/view?usp=sharing
