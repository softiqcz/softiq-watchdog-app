package cz.softiq.tests.base;

import static org.mockito.Mockito.*;
import static org.testng.Assert.*;

import java.util.HashMap;
import org.testng.ITestNGMethod;
import org.testng.ITestResult;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

public class SuiteConfigurationFailureListenerTest {
  @BeforeMethod
  public void resetState() {
    TestSuiteReportState.reset("Professional Sync");
  }

  @AfterMethod
  public void clearState() {
    TestSuiteReportState.reset("Test suite");
  }

  @Test
  public void chromeStartupFailureAppearsOnceInSuiteErrorsDespiteSkippedSync() {
    var result = mock(ITestResult.class);
    var method = mock(ITestNGMethod.class);
    var attributes = new HashMap<String, Object>();
    when(result.getMethod()).thenReturn(method);
    when(method.getMethodName()).thenReturn("createDriver");
    when(result.getThrowable())
        .thenReturn(new IllegalStateException("Chrome instance exited <details>"));
    when(result.getAttribute(anyString())).thenAnswer(call -> attributes.get(call.getArgument(0)));
    doAnswer(
            call -> {
              attributes.put(call.getArgument(0), call.getArgument(1));
              return null;
            })
        .when(result)
        .setAttribute(anyString(), any());
    var listener = new SuiteConfigurationFailureListener();
    listener.onConfigurationFailure(result);
    listener.onConfigurationFailure(result);
    assertEquals(TestSuiteReportState.EXCEPTIONS.size(), 1);
    var error = TestSuiteReportState.EXCEPTIONS.getFirst();
    assertTrue(error.contains("Configuration FAILED"));
    assertTrue(error.contains("createDriver"));
    assertTrue(error.contains("Chrome instance exited &lt;details&gt;"));
    assertTrue(TestSuiteReportState.SUCCESS_MESSAGES.isEmpty());
  }

  @Test
  public void reportingSetupFailureDoesNotTryToStartABrowserForAScreenshot() {
    TestSuiteReportState.EXCEPTIONS.add("ChromeDriver failed before sync");
    var base =
        new MainBrowserTestClass() {
          @Override
          public String getScreenshotMessage() {
            fail("Screenshot must not be requested when the browser never started");
            return null;
          }
        };
    base.includeScreenshotOnFailure();
    assertEquals(TestSuiteReportState.EXCEPTIONS.size(), 1);
    assertEquals(base.exceptionCountBeforeMethod, 1);
  }
}
