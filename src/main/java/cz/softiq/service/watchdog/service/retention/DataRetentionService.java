package cz.softiq.service.watchdog.service.retention;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class DataRetentionService {
  private final DataRetentionComponent component;

  @Transactional
  void deleteExpiredOffers() {
    component.deleteExpiredOffers();
  }

  @Transactional
  void deleteExpiredRecords() {
    component.deleteExpiredRecords();
  }

  @Transactional
  void deleteExpiredRecords(boolean deleteAllInfoEmails) {
    component.deleteExpiredRecords(deleteAllInfoEmails);
  }
}
