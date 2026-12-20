package fr.umontpellier.hai704i.comparateur;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

public class ComparateurCli {

    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final int MAX_PERSONNES = 20;
    private static final int MAX_TEXTE_LEN = 120;

    public static void main(String[] args) {
        int ag1Port = lirePortEnv("ag1.port", "AG1_PORT", 9090);
        int ag2Port = lirePortEnv("ag2.port", "AG2_PORT", 9095);
        List<ComparateurClient.AgenceCible> agences = List.of(
                new ComparateurClient.AgenceCible("AG1", "localhost", ag1Port),
                new ComparateurClient.AgenceCible("AG2", "localhost", ag2Port)
        );
        List<OffreVue> dernieresOffres = new ArrayList<>();

        try (ComparateurClient client = new ComparateurClient(agences, 2500L);
             Scanner sc = new Scanner(System.in)) {
            boolean actif = true;
            while (actif) {
                System.out.println("\n1) Chercher  2) Reserver  3) Consulter  4) Photo  0) Quitter");
                if (!sc.hasNextLine()) {
                    break;
                }
                String choix = sc.nextLine().trim();
                switch (choix) {
                    case "1" -> {
                        String ville = lireTexte(sc, "Ville", "^[\\p{L} .'-]{2,80}$",
                                "Lettres, espaces, tirets ou apostrophes uniquement (2..80 caracteres).");
                        if (ville == null) { actif = false; break; }
                        LocalDate[] sejour = lireSejour(sc);
                        if (sejour == null) { actif = false; break; }
                        Integer pers = lireEntierBorne(sc, "Personnes", 1, MAX_PERSONNES);
                        if (pers == null) { actif = false; break; }
                        try {
                            List<OffreVue> recues = new ArrayList<>();
                            List<OffreVue> classees = client.rechercherEnFlux(
                                    ville, sejour[0].format(ISO_DATE), sejour[1].format(ISO_DATE), pers,
                                    o -> {
                                        recues.add(o);
                                        System.out.printf("[FLUX] %s | %s | %s | %.2f %s (%d cts)%n",
                                                o.agence(), o.hotel(), o.cleOffre(), o.prixCentimes() / 100.0, o.devise(), o.prixCentimes());
                                    },
                                    inc -> System.out.printf("[INCIDENT] %s : %s (%s)%n",
                                            inc.agence(), inc.categorie(), inc.detail())
                            );
                            dernieresOffres = new ArrayList<>(classees);
                            System.out.println("--- Classement final par prix ---");
                            if (classees.isEmpty()) {
                                System.out.println("(Aucune offre disponible)");
                            } else {
                                for (int i = 0; i < classees.size(); i++) {
                                    OffreVue o = classees.get(i);
                                    System.out.printf("[%d] %s (%s) -> %.2f %s (%d cts)%n",
                                            i + 1, o.cleOffre(), o.agence(), o.prixCentimes() / 100.0, o.devise(), o.prixCentimes());
                                }
                            }
                        } catch (Exception e) {
                            afficherErreur("Recherche", e);
                        }
                    }
                    case "2" -> {
                        String cle = lireCleOffre(sc, dernieresOffres);
                        if (cle == null) { actif = false; break; }
                        String reqId = lireTexte(sc, "Id requete", "^[A-Za-z0-9._-]{3,64}$",
                                "Identifiant alphanumerique (._- autorises, 3..64 caracteres).");
                        if (reqId == null) { actif = false; break; }
                        LocalDate[] sejour = lireSejour(sc);
                        if (sejour == null) { actif = false; break; }
                        Integer pers = lireEntierBorne(sc, "Personnes", 1, MAX_PERSONNES);
                        if (pers == null) { actif = false; break; }
                        String nom = lireTexte(sc, "Nom", "^[\\p{L} .'-]{1,60}$",
                                "Lettres uniquement (pas de chiffres ni caracteres speciaux).");
                        if (nom == null) { actif = false; break; }
                        String prenom = lireTexte(sc, "Prenom", "^[\\p{L} .'-]{1,60}$",
                                "Lettres uniquement (pas de chiffres ni caracteres speciaux).");
                        if (prenom == null) { actif = false; break; }
                        try {
                            String ref = client.reserver(
                                    cle, reqId, sejour[0].format(ISO_DATE), sejour[1].format(ISO_DATE), pers, nom, prenom);
                            System.out.println("Reference : " + ref);
                        } catch (Exception e) {
                            afficherErreur("Reservation", e);
                        }
                    }
                    case "3" -> {
                        String cle = lireCleOffre(sc, dernieresOffres);
                        if (cle == null) { actif = false; break; }
                        try {
                            var resp = client.consulterOffre(cle);
                            System.out.printf("Hotel: %s | Version: %d | Prix: %d %s | %s%n",
                                    resp.getOffre().getNomHotel(),
                                    resp.getVersion(),
                                    resp.getOffre().getPrixTotalCentimes(),
                                    resp.getOffre().getDevise(),
                                    resp.getDescription());
                        } catch (Exception e) {
                            afficherErreur("Consultation", e);
                        }
                    }
                    case "4" -> {
                        String cle = lireCleOffre(sc, dernieresOffres);
                        if (cle == null) { actif = false; break; }
                        Path out = Path.of("/tmp/tp4-photo-" + System.currentTimeMillis() + ".bin");
                        try {
                            client.telechargerPhoto(cle, out);
                            System.out.println("Photo enregistree: " + out + " (" + Files.size(out) + " octets)");
                        } catch (Exception e) {
                            afficherErreur("Telechargement photo", e);
                        }
                    }
                    case "0" -> actif = false;
                    default -> System.out.println("Choix invalide (attendu : 1, 2, 3, 4 ou 0).");
                }
            }
        } catch (NoSuchElementException ignored) {
            // Fin de flux d'entree (EOF)
        }
    }

    private static int lirePortEnv(String sysProp, String envVar, int defaut) {
        String raw = System.getProperty(sysProp);
        if (raw == null || raw.isBlank()) {
            raw = System.getenv(envVar);
        }
        if (raw == null || raw.isBlank()) {
            return defaut;
        }
        try {
            int port = Integer.parseInt(raw.trim());
            return (port >= 1 && port <= 65535) ? port : defaut;
        } catch (NumberFormatException e) {
            return defaut;
        }
    }

    private static String lireCleOffre(Scanner sc, List<OffreVue> offres) {
        if (!offres.isEmpty()) {
            System.out.println("Offres disponibles (saisir un numero [1.." + offres.size() + "] ou la cle exacte) :");
            for (int i = 0; i < offres.size(); i++) {
                OffreVue o = offres.get(i);
                System.out.printf("  %d) %s (%s)%n", i + 1, o.cleOffre(), o.agence());
            }
        }
        while (true) {
            System.out.print("Cle offre (ou index): ");
            if (!sc.hasNextLine()) return null;
            String raw = sc.nextLine().trim();
            if (raw.isEmpty()) {
                System.out.println("Champ obligatoire.");
                continue;
            }
            if (!offres.isEmpty() && raw.matches("\\d+")) {
                int idx = Integer.parseInt(raw) - 1;
                if (idx >= 0 && idx < offres.size()) {
                    return offres.get(idx).cleOffre();
                }
                System.out.println("Index hors bornes (1.." + offres.size() + ").");
                continue;
            }
            if (raw.length() <= MAX_TEXTE_LEN) {
                return raw;
            }
            System.out.println("Cle trop longue.");
        }
    }

    private static String lireTexte(Scanner sc, String label, String regex, String aide) {
        while (true) {
            System.out.print(label + ": ");
            if (!sc.hasNextLine()) return null;
            String val = sc.nextLine().trim();
            if (val.isEmpty()) {
                System.out.println("Champ obligatoire : " + label + " ne peut pas etre vide.");
                continue;
            }
            if (val.length() > MAX_TEXTE_LEN || !val.matches(regex)) {
                System.out.println("Format invalide pour " + label + " : " + aide);
                continue;
            }
            return val;
        }
    }

    private static LocalDate lireDateIso(Scanner sc, String label) {
        while (true) {
            System.out.print(label + " (YYYY-MM-DD): ");
            if (!sc.hasNextLine()) return null;
            String raw = sc.nextLine().trim();
            try {
                LocalDate date = LocalDate.parse(raw, ISO_DATE);
                if (!date.format(ISO_DATE).equals(raw)) {
                    System.out.println("Format strict attendu : YYYY-MM-DD.");
                    continue;
                }
                return date;
            } catch (DateTimeParseException e) {
                System.out.println("Date invalide ('" + raw + "'). Format attendu : YYYY-MM-DD.");
            }
        }
    }

    private static LocalDate[] lireSejour(Scanner sc) {
        while (true) {
            LocalDate arr = lireDateIso(sc, "Arrivee");
            if (arr == null) return null;
            LocalDate dep = lireDateIso(sc, "Depart");
            if (dep == null) return null;
            if (dep.isAfter(arr)) {
                return new LocalDate[]{arr, dep};
            }
            System.out.println("Sejour invalide : Depart doit etre strictement posterieur a Arrivee.");
        }
    }

    private static Integer lireEntierBorne(Scanner sc, String label, int min, int max) {
        while (true) {
            System.out.print(label + " (" + min + ".." + max + "): ");
            if (!sc.hasNextLine()) return null;
            String raw = sc.nextLine().trim();
            if (!raw.matches("-?\\d+")) {
                System.out.println("Chiffres uniquement (pas de lettres ni symboles). Attendu : " + min + ".." + max + ".");
                continue;
            }
            try {
                int v = Integer.parseInt(raw);
                if (v >= min && v <= max) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
            }
            System.out.println("Valeur hors bornes ('" + raw + "'). Entier attendu entre " + min + " et " + max + ".");
        }
    }

    private static void afficherErreur(String contexte, Exception e) {
        Throwable cur = e;
        while (cur != null) {
            if (cur instanceof StatusRuntimeException sre) {
                Status st = sre.getStatus();
                String desc = st.getDescription() != null ? st.getDescription() : "";
                System.out.println("[" + contexte + " - gRPC " + st.getCode() + "] " + desc);
                return;
            }
            cur = cur.getCause();
        }
        System.out.println("[" + contexte + " - ERREUR] " + e.getMessage());
    }
}
