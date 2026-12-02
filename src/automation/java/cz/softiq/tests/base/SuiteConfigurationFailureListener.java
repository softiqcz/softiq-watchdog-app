package cz.softiq.tests.base;

import org.springframework.web.util.HtmlUtils;
import org.testng.IConfigurationListener;
import org.testng.ITestResult;

/** Keeps setup failures visible in the persisted suite report even when tests are skipped. */
public class SuiteConfigurationFailureListener implements IConfigurationListener {
  private static final String RECORDED =
      SuiteConfigurationFailureListener.class.getName() + ".recorded";

  @Override
  public void onConfigurationFailure(ITestResult result) {
    if (Boolean.TRUE.equals(result.getAttribute(RECORDED))) {
      return;
    }
    result.setAttribute(RECORDED, true);
    Throwable failure = result.getThrowable();
    String detail = failure == null ? "Unknown configuration failure" : failure.toString();
    TestSuiteReportState.EXCEPTIONS.add(
        "<p style=\"color: red; font-weight: bold;\">Configuration FAILED – "
            + HtmlUtils.htmlEscape(result.getMethod().getMethodName())
            + ": "
            + HtmlUtils.htmlEscape(detail)
            + "</p>");
  }
}
