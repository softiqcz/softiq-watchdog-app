package cz.softiq.service.watchdog.service.emailstats;

import static org.testng.Assert.*;

import cz.softiq.core.clients.CoreClientEntity;
import cz.softiq.core.email.CoreReportingEntity;
import cz.softiq.service.watchdog.entity.WatchDogMembershipEntity;
import cz.softiq.service.watchdog.model.enums.MembershipEnum;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.hibernate.Session;
import org.hibernate.cfg.Configuration;
import org.jsoup.Jsoup;
import org.springframework.test.util.ReflectionTestUtils;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

public class DailyEmailSummaryComponentTest {
  @Test
  public void countsTodaysEmailsOnceUsingLatestActiveMembershipAndExcludesOtherRecipients() {
    var start = LocalDateTime.of(2026, 12, 2, 0, 0);
    var end = start.withHour(19).withMinute(55);
    try (var factory =
            new Configuration()
                .addAnnotatedClass(CoreClientEntity.class)
                .addAnnotatedClass(CoreReportingEntity.class)
                .addAnnotatedClass(WatchDogMembershipEntity.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:emailSummary")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .buildSessionFactory();
        var session = factory.openSession()) {
      var transaction = session.beginTransaction();
      var premium = client(session, "premium@example.com");
      membership(session, premium, MembershipEnum.PROFESSIONAL, false);
      membership(session, premium, MembershipEnum.PREMIUM, true);
      var professional = client(session, "professional@example.com");
      membership(session, professional, MembershipEnum.PREMIUM, true);
      membership(session, professional, MembershipEnum.PROFESSIONAL, true);
      var basic = client(session, "basic@example.com");
      membership(session, basic, MembershipEnum.BASIC, true);
      membership(session, client(session, "standard@example.com"), MembershipEnum.STANDARD, true);
      membership(session, client(session, "inactive@example.com"), MembershipEnum.BASIC, false);
      membership(session, client(session, "info@softiq.cz"), MembershipEnum.PREMIUM, true);
      email(session, " PREMIUM@EXAMPLE.COM ", start);
      email(session, "premium@example.com", end.minusNanos(1000000000));
      email(session, "premium@example.com", start.minusSeconds(1));
      email(session, "premium@example.com", end);
      email(session, "premium@example.com", end.plusSeconds(1));
      for (int i = 0; i < 3; i++) email(session, "professional@example.com", start.plusHours(12));
      email(session, "basic@example.com", start.plusHours(12));
      email(session, "standard@example.com", start.plusHours(12));
      email(session, "inactive@example.com", start.plusHours(12));
      email(session, "INFO@SOFTIQ.CZ", start.plusHours(12));
      email(session, "unknown@example.com", start.plusHours(12));
      email(session, null, start.plusHours(12));
      session.flush();
      var component = new DailyEmailSummaryComponent(session, new SpringTemplateEngine());
      assertEquals(
          component.countEmails(start, end),
          Map.of(
              MembershipEnum.PREMIUM,
              2L,
              MembershipEnum.PROFESSIONAL,
              3L,
              MembershipEnum.BASIC,
              1L));
      assertEquals(
          component.countEmails(start.plusDays(1), end.plusDays(1)),
          Map.of(
              MembershipEnum.PREMIUM,
              0L,
              MembershipEnum.PROFESSIONAL,
              0L,
              MembershipEnum.BASIC,
              0L));
      transaction.rollback();
    }
  }

  @DataProvider
  public Object[][] reportCounts() {
    return new Object[][] {
      {
        Map.of(
            MembershipEnum.PREMIUM, 12L, MembershipEnum.PROFESSIONAL, 0L, MembershipEnum.BASIC, 3L)
      },
      {
        Map.of(
            MembershipEnum.PREMIUM, 0L, MembershipEnum.PROFESSIONAL, 0L, MembershipEnum.BASIC, 0L)
      }
    };
  }

  @Test(dataProvider = "reportCounts")
  public void rendersBrandedTemplateAndSendsOnlyToConfiguredAdmin(
      Map<MembershipEnum, Long> counts) {
    var resolver = new ClassLoaderTemplateResolver();
    resolver.setPrefix("templates/");
    resolver.setTemplateMode("HTML");
    resolver.setCharacterEncoding("UTF-8");
    var engine = new SpringTemplateEngine();
    engine.setTemplateResolver(resolver);
    var sent = new ArrayList<List<String>>();
    var component =
        new DailyEmailSummaryComponent(null, engine) {
          @Override
          public Map<MembershipEnum, Long> countEmails(LocalDateTime start, LocalDateTime end) {
            assertEquals(start, end.toLocalDate().atStartOfDay());
            return counts;
          }

          @Override
          public void sendEmail(
              String subject,
              String body,
              String to,
              String from,
              String personalFrom,
              String replyTo,
              String copyTo) {
            assertNull(replyTo);
            assertNull(copyTo);
            sent.add(List.of(subject, body, to, from, personalFrom));
          }
        };
    ReflectionTestUtils.setField(component, "sender", "mailer@softiq.cz");
    ReflectionTestUtils.setField(component, "recipient", "info@softiq.cz");
    component.sendDailyEmailSummary();
    assertEquals(sent.size(), 1);
    assertTrue(sent.getFirst().get(0).startsWith("Denní přehled odeslaných e-mailů – "));
    assertEquals(sent.getFirst().get(2), "info@softiq.cz");
    assertEquals(sent.getFirst().get(3), "mailer@softiq.cz");
    assertEquals(sent.getFirst().get(4), "SOFTIQ");
    var html = Jsoup.parse(sent.getFirst().get(1));
    var rows = html.select("table tr");
    assertEquals(rows.size(), 5);
    var memberships =
        List.of(MembershipEnum.PREMIUM, MembershipEnum.PROFESSIONAL, MembershipEnum.BASIC);
    for (int i = 0; i < memberships.size(); i++) {
      var cells = rows.get(i + 1).select("td");
      assertEquals(cells.get(0).text(), memberships.get(i).name());
      assertEquals(cells.get(1).text(), counts.get(memberships.get(i)).toString());
    }
    assertEquals(
        rows.last().select("td").last().text(),
        Long.toString(counts.values().stream().mapToLong(Long::longValue).sum()));
    assertTrue(html.text().contains("Europe/Prague"));
    assertTrue(html.select(".footer").text().contains("Denní statistiky"));
    assertFalse(html.text().contains("Testovací sada"));
  }

  private CoreClientEntity client(Session session, String email) {
    var client = new CoreClientEntity();
    client.setEmail(email);
    client.setClientName(email);
    session.persist(client);
    return client;
  }

  private void membership(
      Session session, CoreClientEntity client, MembershipEnum membership, boolean active) {
    var entity = new WatchDogMembershipEntity();
    entity.setClient(client);
    entity.setMembership(membership);
    entity.setIsActive(active);
    session.persist(entity);
  }

  private void email(Session session, String recipient, LocalDateTime time) {
    var email = new CoreReportingEntity();
    email.setEmailTo(recipient);
    email.setCreatedDateTime(time);
    email.setCreatedDate(time.toLocalDate());
    email.setSubject("Report hlídacího psa");
    email.setBody("Body is not needed for statistics");
    session.persist(email);
  }
}
