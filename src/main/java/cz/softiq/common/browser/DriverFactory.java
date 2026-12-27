package cz.softiq.common.browser;

import com.codeborne.selenide.Configuration;
import com.codeborne.selenide.Selenide;
import com.codeborne.selenide.WebDriverRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.SessionNotCreatedException;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeDriverService;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.chromium.ChromiumDriverLogLevel;

@Slf4j
public final class DriverFactory {

  private static final ThreadLocal<WebDriver> DRIVERS = new ThreadLocal<>();
  private static final ThreadLocal<Path> PROFILE_DIRECTORIES = new ThreadLocal<>();
  private static final Duration PAGE_LOAD_TIMEOUT = Duration.ofSeconds(60);
  private static final Duration SCRIPT_TIMEOUT = Duration.ofSeconds(30);
  private static final Dimension BROWSER_SIZE = new Dimension(1200, 800);
  private static final ThreadLocal<ChromeDriverService> SERVICES = new ThreadLocal<>();
  private static final boolean HEADLESS =
      Boolean.parseBoolean(
          System.getProperty(
              "softiq.browser.headless",
              System.getenv().getOrDefault("SOFTIQ_BROWSER_HEADLESS", "false")));

  static {
    Configuration.browser = "chrome";
    Configuration.headless = HEADLESS;
    Configuration.reopenBrowserOnFail = false;
    Configuration.pageLoadTimeout = PAGE_LOAD_TIMEOUT.toMillis();
    Configuration.timeout = Duration.ofSeconds(resolveWaitTimeoutSeconds()).toMillis();
    Configuration.pollingInterval = 200;
    Configuration.browserSize = null;
    Configuration.remote = null;
  }

  private DriverFactory() {}

  public static void initDriver() {
    startWithRetry(DriverFactory::startDriver);
  }

  static void startWithRetry(Runnable start) {
    SessionNotCreatedException firstFailure = null;
    for (int attempt = 1; attempt <= 2; attempt++) {
      try {
        start.run();
        return;
      } catch (SessionNotCreatedException failure) {
        if (attempt == 2) {
          failure.addSuppressed(firstFailure);
          throw failure;
        }
        firstFailure = failure;
        log.warn("Chrome startup failed; retrying once with a fresh profile", failure);
      }
    }
  }

  private static void startDriver() {
    if (DRIVERS.get() != null) {
      throw new IllegalStateException("WebDriver is already initialized for this thread.");
    }

    Path profileDirectory = createProfileDirectory();
    PROFILE_DIRECTORIES.set(profileDirectory);

    try {
      ChromeOptions options = buildChromeOptions(profileDirectory, HEADLESS);
      Path diagnostics =
          Path.of(
              System.getProperty(
                  "softiq.browser.log-dir",
                  System.getenv().getOrDefault("SOFTIQ_BROWSER_LOG_DIR", "build/browser-logs")));
      Files.createDirectories(diagnostics);
      Path driverLog = diagnostics.resolve(profileDirectory.getFileName() + ".log");
      ChromeDriverService service =
          new ChromeDriverService.Builder()
              .withLogFile(driverLog.toFile())
              .withLogLevel(ChromiumDriverLogLevel.WARNING)
              .withReadableTimestamp(true)
              .build();
      SERVICES.set(service);
      log.info("Starting Chrome headless={}, startup diagnostics={}", HEADLESS, driverLog);
      ChromeDriver driver = new ChromeDriver(service, options);
      DRIVERS.set(driver);

      driver.manage().timeouts().pageLoadTimeout(PAGE_LOAD_TIMEOUT);
      driver.manage().timeouts().scriptTimeout(SCRIPT_TIMEOUT);
      driver.manage().window().setSize(BROWSER_SIZE);
      WebDriverRunner.setWebDriver(driver);

      log.info(
          "ChromeDriver started for thread {} using profile {} with headless={}",
          Thread.currentThread().threadId(),
          profileDirectory,
          HEADLESS);
    } catch (IOException e) {
      quitDriver();
      throw new IllegalStateException("Unable to create Chrome startup diagnostics", e);
    } catch (RuntimeException e) {
      quitDriver();
      throw e;
    }
  }

  public static void quitDriver() {
    WebDriver driver = DRIVERS.get();
    Path profileDirectory = PROFILE_DIRECTORIES.get();

    try {
      if (WebDriverRunner.hasWebDriverStarted()) {
        Selenide.closeWebDriver();
        log.info("ChromeDriver quit for thread {}", Thread.currentThread().threadId());
      } else if (driver != null) {
        driver.quit();
        log.info("ChromeDriver quit for thread {}", Thread.currentThread().threadId());
      }
    } catch (Exception e) {
      log.warn(
          "Failed to quit ChromeDriver cleanly for thread {}",
          Thread.currentThread().threadId(),
          e);
    } finally {
      ChromeDriverService service = SERVICES.get();
      try {
        if (service != null) service.stop();
      } catch (RuntimeException e) {
        log.warn("Failed to stop ChromeDriver service cleanly", e);
      } finally {
        SERVICES.remove();
      }
      DRIVERS.remove();
      PROFILE_DIRECTORIES.remove();
      deleteDirectory(profileDirectory);
    }
  }

  static ChromeOptions buildChromeOptions(Path profileDirectory, boolean headless) {
    ChromeOptions options = new ChromeOptions();
    String chromeBinary = resolveChromeBinary();
    if (chromeBinary != null) {
      options.setBinary(chromeBinary);
    }

    if (headless) {
      options.addArguments("--headless=new");
    }
    options.addArguments("--remote-debugging-pipe");
    options.addArguments("--no-sandbox");
    options.addArguments("--disable-dev-shm-usage");
    options.addArguments("--disable-gpu");
    options.addArguments("--window-size=1200,800");
    options.addArguments("--disable-notifications");
    options.addArguments("--disable-popup-blocking");
    options.addArguments("--disable-extensions");
    options.addArguments("--disable-search-engine-choice-screen");
    options.addArguments("--no-first-run");
    options.addArguments("--no-default-browser-check");
    options.addArguments("--password-store=basic");
    options.addArguments("--use-mock-keychain");
    options.addArguments("--user-data-dir=" + profileDirectory.toAbsolutePath());

    Map<String, Object> prefs = new HashMap<>();
    prefs.put("profile.default_content_setting_values.notifications", 2);
    prefs.put("credentials_enable_service", false);
    prefs.put("profile.password_manager_enabled", false);
    options.setExperimentalOption("prefs", prefs);

    return options;
  }

  private static String resolveChromeBinary() {
    String systemPropertyBinary = System.getProperty("chrome.binary.path");
    if (systemPropertyBinary != null && !systemPropertyBinary.isBlank()) {
      return systemPropertyBinary;
    }

    String environmentBinary = System.getenv("CHROME_BIN");
    if (environmentBinary != null && !environmentBinary.isBlank()) {
      return environmentBinary;
    }

    return null;
  }

  private static long resolveWaitTimeoutSeconds() {
    return Long.parseLong(
        System.getProperty(
            "ui.wait.timeout.seconds",
            System.getenv().getOrDefault("UI_WAIT_TIMEOUT_SECONDS", "15")));
  }

  private static Path createProfileDirectory() {
    try {
      return Files.createTempDirectory("chrome-profile-");
    } catch (IOException e) {
      throw new IllegalStateException("Unable to create an isolated Chrome profile directory.", e);
    }
  }

  private static void deleteDirectory(Path directory) {
    if (directory == null || !Files.exists(directory)) {
      return;
    }

    try (var walk = Files.walk(directory)) {
      walk.sorted((left, right) -> right.compareTo(left)).forEach(DriverFactory::deletePathQuietly);
    } catch (IOException e) {
      log.warn("Failed to delete Chrome profile directory {}", directory, e);
    }
  }

  private static void deletePathQuietly(Path path) {
    try {
      Files.deleteIfExists(path);
    } catch (IOException e) {
      log.warn("Failed to delete path {}", path, e);
    }
  }
}
