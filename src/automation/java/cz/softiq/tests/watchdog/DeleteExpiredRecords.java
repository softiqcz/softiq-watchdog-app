package cz.softiq.tests.watchdog;

import cz.softiq.service.watchdog.service.retention.IDataRetentionService;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.testng.AbstractTestNGSpringContextTests;
import org.testng.annotations.Optional;
import org.testng.annotations.Parameters;
import org.testng.annotations.Test;

@SpringBootTest(classes = cz.softiq.watchdog.WatchdogApplication.class)
public class DeleteExpiredRecords extends AbstractTestNGSpringContextTests
    implements IDataRetentionService {
  @Test
  @Parameters("deleteAllInfoEmails")
  public void deleteExpiredLogsAndEmails(@Optional("false") boolean deleteAllInfoEmails) {
    deleteExpiredRecords(deleteAllInfoEmails);
  }

  @Test
  @Parameters("deleteOldOffers")
  public void deleteExpiredWatchdogOffers(@Optional("false") boolean deleteOldOffers) {
    if (deleteOldOffers) {
      deleteExpiredOffers();
    }
  }
}
