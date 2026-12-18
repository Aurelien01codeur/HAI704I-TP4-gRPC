package fr.umontpellier.hai704i.hotel;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository extends JpaRepository<ReservationEntity, Long> {
    Optional<ReservationEntity> findByCodeAgenceAndIdRequete(String codeAgence, String idRequete);
    Optional<ReservationEntity> findByReference(String reference);

    @Query("SELECT COUNT(r) > 0 FROM ReservationEntity r WHERE r.identifiantOffre = :offreId AND r.statut = 'CONFIRMEE' AND r.dateArrivee < :dateDepart AND r.dateDepart > :dateArrivee")
    boolean existsChevauchement(@Param("offreId") String offreId, @Param("dateArrivee") LocalDate dateArrivee, @Param("dateDepart") LocalDate dateDepart);
}
