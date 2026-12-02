package cz.softiq.service.watchdog.service.retention;

import cz.softiq.common.base.model.IBaseService;
import cz.softiq.core.configuration.IBeanProvider;

public interface IDataRetentionService extends IBeanProvider, IBaseService {
  private DataRetentionService getDataRetentionService() {
    return getBean(DataRetentionService.class);
  }

  default void deleteExpiredOffers() {
    getDataRetentionService().deleteExpiredOffers();
  }

  default void deleteExpiredRecords() {
    getDataRetentionService().deleteExpiredRecords();
  }

  default void deleteExpiredRecords(boolean deleteAllInfoEmails) {
    getDataRetentionService().deleteExpiredRecords(deleteAllInfoEmails);
  }
}
