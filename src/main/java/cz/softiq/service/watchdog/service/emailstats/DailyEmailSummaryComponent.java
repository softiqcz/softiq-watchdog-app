package cz.softiq.service.watchdog.service.emailstats;

import cz.softiq.core.email.ICoreEmailService;
import cz.softiq.service.watchdog.model.enums.MembershipEnum;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Component
@RequiredArgsConstructor
@Slf4j
class DailyEmailSummaryComponent implements ICoreEmailService {
  private final EntityManager entityManager;
  private final TemplateEngine templateEngine;

  @Value("${spring.mail.username}")
  private String sender;

  @Value("${softiq.reporting.daily-email-recipient:info@softiq.cz}")
  private String recipient;

  public void sendDailyEmailSummary() {
    var now = LocalDateTime.now(ZoneId.of("Europe/Prague"));
    var counts = countEmails(now.toLocalDate().atStartOfDay(), now);
    var context = new Context(Locale.forLanguageTag("cs-CZ"));
    context.setVariable("reportDate", now.format(DateTimeFormatter.ofPattern("d. M. yyyy")));
    context.setVariable("reportTime", now.format(DateTimeFormatter.ofPattern("HH:mm")));
    context.setVariable(
        "rows",
        List.of(
            Map.of("membership", "PREMIUM", "count", counts.get(MembershipEnum.PREMIUM)),
            Map.of("membership", "PROFESSIONAL", "count", counts.get(MembershipEnum.PROFESSIONAL)),
            Map.of("membership", "BASIC", "count", counts.get(MembershipEnum.BASIC))));
    context.setVariable("total", counts.values().stream().mapToLong(Long::longValue).sum());
    context.setVariable("reportFooterNote", "Denní přehled odeslaných e-mailů podle členství.");
    String content = templateEngine.process("email/daily-email-summary.html", context);
    sendEmail(
        "Denní přehled odeslaných e-mailů – " + context.getVariable("reportDate"),
        content,
        recipient,
        sender,
        "SOFTIQ",
        null,
        null);
    log.info(
        "Daily sent email summary for {} sent to {}: {}", now.toLocalDate(), recipient, counts);
  }

  public Map<MembershipEnum, Long> countEmails(LocalDateTime start, LocalDateTime end) {
    var counts = new EnumMap<MembershipEnum, Long>(MembershipEnum.class);
    var memberships =
        List.of(MembershipEnum.PREMIUM, MembershipEnum.PROFESSIONAL, MembershipEnum.BASIC);
    memberships.forEach(membership -> counts.put(membership, 0L));
    var rows =
        entityManager
            .createQuery(
                "select m.membership, count(e.id) from CoreReportingEntity e, WatchDogMembershipEntity m "
                    + "where e.createdDateTime >= :start and e.createdDateTime < :end "
                    + "and lower(trim(e.emailTo)) = lower(trim(m.client.email)) "
                    + "and lower(trim(e.emailTo)) <> :adminRecipient "
                    + "and m.isActive = true and m.membership in :memberships "
                    + "and m.id = (select max(other.id) from WatchDogMembershipEntity other "
                    + "where other.isActive = true "
                    + "and lower(trim(other.client.email)) = lower(trim(e.emailTo))) "
                    + "group by m.membership",
                Object[].class)
            .setParameter("start", start)
            .setParameter("end", end)
            .setParameter("adminRecipient", "info@softiq.cz")
            .setParameter("memberships", memberships)
            .getResultList();
    rows.forEach(row -> counts.put((MembershipEnum) row[0], ((Number) row[1]).longValue()));
    return counts;
  }
}
