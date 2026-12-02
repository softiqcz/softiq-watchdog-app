package cz.softiq.service.watchdog.service.emailstats;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
class DailyEmailSummaryService {
  private final DailyEmailSummaryComponent component;

  void sendDailyEmailSummary() {
    component.sendDailyEmailSummary();
  }
}
