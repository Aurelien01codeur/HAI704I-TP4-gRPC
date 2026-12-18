package fr.umontpellier.hai704i.hotel;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "reservations", uniqueConstraints = @UniqueConstraint(columnNames = {"code_agence", "id_requete"}))
public class ReservationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String reference;
    @Column(name = "code_agence", nullable = false) private String codeAgence;
    @Column(name = "id_requete", nullable = false) private String idRequete;
    @Column(nullable = false) private String identifiantOffre;
    @Column(nullable = false) private LocalDate dateArrivee;
    @Column(nullable = false) private LocalDate dateDepart;
    @Column(nullable = false) private int personnes;
    @Column(nullable = false) private String clientNom;
    @Column(nullable = false) private String clientPrenom;
    @Column(nullable = false) private long montantCentimes;
    @Column(nullable = false) private String devise;
    @Column(nullable = false) private String statut;

    protected ReservationEntity() {}

    public ReservationEntity(String reference, String codeAgence, String idRequete, String identifiantOffre,
                             LocalDate dateArrivee, LocalDate dateDepart, int personnes,
                             String clientNom, String clientPrenom, long montantCentimes, String devise, String statut) {
        this.reference = reference; this.codeAgence = codeAgence; this.idRequete = idRequete;
        this.identifiantOffre = identifiantOffre; this.dateArrivee = dateArrivee; this.dateDepart = dateDepart;
        this.personnes = personnes; this.clientNom = clientNom; this.clientPrenom = clientPrenom;
        this.montantCentimes = montantCentimes; this.devise = devise; this.statut = statut;
    }

    public String getReference() { return reference; }
    public String getCodeAgence() { return codeAgence; }
    public String getIdentifiantOffre() { return identifiantOffre; }
    public LocalDate getDateArrivee() { return dateArrivee; }
    public LocalDate getDateDepart() { return dateDepart; }
    public long getMontantCentimes() { return montantCentimes; }
    public String getDevise() { return devise; }
    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }
}
