package fr.umontpellier.hai704i.comparateur;

public record OffreVue(
        String cleOffre,
        String agence,
        String hotel,
        String ville,
        int etoiles,
        String chambre,
        long prixCentimes,
        String devise,
        boolean photoDisponible
) {}
