package cz.softiq.service.watchdog.service.retention;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
class DataRetentionComponent {
  private final EntityManager entityManager;

  public void deleteExpiredOffers() {
    int offers =
        entityManager
            .createQuery("delete from WatchDogEstatesEntity e where e.createdAt < :cutoff")
            .setParameter(
                "cutoff", java.time.LocalDate.now(ZoneId.of("Europe/Prague")).minusMonths(3))
            .executeUpdate();
    log.info("Data retention deleted {} watchdog offers older than three months", offers);
  }

  public void deleteExpiredRecords() {
    deleteExpiredRecords(false);
  }

  public void deleteExpiredRecords(boolean deleteAllInfoEmails) {
    deleteExpiredRecords(LocalDateTime.now(ZoneId.of("Europe/Prague")), deleteAllInfoEmails);
  }

  public void deleteExpiredRecords(LocalDateTime now, boolean deleteAllInfoEmails) {
    int logs =
        entityManager
            .createQuery(
                "delete from CoreLogEntity l where l.createdDateTime < :cutoff "
                    + "or (l.createdDateTime is null and l.createdDate < :dateCutoff)")
            .setParameter("cutoff", now.minusMonths(1))
            .setParameter("dateCutoff", now.minusMonths(1).toLocalDate())
            .executeUpdate();
    int emails =
        entityManager
            .createQuery(
                "delete from CoreReportingEntity e where e.createdDateTime < :cutoff "
                    + "or (e.createdDateTime is null and e.createdDate < :dateCutoff) "
                    + "or (lower(trim(e.emailTo)) = :recipient and "
                    + "(:deleteAllInfoEmails = true or e.createdDateTime < :infoCutoff or "
                    + "(e.createdDateTime is null and e.createdDate < :infoDateCutoff)))")
            .setParameter("cutoff", now.minusMonths(2))
            .setParameter("dateCutoff", now.minusMonths(2).toLocalDate())
            .setParameter("recipient", "info@softiq.cz")
            .setParameter("deleteAllInfoEmails", deleteAllInfoEmails)
            .setParameter("infoCutoff", now.minusWeeks(1))
            .setParameter("infoDateCutoff", now.minusWeeks(1).toLocalDate())
            .executeUpdate();
    log.info("Data retention deleted {} logs and {} sent emails", logs, emails);
  }
}
