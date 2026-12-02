package cz.softiq.service.watchdog.service.retention;

import static org.testng.Assert.assertEquals;

import cz.softiq.core.email.CoreLogEntity;
import cz.softiq.core.email.CoreReportingEntity;
import java.time.LocalDateTime;
import java.util.List;
import org.hibernate.cfg.Configuration;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class DataRetentionComponentTest {
  @DataProvider
  public Object[][] retentionModes() {
    return new Object[][] {{false}, {true}};
  }

  @Test(dataProvider = "retentionModes")
  public void deletesOnlyExpiredRecordsIncludingLegacyDateOnlyRows(boolean deleteAllInfoEmails) {
    var now = LocalDateTime.of(2026, 12, 2, 3, 15);
    try (var factory =
            new Configuration()
                .addAnnotatedClass(CoreLogEntity.class)
                .addAnnotatedClass(CoreReportingEntity.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:retention;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .buildSessionFactory();
        var session = factory.openSession()) {
      var transaction = session.beginTransaction();
      for (var date : List.of(now.minusMonths(1).minusSeconds(1), now.minusMonths(1), now)) {
        var entry = new CoreLogEntity();
        entry.setCreatedDateTime(date);
        entry.setCreatedDate(date.toLocalDate());
        session.persist(entry);
      }
      var legacyLog = new CoreLogEntity();
      legacyLog.setCreatedDate(now.minusMonths(1).minusDays(1).toLocalDate());
      session.persist(legacyLog);
      for (String recipient : List.of("client@example.com", "info@softiq.cz", " INFO@SOFTIQ.CZ ")) {
        var cutoff = recipient.contains("client") ? now.minusMonths(2) : now.minusWeeks(1);
        for (var date : List.of(cutoff.minusSeconds(1), cutoff, now)) {
          var email = new CoreReportingEntity();
          email.setEmailTo(recipient);
          email.setCreatedDateTime(date);
          email.setCreatedDate(date.toLocalDate());
          session.persist(email);
        }
        var legacyEmail = new CoreReportingEntity();
        legacyEmail.setEmailTo(recipient);
        legacyEmail.setCreatedDate(cutoff.minusDays(1).toLocalDate());
        session.persist(legacyEmail);
      }
      session.flush();
      new DataRetentionComponent(session).deleteExpiredRecords(now, deleteAllInfoEmails);
      session.clear();
      assertEquals(
          session.createQuery("from CoreLogEntity", CoreLogEntity.class).getResultList().size(), 2);
      var remaining =
          session
              .createQuery("from CoreReportingEntity", CoreReportingEntity.class)
              .getResultList();
      assertEquals(remaining.size(), deleteAllInfoEmails ? 2 : 6);
      if (deleteAllInfoEmails) {
        org.testng.Assert.assertTrue(
            remaining.stream().allMatch(email -> email.getEmailTo().equals("client@example.com")));
      }
      for (var email : remaining) {
        var cutoff = email.getEmailTo().contains("client") ? now.minusMonths(2) : now.minusWeeks(1);
        org.testng.Assert.assertFalse(email.getCreatedDateTime().isBefore(cutoff));
      }
      transaction.rollback();
    }
  }
}
