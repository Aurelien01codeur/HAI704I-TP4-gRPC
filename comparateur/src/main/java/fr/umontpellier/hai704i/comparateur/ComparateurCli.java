package fr.umontpellier.hai704i.comparateur;

import java.util.*;

public class ComparateurCli {

    public static void main(String[] args) {
        int ag1Port = Integer.getInteger("ag1.port", Integer.parseInt(System.getenv().getOrDefault("AG1_PORT", "9090")));
        int ag2Port = Integer.getInteger("ag2.port", Integer.parseInt(System.getenv().getOrDefault("AG2_PORT", "9095")));
        List<ComparateurClient.AgenceCible> agences = List.of(
                new ComparateurClient.AgenceCible("AG1", "localhost", ag1Port),
                new ComparateurClient.AgenceCible("AG2", "localhost", ag2Port)
        );
        try (ComparateurClient client = new ComparateurClient(agences, 2500L);
             Scanner sc = new Scanner(System.in)) {
            boolean actif = true;
            while (actif) {
                System.out.println("\n1) Chercher  2) Reserver  3) Consulter  4) Photo  0) Quitter");
                String choix = sc.hasNextLine() ? sc.nextLine().trim() : "0";
                switch (choix) {
                    case "1" -> {
                        System.out.print("Ville: "); String ville = sc.nextLine().trim();
                        System.out.print("Arrivee (YYYY-MM-DD): "); String arr = sc.nextLine().trim();
                        System.out.print("Depart (YYYY-MM-DD): "); String dep = sc.nextLine().trim();
                        System.out.print("Personnes: "); int pers = Integer.parseInt(sc.nextLine().trim());
                        List<OffreVue> classees = client.rechercherEnFlux(
                                ville, arr, dep, pers,
                                o -> System.out.printf("[FLUX] %s | %s | %s | %.2f %s (%d cts)%n", o.agence(), o.hotel(), o.cleOffre(), o.prixCentimes() / 100.0, o.devise(), o.prixCentimes()),
                                inc -> System.out.printf("[INCIDENT] %s : %s (%s)%n", inc.agence(), inc.categorie(), inc.detail())
                        );
                        System.out.println("--- Classement final par prix ---");
                        classees.forEach(o -> System.out.printf("%s -> %.2f %s (%d cts)%n", o.cleOffre(), o.prixCentimes() / 100.0, o.devise(), o.prixCentimes()));
                    }
                    case "2" -> {
                        System.out.print("Cle offre: "); String cle = sc.nextLine().trim();
                        System.out.print("Id requete: "); String reqId = sc.nextLine().trim();
                        System.out.print("Arrivee: "); String arr = sc.nextLine().trim();
                        System.out.print("Depart: "); String dep = sc.nextLine().trim();
                        System.out.print("Personnes: "); int pers = Integer.parseInt(sc.nextLine().trim());
                        System.out.print("Nom: "); String nom = sc.nextLine().trim();
                        System.out.print("Prenom: "); String prenom = sc.nextLine().trim();
                        String ref = client.reserver(cle, reqId, arr, dep, pers, nom, prenom);
                        System.out.println("Reference : " + ref);
                    }
                    case "3" -> {
                        System.out.print("Cle offre: "); String cle = sc.nextLine().trim();
                        var resp = client.consulterOffre(cle);
                        System.out.printf("Hotel: %s | Version: %d | Prix: %d %s | %s%n",
                                resp.getOffre().getNomHotel(),
                                resp.getVersion(),
                                resp.getOffre().getPrixTotalCentimes(),
                                resp.getOffre().getDevise(),
                                resp.getDescription());
                    }
                    case "4" -> {
                        System.out.print("Cle offre: ");
                        String cle = sc.nextLine().trim();
                        java.nio.file.Path out = java.nio.file.Path.of("/tmp/tp4-photo-" + System.currentTimeMillis() + ".bin");
                        try {
                            client.telechargerPhoto(cle, out);
                            System.out.println("Photo enregistree: " + out + " (" + java.nio.file.Files.size(out) + " octets)");
                        } catch (Exception e) {
                            System.out.println("Erreur telechargement photo: " + e.getMessage());
                        }
                    }
                    case "0" -> actif = false;
                    default -> System.out.println("Choix invalide.");
                }
            }
        }
    }
}
