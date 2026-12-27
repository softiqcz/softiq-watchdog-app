package cz.softiq.common.browser;

import static org.testng.Assert.*;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.openqa.selenium.SessionNotCreatedException;
import org.testng.annotations.Test;

public class DriverFactoryTest {
  @Test
  public void headlessPipeOptionsDoNotUseADebugPortOrADisplay() {
    var options = DriverFactory.buildChromeOptions(Path.of("/tmp/isolated-profile"), true);
    var chrome = (java.util.Map<?, ?>) options.asMap().get("goog:chromeOptions");
    var arguments = (List<?>) chrome.get("args");
    assertTrue(arguments.contains("--headless=new"));
    assertTrue(arguments.contains("--remote-debugging-pipe"));
    assertTrue(arguments.contains("--user-data-dir=/tmp/isolated-profile"));
    assertFalse(
        arguments.stream().anyMatch(arg -> arg.toString().startsWith("--remote-debugging-port")));
    var headed =
        (java.util.Map<?, ?>)
            DriverFactory.buildChromeOptions(Path.of("/tmp/gui-profile"), false)
                .asMap()
                .get("goog:chromeOptions");
    assertFalse(((List<?>) headed.get("args")).contains("--headless=new"));
  }

  @Test
  public void transientStartupFailureIsRetriedOnce() {
    var calls = new AtomicInteger();
    DriverFactory.startWithRetry(
        () -> {
          if (calls.incrementAndGet() == 1)
            throw new SessionNotCreatedException("temporary failure");
        });
    assertEquals(calls.get(), 2);
  }

  @Test
  public void persistentFailureStopsAfterTwoAttemptsAndPreservesBothErrors() {
    var calls = new AtomicInteger();
    var failure =
        expectThrows(
            SessionNotCreatedException.class,
            () ->
                DriverFactory.startWithRetry(
                    () -> {
                      throw new SessionNotCreatedException("failure " + calls.incrementAndGet());
                    }));
    assertEquals(calls.get(), 2);
    assertTrue(failure.getMessage().contains("failure 2"));
    assertEquals(failure.getSuppressed().length, 1);
    assertTrue(failure.getSuppressed()[0].getMessage().contains("failure 1"));
  }

  @Test
  public void unrelatedErrorsAreNotRetried() {
    var calls = new AtomicInteger();
    expectThrows(
        IllegalStateException.class,
        () ->
            DriverFactory.startWithRetry(
                () -> {
                  calls.incrementAndGet();
                  throw new IllegalStateException("invalid configuration");
                }));
    assertEquals(calls.get(), 1);
  }
}
