package cz.softiq.service.watchdog.service.emailstats;

import cz.softiq.common.base.model.IBaseService;
import cz.softiq.core.configuration.IBeanProvider;

public interface IDailyEmailSummaryService extends IBeanProvider, IBaseService {
  private DailyEmailSummaryService getDailyEmailSummaryService() {
    return getBean(DailyEmailSummaryService.class);
  }

  default void sendDailyEmailSummary() {
    getDailyEmailSummaryService().sendDailyEmailSummary();
  }
}
