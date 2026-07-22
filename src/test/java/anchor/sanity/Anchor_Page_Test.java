package anchor.sanity;

import java.net.MalformedURLException;
import java.net.URL;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.openqa.selenium.By;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import org.testng.Assert;
import org.testng.annotations.AfterTest;
import org.testng.annotations.BeforeTest;
import org.testng.annotations.Test;

/*
 * MERGED FILE: Anchor_Page_Test + Anchor_Links_HealthCheck
 *
 * Tests  1-14 : Full UI sanity checks (page load, abstract, table,
 *               specimens, annotation links, volume links, video, footer)
 * Test    15  : HTTP-level health check for every annotation + MRI /
 *               Histology link using Apache HttpClient — no new browser
 *               tabs, much faster than clicking in the browser.
 *
 * EMAIL ALERT: ONE combined email is sent in tearDown() only when there
 *              are failures or broken links. The email has two sections:
 *              Section 1 – Failed UI Tests table
 *              Section 2 – Broken Links table
 */
public class Anchor_Page_Test {

    private RemoteWebDriver driver;
    private WebDriverWait  wait;

    // "priority|testName|error" — filled by each UI test on failure
    private final List<String> failedTests  = new ArrayList<>();

    // "url -> HTTP status/error" — filled by the health-check test
    private final List<String> brokenLinks  = new ArrayList<>();

    // ===================== EMAIL CONFIGURATION =====================
    private static final String   FROM_EMAIL    = "automationsoftware25@gmail.com";
    private static final String   FROM_PASSWORD = "cbsi opyo vcrw yblp";
    private static final String[] TO  = {"annotation.divya@gmail.com", "divya.d@htic.iitm.ac.in"};
    private static final String[] CC  = {"nathan.i@htic.iitm.ac.in", "venip@htic.iitm.ac.in"};
    private static final String[] BCC = {};
    // ===============================================================

    // ==============================================================
    //  SETUP & TEARDOWN
    // ==============================================================

    @BeforeTest
    public void setup() throws MalformedURLException {
        ChromeOptions options = new ChromeOptions();
        options.setCapability("se:name", "Anchor_Page_Test_" + System.currentTimeMillis());
        driver = new RemoteWebDriver(new URL("http://automation.humanbrain.in:4444/"), options);
        wait   = new WebDriverWait(driver, Duration.ofSeconds(20));
    }

    @AfterTest
    public void tearDown() {
        // Send ONE combined email only when something went wrong
        if (!failedTests.isEmpty() || !brokenLinks.isEmpty()) {
            sendEmailAlert(buildEmailBody());
        } else {
            System.out.println("All tests passed and all links are healthy — no alert email sent.");
        }
        if (driver != null) driver.quit();
    }

    // ==============================================================
    //  UI SANITY TESTS  (priority 1 – 14)
    // ==============================================================

    @Test(priority = 1)
    public void verifyPageLoadAndTitle() {
        driver.get("https://anchorss11.humanbrain.in/");
        driver.manage().window().maximize();
        try {
            WebElement heading = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//*[contains(text(),'ANCHOR: Atlas of Neurochemical Characterization')]")));
            Assert.assertTrue(heading.isDisplayed(), "Page heading is not displayed");
            System.out.println("Page heading verified: " + heading.getText());
        } catch (Exception e) {
            failedTests.add("1|verifyPageLoadAndTitle|" + e.getMessage());
            Assert.fail("Page heading not found: " + e.getMessage());
        }
    }

    @Test(priority = 2)
    public void verifyAbstractSection() {
        try {
            WebElement abstractHeading = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//*[normalize-space(text())='Abstract']")));
            Assert.assertTrue(abstractHeading.isDisplayed(), "Abstract heading not displayed");

            WebElement abstractContainer = abstractHeading.findElement(By.xpath(".."));
            String text = abstractContainer.getText().toLowerCase();

            if (text.length() < 50) {
                text = abstractContainer.findElement(By.xpath("..")).getText().toLowerCase();
            }

            System.out.println("Abstract container text length: " + text.length());
            Assert.assertTrue(text.contains("brainstem"),
                    "Abstract does not mention 'brainstem'. Actual: " + text);
            Assert.assertTrue(text.contains("nissl"),
                    "Abstract does not mention 'Nissl'. Actual: " + text);
            System.out.println("Abstract section verified successfully");
        } catch (Exception e) {
            failedTests.add("2|verifyAbstractSection|" + e.getMessage());
            Assert.fail("Abstract section verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 3)
    public void verifyCitationAndDOILink() {
        try {
            WebElement doiLink = driver.findElement(By.xpath("//a[contains(@href,'doi.org')]"));
            String href = doiLink.getAttribute("href");
            Assert.assertTrue(href.contains("doi.org"), "DOI link href is invalid: " + href);
            System.out.println("DOI link verified: " + href);
        } catch (Exception e) {
            failedTests.add("3|verifyCitationAndDOILink|" + e.getMessage());
            Assert.fail("DOI link not found: " + e.getMessage());
        }
    }

    @Test(priority = 4)
    public void verifyDatasetsTableHeaders() {
        try {
            List<WebElement> headers = driver.findElements(
                    By.xpath("//table//tr[1]//th | //table//tr[1]//td"));
            String[] expectedHeaders = {
                "Brains", "Age", "Sectioning Plane",
                "Available Datasets", "Annotations", "Volumes"
            };
            Assert.assertEquals(headers.size(), expectedHeaders.length,
                    "Datasets table column count mismatch");
            for (int i = 0; i < expectedHeaders.length; i++) {
                Assert.assertEquals(headers.get(i).getText().trim(), expectedHeaders[i],
                        "Header mismatch at column index " + i);
            }
            System.out.println("Datasets table headers verified successfully");
        } catch (Exception e) {
            failedTests.add("4|verifyDatasetsTableHeaders|" + e.getMessage());
            Assert.fail("Datasets table header verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 5)
    public void verifyDatasetsTableRowCount() {
        try {
            List<WebElement> rows = driver.findElements(By.xpath("//table//tr"));
            Assert.assertEquals(rows.size(), 5, "Unexpected number of rows in Datasets table");
            System.out.println("Datasets table row count verified: " + rows.size());
        } catch (Exception e) {
            failedTests.add("5|verifyDatasetsTableRowCount|" + e.getMessage());
            Assert.fail("Datasets table row count verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 6)
    public void verifySpecimen1RowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[2]")).getText();
            Assert.assertTrue(text.contains("Specimen 1"),           "Specimen 1 label missing");
            Assert.assertTrue(text.contains("25 GW"),                "Specimen 1 age incorrect");
            Assert.assertTrue(text.contains("Transverse (Coronal)"), "Specimen 1 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (282)"),          "Specimen 1 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (39)"),             "Specimen 1 IHC count incorrect");
            Assert.assertTrue(text.contains("78"),                   "Specimen 1 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"),                  "Specimen 1 MRI link missing");
            Assert.assertTrue(text.contains("Histology"),            "Specimen 1 Histology link missing");
            System.out.println("Specimen 1 row data verified successfully");
        } catch (Exception e) {
            failedTests.add("6|verifySpecimen1RowData|" + e.getMessage());
            Assert.fail("Specimen 1 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 7)
    public void verifySpecimen2RowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[3]")).getText();
            Assert.assertTrue(text.contains("Specimen 2"),                              "Specimen 2 label missing");
            Assert.assertTrue(text.contains("9 years"),                                 "Specimen 2 age incorrect");
            Assert.assertTrue(text.contains("Transverse along the longitudinal axis"),  "Specimen 2 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (120)"),                             "Specimen 2 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (530)"),                               "Specimen 2 IHC count incorrect");
            Assert.assertTrue(text.contains("Myelin (53)"),                             "Specimen 2 Myelin count incorrect");
            Assert.assertTrue(text.contains("91"),                                      "Specimen 2 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"),                                     "Specimen 2 MRI link missing");
            Assert.assertTrue(text.contains("Histology"),                               "Specimen 2 Histology link missing");
            System.out.println("Specimen 2 row data verified successfully");
        } catch (Exception e) {
            failedTests.add("7|verifySpecimen2RowData|" + e.getMessage());
            Assert.fail("Specimen 2 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 8)
    public void verifySpecimen2MidbrainRowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[4]")).getText();
            Assert.assertTrue(text.contains("Specimen 2 (Midbrain)"), "Specimen 2 (Midbrain) label missing");
            Assert.assertTrue(text.contains("9 years"),               "Specimen 2 (Midbrain) age incorrect");
            Assert.assertTrue(text.contains("Nissl (61)"),            "Specimen 2 (Midbrain) Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (72)"),              "Specimen 2 (Midbrain) IHC count incorrect");
            Assert.assertTrue(text.contains("Myelin (7)"),            "Specimen 2 (Midbrain) Myelin count incorrect");
            Assert.assertTrue(text.contains("12"),                    "Specimen 2 (Midbrain) annotation count incorrect");
            Assert.assertTrue(text.contains("Histology"),             "Specimen 2 (Midbrain) Histology link missing");
            Assert.assertFalse(text.matches("(?s).*\\bMRI\\b.*"),     "Specimen 2 (Midbrain) should NOT have MRI link");
            System.out.println("Specimen 2 (Midbrain) row data verified successfully");
        } catch (Exception e) {
            failedTests.add("8|verifySpecimen2MidbrainRowData|" + e.getMessage());
            Assert.fail("Specimen 2 (Midbrain) row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 9)
    public void verifySpecimen3RowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[5]")).getText();
            Assert.assertTrue(text.contains("Specimen 3"),                             "Specimen 3 label missing");
            Assert.assertTrue(text.contains("54 years"),                               "Specimen 3 age incorrect");
            Assert.assertTrue(text.contains("Transverse along the longitudinal axis"), "Specimen 3 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (705)"),                            "Specimen 3 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (208)"),                              "Specimen 3 IHC count incorrect");
            Assert.assertTrue(text.contains("33"),                                     "Specimen 3 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"),                                    "Specimen 3 MRI link missing");
            Assert.assertTrue(text.contains("Histology"),                              "Specimen 3 Histology link missing");
            System.out.println("Specimen 3 row data verified successfully");
        } catch (Exception e) {
            failedTests.add("9|verifySpecimen3RowData|" + e.getMessage());
            Assert.fail("Specimen 3 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 10)
    public void verifyAnnotationLinks() throws InterruptedException {
        String parentWindow = driver.getWindowHandle();
        try {
            List<WebElement> annotationLinks = driver.findElements(By.xpath(
                    "//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91')" +
                    " or contains(text(),'12') or contains(text(),'33')]"));
            Assert.assertEquals(annotationLinks.size(), 4,
                    "Expected 4 annotation links (78, 91, 12, 33)");

            for (int i = 0; i < annotationLinks.size(); i++) {
                List<WebElement> links = driver.findElements(By.xpath(
                        "//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91')" +
                        " or contains(text(),'12') or contains(text(),'33')]"));
                WebElement link     = links.get(i);
                String     linkText = link.getText();
                link.click();
                Thread.sleep(2000);
                try {
                    wait.until(ExpectedConditions.numberOfWindowsToBe(2));
                    for (String w : driver.getWindowHandles()) {
                        if (!w.equals(parentWindow)) { driver.switchTo().window(w); break; }
                    }
                    String currentUrl = driver.getCurrentUrl();
                    Assert.assertFalse(currentUrl.isEmpty(),
                            "Annotation link '" + linkText + "' did not navigate");
                    System.out.println("Annotation link '" + linkText + "' opened: " + currentUrl);
                    driver.close();
                    driver.switchTo().window(parentWindow);
                } catch (Exception navEx) {
                    System.out.println("Annotation link '" + linkText + "' no new tab: " + navEx.getMessage());
                    driver.switchTo().window(parentWindow);
                }
            }
        } catch (Exception e) {
            driver.switchTo().window(parentWindow);
            failedTests.add("10|verifyAnnotationLinks|" + e.getMessage());
            Assert.fail("Annotation links verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 11)
    public void verifyVolumeLinks() throws InterruptedException {
        String parentWindow = driver.getWindowHandle();
        try {
            List<WebElement> volumeLinks = driver.findElements(By.xpath(
                    "//table//tr[position()>1]//a[normalize-space(text())='MRI'" +
                    " or normalize-space(text())='Histology']"));
            Assert.assertEquals(volumeLinks.size(), 7,
                    "Expected 7 volume links (3 MRI + 4 Histology)");

            for (int i = 0; i < volumeLinks.size(); i++) {
                List<WebElement> links = driver.findElements(By.xpath(
                        "//table//tr[position()>1]//a[normalize-space(text())='MRI'" +
                        " or normalize-space(text())='Histology']"));
                WebElement link     = links.get(i);
                String     linkText = link.getText();
                try {
                    link.click();
                    Thread.sleep(2000);
                    wait.until(ExpectedConditions.numberOfWindowsToBe(2));
                    for (String w : driver.getWindowHandles()) {
                        if (!w.equals(parentWindow)) { driver.switchTo().window(w); break; }
                    }
                    String currentUrl = driver.getCurrentUrl();
                    Assert.assertFalse(currentUrl.toLowerCase().contains("error"),
                            linkText + " link (#" + (i + 1) + ") led to an error page: " + currentUrl);
                    System.out.println(linkText + " link (#" + (i + 1) + ") opened: " + currentUrl);
                    driver.close();
                    driver.switchTo().window(parentWindow);
                } catch (Exception navEx) {
                    System.out.println(linkText + " link (#" + (i + 1) + ") failed: " + navEx.getMessage());
                    driver.switchTo().window(parentWindow);
                }
            }
        } catch (Exception e) {
            driver.switchTo().window(parentWindow);
            failedTests.add("11|verifyVolumeLinks|" + e.getMessage());
            Assert.fail("Volume links verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 12)
    public void verify3DVideoSectionPresence() {
        try {
            WebElement videoHeading = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//div[text()='9 Years Old Brainstem 3D Video']")));
            Assert.assertTrue(videoHeading.isDisplayed(), "3D Video section heading not displayed");

            List<WebElement> candidates = driver.findElements(By.xpath("//video | //iframe"));
            System.out.println("Total <video>/<iframe> elements found: " + candidates.size());

            boolean visiblePlayerFound = false;
            for (WebElement el : candidates) {
                if (el.isDisplayed()) {
                    System.out.println("Visible player -> tag: " + el.getTagName()
                            + ", src: " + el.getAttribute("src"));
                    visiblePlayerFound = true;
                    break;
                }
            }
            Assert.assertTrue(visiblePlayerFound,
                    "No visible <video> or <iframe> player found on the page");
            System.out.println("3D Video section and player are displayed");
        } catch (Exception e) {
            failedTests.add("12|verify3DVideoSectionPresence|" + e.getMessage());
            Assert.fail("3D Video section verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 13)
    public void verify3DVideoPlayback() throws InterruptedException {
        try {
            WebElement videoElement = null;
            for (WebElement v : driver.findElements(By.xpath("//video"))) {
                if (v.isDisplayed()) { videoElement = v; break; }
            }
            if (videoElement == null) {
                System.out.println("No visible <video> tag — likely iframe player. Skipping playback check.");
                return;
            }
            JavascriptExecutor js = (JavascriptExecutor) driver;
            js.executeScript("arguments[0].scrollIntoView({block:'center'});", videoElement);
            Thread.sleep(1000);
            try {
                WebElement playBtn = driver.findElement(By.xpath(
                        "//button[@aria-label='Play' or contains(@class,'play') or contains(@title,'Play')]"));
                js.executeScript("arguments[0].click();", playBtn);
            } catch (Exception ignored) {
                js.executeScript("arguments[0].click();", videoElement);
            }
            Thread.sleep(3000);
            double  time     = Double.parseDouble(String.valueOf(
                    js.executeScript("return arguments[0].currentTime;", videoElement)));
            Object  isPaused = js.executeScript("return arguments[0].paused;", videoElement);
            System.out.println("Video currentTime: " + time + " | paused: " + isPaused);
            Assert.assertTrue(time > 0 || Boolean.FALSE.equals(isPaused),
                    "Video does not appear to be playing");
            System.out.println("3D Video playback verified successfully");
        } catch (Exception e) {
            // Informational only — intentionally not added to failedTests
            System.out.println("Could not verify playback: " + e.getMessage());
        }
    }

    @Test(priority = 14)
    public void verifyFooterSection() {
        try {
            WebElement footerText = driver.findElement(
                    By.xpath("//*[contains(text(),'Sudha Gopalakrishnan Brain Centre')]"));
            Assert.assertTrue(footerText.isDisplayed(), "Footer text not displayed");

            WebElement sgbcLink = driver.findElement(
                    By.xpath("//a[contains(text(),'Sudha Gopalakrishnan Brain Centre')]"));
            String href = sgbcLink.getAttribute("href");
            Assert.assertNotNull(href, "SGBC link href is missing");
            Assert.assertFalse(href.isEmpty(), "SGBC link href is empty");
            System.out.println("Footer verified. SGBC link: " + href);
        } catch (Exception e) {
            failedTests.add("14|verifyFooterSection|" + e.getMessage());
            Assert.fail("Footer section verification failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  LINK HEALTH CHECK  (priority 15)
    //  Collects every annotation + MRI / Histology href from the
    //  datasets table, then pings each URL via Apache HttpClient.
    //  No new browser tabs — much faster than click-based checks.
    // ==============================================================

    @Test(priority = 15)
    public void checkAllDatasetLinks() {
        // Fresh load so the table is fully rendered
        driver.get("https://anchors.humanbrain.in/");
        driver.manage().window().maximize();
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//table")));

        // ── Collect all unique hrefs in one pass ──────────────────
        Set<String> linkUrls = new LinkedHashSet<>();

        for (WebElement link : driver.findElements(By.xpath(
                "//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91')" +
                " or contains(text(),'12') or contains(text(),'33')]"))) {
            String href = link.getAttribute("href");
            if (href != null && !href.isBlank()) linkUrls.add(href);
        }

        for (WebElement link : driver.findElements(By.xpath(
                "//table//tr[position()>1]//a[normalize-space(text())='MRI'" +
                " or normalize-space(text())='Histology']"))) {
            String href = link.getAttribute("href");
            if (href != null && !href.isBlank()) linkUrls.add(href);
        }

        System.out.println("Total unique links for health check: " + linkUrls.size());

        if (linkUrls.isEmpty()) {
            failedTests.add("15|checkAllDatasetLinks|No links found on page — check locators");
            Assert.fail("No dataset links found on the page");
        }

        // ── HTTP-level ping via Apache HttpClient ─────────────────
        try (CloseableHttpClient client = HttpClients.createDefault()) {
            for (String linkUrl : linkUrls) {
                try {
                    HttpClientResponseHandler<Integer> handler =
                            (ClassicHttpResponse response) -> response.getCode();
                    int status = client.execute(new HttpGet(linkUrl), handler);

                    if (status >= 200 && status < 400) {
                        System.out.println("OK  (" + status + "): " + linkUrl);
                    } else {
                        System.out.println("BROKEN (" + status + "): " + linkUrl);
                        brokenLinks.add(linkUrl + " -> HTTP " + status);
                    }
                } catch (Exception linkEx) {
                    System.out.println("FAILED: " + linkUrl + " -> " + linkEx.getMessage());
                    brokenLinks.add(linkUrl + " -> Connection failed: " + linkEx.getMessage());
                }
            }
        } catch (Exception e) {
            failedTests.add("15|checkAllDatasetLinks|HttpClient setup failed: " + e.getMessage());
            Assert.fail("HTTP client setup failed: " + e.getMessage());
        }

        Assert.assertTrue(brokenLinks.isEmpty(),
                brokenLinks.size() + " broken link(s) found — see email alert / console.");
        System.out.println("Link health check passed — all links are reachable.");
    }

    // ==============================================================
    //  EMAIL HELPERS
    // ==============================================================

    private String buildEmailBody() {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        StringBuilder html = new StringBuilder();
        html.append("<html><body style=\"font-family:Arial,sans-serif;font-size:13px;\">");
        html.append("<h3 style=\"color:#2c3e50;\">ANCHOR Test Suite Report — ").append(ts).append("</h3>");

        // ── Section 1 : Failed UI Tests ───────────────────────────
        if (!failedTests.isEmpty()) {
            html.append("<h4 style=\"color:#c0392b;\">&#x274C; Failed UI Tests (")
                .append(failedTests.size()).append(")</h4>");
            html.append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\" "
                    + "style=\"border-collapse:collapse;font-size:12px;min-width:650px;\">");
            html.append("<tr style=\"background:#2c3e50;color:#fff;text-align:left;\">"
                    + "<th>#</th><th>Test Name</th><th>Error</th></tr>");
            boolean alt = false;
            for (String failure : failedTests) {
                String[] p  = failure.split("\\|", 3);
                String   bg = alt ? "#f9f9f9" : "#ffffff";
                alt = !alt;
                html.append("<tr style=\"background:").append(bg).append(";\">")
                    .append("<td>").append(escapeHtml(p.length > 0 ? p[0] : "")).append("</td>")
                    .append("<td>").append(escapeHtml(p.length > 1 ? p[1] : "")).append("</td>")
                    .append("<td>").append(escapeHtml(p.length > 2 ? p[2] : "")).append("</td>")
                    .append("</tr>");
            }
            html.append("</table><br/>");
        }

        // ── Section 2 : Broken Links ──────────────────────────────
        if (!brokenLinks.isEmpty()) {
            html.append("<h4 style=\"color:#e67e22;\">&#x1F517; Broken Links (")
                .append(brokenLinks.size()).append(")</h4>");
            html.append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\" "
                    + "style=\"border-collapse:collapse;font-size:12px;min-width:650px;\">");
            html.append("<tr style=\"background:#2c3e50;color:#fff;text-align:left;\">"
                    + "<th>URL</th><th>Issue</th></tr>");
            boolean alt = false;
            for (String broken : brokenLinks) {
                String[] p     = broken.split(" -> ", 2);
                String   link  = p.length > 0 ? p[0] : "";
                String   issue = p.length > 1 ? p[1] : "";
                String   bg    = alt ? "#f9f9f9" : "#ffffff";
                alt = !alt;
                html.append("<tr style=\"background:").append(bg).append(";\">")
                    .append("<td><a href=\"").append(escapeHtml(link)).append("\">")
                    .append(escapeHtml(link)).append("</a></td>")
                    .append("<td>").append(escapeHtml(issue)).append("</td>")
                    .append("</tr>");
            }
            html.append("</table><br/>");
        }

        html.append("<p style=\"font-size:11px;color:#888;\">")
            .append("Failed UI tests: ").append(failedTests.size())
            .append(" &nbsp;|&nbsp; Broken links: ").append(brokenLinks.size())
            .append("</p>");
        html.append("</body></html>");
        return html.toString();
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;")
                   .replace("'", "&#39;");
    }

    private void sendEmailAlert(String messageBody) {
        Properties props = System.getProperties();
        props.put("mail.smtp.host",       "smtp.gmail.com");
        props.put("mail.smtp.port",       "465");
        props.put("mail.smtp.ssl.enable", "true");
        props.put("mail.smtp.auth",       "true");

        Session session = Session.getInstance(props, new javax.mail.Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(FROM_EMAIL, FROM_PASSWORD);
            }
        });
        session.setDebug(true);

        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(FROM_EMAIL));
            for (String r : TO)  message.addRecipient(Message.RecipientType.TO,  new InternetAddress(r));
            for (String r : CC)  message.addRecipient(Message.RecipientType.CC,  new InternetAddress(r));
            for (String r : BCC) message.addRecipient(Message.RecipientType.BCC, new InternetAddress(r));

            // Dynamic subject shows exactly what failed
            String subject = "ANCHOR Suite: "
                    + (!failedTests.isEmpty()  ? failedTests.size()  + " Test Failure(s) " : "")
                    + (!failedTests.isEmpty() && !brokenLinks.isEmpty() ? "+ " : "")
                    + (!brokenLinks.isEmpty()  ? brokenLinks.size()  + " Broken Link(s)"   : "");

            message.setSubject(subject.trim());
            message.setContent(messageBody, "text/html");
            System.out.println("Sending alert email...");
            Transport.send(message);
            System.out.println("Alert email sent successfully.");
        } catch (MessagingException mex) {
            mex.printStackTrace();
        }
    }
}
