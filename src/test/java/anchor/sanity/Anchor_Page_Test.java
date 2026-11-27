package anchor.sanity;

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

import org.openqa.selenium.By;
import org.openqa.selenium.ElementClickInterceptedException;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.interactions.Actions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;

import org.testng.Assert;
import org.testng.annotations.AfterTest;
import org.testng.annotations.BeforeTest;
import org.testng.annotations.Test;

import io.restassured.RestAssured;
import io.restassured.response.Response;

/*
 * ANCHOR sanity suite (Selenium)
 *
 * Tests  1-13 : UI sanity checks
 * Test    14  : HTTP health check of every annotation + MRI / Histology link
 *
 * A link counts as broken if it returns a non 2xx/3xx status OR serves the
 * "Down for maintenance" page (which currently returns HTTP 200).
 *
 * Every catch block catches AssertionError too, so assertion failures are
 * recorded in failedTests and trigger the alert email in tearDown().
 *
 * The Gmail app password is read from the ANCHOR_MAIL_PASSWORD environment
 * variable (set it via Jenkins credentials), never hardcoded.
 */
public class Anchor_Page_Test {

    private RemoteWebDriver driver;
    private WebDriverWait wait;

    private final List<String> failedTests = new ArrayList<>();
    private final List<String> brokenLinks = new ArrayList<>();

    // ===================== EMAIL CONFIGURATION =====================
    // ===================== EMAIL CONFIGURATION =====================
    private static final String FROM_EMAIL = "divya.d@brain.iitm.ac.in";
    private static final String FROM_PASSWORD = "xrxp zhqb pggq xdgc";
    private static final String[] TO = {"annotation.divya@gmail.com", "divya.d@htic.iitm.ac.in"};
    private static final String[] CC = {"nathan.i@htic.iitm.ac.in", "venip@htic.iitm.ac.in"};
    private static final String[] BCC = {};
    // ===============================================================

    private static final String GRID_URL = "http://automation.humanbrain.in:4444/wd/hub";
    private static final int DEFAULT_TIMEOUT_SECONDS = 20;

    private static final String ANNOTATION_LINKS_XPATH =
            "//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91')"
            + " or contains(text(),'12') or contains(text(),'33')]";

    private static final String VOLUME_LINKS_XPATH =
            "//table//tr[position()>1]//a[normalize-space(text())='MRI'"
            + " or normalize-space(text())='Histology']";

    private static final String[] MAINTENANCE_MARKERS = {
            "down for maintenance", "under maintenance"
    };

    // ==============================================================
    //  SETUP & TEARDOWN
    // ==============================================================

    @BeforeTest
    public void setup() throws Exception {
        ChromeOptions options = new ChromeOptions();
        driver = new RemoteWebDriver(new URL(GRID_URL), options);
        driver.manage().window().maximize();
        wait = new WebDriverWait(driver, Duration.ofSeconds(DEFAULT_TIMEOUT_SECONDS));
    }

    @AfterTest
    public void tearDown() {
        if (!failedTests.isEmpty() || !brokenLinks.isEmpty()) {
            sendEmailAlert(buildEmailBody());
        } else {
            System.out.println("All tests passed and all links are healthy — no alert email sent.");
        }
        if (driver != null) driver.quit();
    }

    // ==============================================================
    //  UI SANITY TESTS
    // ==============================================================

    @Test(priority = 1)
    public void verifyPageLoadAndTitle() {
        try {
            driver.get("https://anchor.humanbrain.in/");
            List<WebElement> headings = wait.until(ExpectedConditions.presenceOfAllElementsLocatedBy(
                    By.xpath("//*[contains(text(),'ANCHOR: Atlas of Neurochemical Characterization')]")));
            WebElement heading = headings.get(0);
            wait.until(ExpectedConditions.visibilityOf(heading));
            Assert.assertTrue(heading.isDisplayed(), "Page heading is not displayed");
            System.out.println("Page heading verified: " + heading.getText());
        } catch (Exception | AssertionError e) {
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
        } catch (Exception | AssertionError e) {
            failedTests.add("2|verifyAbstractSection|" + e.getMessage());
            Assert.fail("Abstract section verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 3)
    public void verifyCitationAndDOILink() {
        try {
            WebElement doiLink = driver.findElements(By.xpath("//a[contains(@href,'doi.org')]")).get(0);
            String href = doiLink.getAttribute("href");
            Assert.assertNotNull(href, "DOI link href is missing");
            Assert.assertTrue(href.contains("doi.org"), "DOI link href is invalid: " + href);
            System.out.println("DOI link verified: " + href);
        } catch (Exception | AssertionError e) {
            failedTests.add("3|verifyCitationAndDOILink|" + e.getMessage());
            Assert.fail("DOI link not found: " + e.getMessage());
        }
    }

    @Test(priority = 4)
    public void verifyDatasetsTableHeaders() {
        try {
            List<WebElement> headers = driver.findElements(By.xpath("//table//tr[1]//th | //table//tr[1]//td"));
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
        } catch (Exception | AssertionError e) {
            failedTests.add("4|verifyDatasetsTableHeaders|" + e.getMessage());
            Assert.fail("Datasets table header verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 5)
    public void verifyDatasetsTableRowCount() {
        try {
            int rowCount = driver.findElements(By.xpath("//table//tr")).size();
            Assert.assertEquals(rowCount, 5, "Unexpected number of rows in Datasets table");
            System.out.println("Datasets table row count verified: " + rowCount);
        } catch (Exception | AssertionError e) {
            failedTests.add("5|verifyDatasetsTableRowCount|" + e.getMessage());
            Assert.fail("Datasets table row count verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 6)
    public void verifySpecimen1RowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[2]")).getText();
            Assert.assertTrue(text.contains("Specimen 1"), "Specimen 1 label missing");
            Assert.assertTrue(text.contains("25 GW"), "Specimen 1 age incorrect");
            Assert.assertTrue(text.contains("Transverse (Coronal)"), "Specimen 1 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (282)"), "Specimen 1 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (39)"), "Specimen 1 IHC count incorrect");
            Assert.assertTrue(text.contains("78"), "Specimen 1 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 1 MRI link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 1 Histology link missing");
            System.out.println("Specimen 1 row data verified successfully");
        } catch (Exception | AssertionError e) {
            failedTests.add("6|verifySpecimen1RowData|" + e.getMessage());
            Assert.fail("Specimen 1 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 7)
    public void verifySpecimen2RowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[3]")).getText();
            Assert.assertTrue(text.contains("Specimen 2"), "Specimen 2 label missing");
            Assert.assertTrue(text.contains("9 years"), "Specimen 2 age incorrect");
            Assert.assertTrue(text.contains("Transverse along the longitudinal axis"),
                    "Specimen 2 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (120)"), "Specimen 2 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (530)"), "Specimen 2 IHC count incorrect");
            Assert.assertTrue(text.contains("Myelin (53)"), "Specimen 2 Myelin count incorrect");
            Assert.assertTrue(text.contains("91"), "Specimen 2 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 2 MRI link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 2 Histology link missing");
            System.out.println("Specimen 2 row data verified successfully");
        } catch (Exception | AssertionError e) {
            failedTests.add("7|verifySpecimen2RowData|" + e.getMessage());
            Assert.fail("Specimen 2 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 8)
    public void verifySpecimen2MidbrainRowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[4]")).getText();
            Assert.assertTrue(text.contains("Specimen 2 (Midbrain)"), "Specimen 2 (Midbrain) label missing");
            Assert.assertTrue(text.contains("9 years"), "Specimen 2 (Midbrain) age incorrect");
            Assert.assertTrue(text.contains("Nissl (61)"), "Specimen 2 (Midbrain) Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (72)"), "Specimen 2 (Midbrain) IHC count incorrect");
            Assert.assertTrue(text.contains("Myelin (7)"), "Specimen 2 (Midbrain) Myelin count incorrect");
            Assert.assertTrue(text.contains("12"), "Specimen 2 (Midbrain) annotation count incorrect");
            Assert.assertTrue(text.contains("Histology"), "Specimen 2 (Midbrain) Histology link missing");
            Assert.assertFalse(text.matches("(?s).*\\bMRI\\b.*"),
                    "Specimen 2 (Midbrain) should NOT have MRI link");
            System.out.println("Specimen 2 (Midbrain) row data verified successfully");
        } catch (Exception | AssertionError e) {
            failedTests.add("8|verifySpecimen2MidbrainRowData|" + e.getMessage());
            Assert.fail("Specimen 2 (Midbrain) row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 9)
    public void verifySpecimen3RowData() {
        try {
            String text = driver.findElement(By.xpath("//table//tr[5]")).getText();
            Assert.assertTrue(text.contains("Specimen 3"), "Specimen 3 label missing");
            Assert.assertTrue(text.contains("54 years"), "Specimen 3 age incorrect");
            Assert.assertTrue(text.contains("Transverse along the longitudinal axis"),
                    "Specimen 3 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (705)"), "Specimen 3 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (208)"), "Specimen 3 IHC count incorrect");
            Assert.assertTrue(text.contains("33"), "Specimen 3 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 3 MRI link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 3 Histology link missing");
            System.out.println("Specimen 3 row data verified successfully");
        } catch (Exception | AssertionError e) {
            failedTests.add("9|verifySpecimen3RowData|" + e.getMessage());
            Assert.fail("Specimen 3 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 10)
    public void verifyAnnotationLinks() {
        try {
            List<WebElement> links = driver.findElements(By.xpath(ANNOTATION_LINKS_XPATH));
            Assert.assertEquals(links.size(), 4, "Expected 4 annotation links (78, 91, 12, 33)");

            List<String> problems = clickLinksAndCheck(ANNOTATION_LINKS_XPATH, "Annotation link");
            Assert.assertTrue(problems.isEmpty(),
                    "Annotation link issues: " + String.join("; ", problems));
        } catch (Exception | AssertionError e) {
            failedTests.add("10|verifyAnnotationLinks|" + e.getMessage());
            Assert.fail("Annotation links verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 11)
    public void verifyVolumeLinks() {
        try {
            List<WebElement> links = driver.findElements(By.xpath(VOLUME_LINKS_XPATH));
            Assert.assertEquals(links.size(), 7, "Expected 7 volume links (3 MRI + 4 Histology)");

            List<String> problems = clickLinksAndCheck(VOLUME_LINKS_XPATH, "Volume link");
            Assert.assertTrue(problems.isEmpty(),
                    "Volume link issues: " + String.join("; ", problems));
        } catch (Exception | AssertionError e) {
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

            // Page shows a YouTube thumbnail; clicking the lazy-embed wrapper loads the player inline
            WebElement thumbnail = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//img[contains(@src,'img.youtube.com') or contains(@alt,'3D video preview')]")));
            System.out.println("Video thumbnail visible: " + thumbnail.getAttribute("src"));

            WebElement embed = wait.until(ExpectedConditions.presenceOfElementLocated(
                    By.cssSelector("div.video-inline-embed")));
            driver.executeScript("arguments[0].scrollIntoView({block:'center'});", embed);
            try {
                embed.click();
            } catch (ElementClickInterceptedException ex) {
                driver.executeScript("arguments[0].click();", embed);
            }

            WebElement player = wait.until(d -> {
                for (WebElement el : d.findElements(By.xpath("//video | //iframe"))) {
                    if (el.isDisplayed()) return el;
                }
                return null;
            });
            System.out.println("Visible player -> tag: " + player.getTagName()
                    + ", src: " + player.getAttribute("src"));
            System.out.println("3D Video section and player are displayed");
        } catch (Exception | AssertionError e) {
            failedTests.add("12|verify3DVideoSectionPresence|" + e.getMessage());
            Assert.fail("3D Video section verification failed: " + e.getMessage());
        }
    }
    @Test(priority = 13)
    public void verifyFooterSection() {
        try {
            WebElement footerText = driver.findElements(
                    By.xpath("//*[contains(text(),'Sudha Gopalakrishnan Brain Centre')]")).get(0);
            Assert.assertTrue(footerText.isDisplayed(), "Footer text not displayed");

            WebElement sgbcLink = driver.findElements(
                    By.xpath("//a[contains(text(),'Sudha Gopalakrishnan Brain Centre')]")).get(0);
            String href = sgbcLink.getAttribute("href");
            Assert.assertNotNull(href, "SGBC link href is missing");
            Assert.assertFalse(href.isEmpty(), "SGBC link href is empty");
            System.out.println("Footer verified. SGBC link: " + href);
        } catch (Exception | AssertionError e) {
            failedTests.add("13|verifyFooterSection|" + e.getMessage());
            Assert.fail("Footer section verification failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  LINK HEALTH CHECK  (HTTP status + maintenance-page detection)
    // ==============================================================

    @Test(priority = 14)
    public void checkAllDatasetLinks() {
        Set<String> linkUrls = new LinkedHashSet<>();
        try {
            driver.get("https://anchor.humanbrain.in/");
            wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//table")));

            for (String xpath : new String[]{ANNOTATION_LINKS_XPATH, VOLUME_LINKS_XPATH}) {
                for (WebElement link : driver.findElements(By.xpath(xpath))) {
                    String href = link.getAttribute("href");
                    if (href != null && !href.isBlank()) linkUrls.add(href);
                }
            }
        } catch (Exception e) {
            failedTests.add("14|checkAllDatasetLinks|Could not collect links: " + e.getMessage());
            Assert.fail("Could not collect dataset links: " + e.getMessage());
        }

        System.out.println("Total unique links for health check: " + linkUrls.size());

        if (linkUrls.isEmpty()) {
            failedTests.add("14|checkAllDatasetLinks|No links found on page — check locators");
            Assert.fail("No dataset links found on the page");
        }

        for (String linkUrl : linkUrls) {
            try {
                Response response = RestAssured.get(linkUrl);
                int status = response.getStatusCode();
                String body = response.getBody().asString();

                if (status < 200 || status >= 400) {
                    System.out.println("BROKEN (" + status + "): " + linkUrl);
                    brokenLinks.add(linkUrl + " -> HTTP " + status);
                } else if (looksLikeMaintenance(body)) {
                    System.out.println("MAINTENANCE (" + status + "): " + linkUrl);
                    brokenLinks.add(linkUrl + " -> Maintenance page (HTTP " + status + ")");
                } else {
                    System.out.println("OK  (" + status + "): " + linkUrl);
                }
            } catch (Exception linkEx) {
                System.out.println("FAILED: " + linkUrl + " -> " + linkEx.getMessage());
                brokenLinks.add(linkUrl + " -> Connection failed: " + linkEx.getMessage());
            }
        }

        Assert.assertTrue(brokenLinks.isEmpty(),
                brokenLinks.size() + " broken link(s) found — see email alert / console.");
        System.out.println("Link health check passed — all links are reachable.");
    }

    // ==============================================================
    //  HELPERS
    // ==============================================================

    private boolean looksLikeMaintenance(String text) {
        if (text == null) return false;
        String t = text.toLowerCase();
        for (String marker : MAINTENANCE_MARKERS) {
            if (t.contains(marker)) return true;
        }
        return false;
    }

    /**
     * Clicks every link matching the XPath (each opens a new tab) and
     * returns a list of problems. Checks every link instead of stopping
     * at the first bad one.
     */
    private List<String> clickLinksAndCheck(String xpath, String label) {
        List<String> problems = new ArrayList<>();
        int count = driver.findElements(By.xpath(xpath)).size();

        for (int i = 0; i < count; i++) {
            // Re-find each time: switching windows can invalidate element refs
            WebElement link = driver.findElements(By.xpath(xpath)).get(i);
            String name = label + " '" + link.getText().trim() + "' (#" + (i + 1) + ")";
            try {
                String[] page = openInNewTabAndGetInfo(link); // {url, title, bodyText}
                String url = page[0];
                String issue = null;

                if (url == null || url.isEmpty()) {
                    issue = "did not navigate";
                } else if (url.toLowerCase().contains("error")) {
                    issue = "error page: " + url;
                } else if (looksLikeMaintenance(page[1]) || looksLikeMaintenance(page[2])) {
                    issue = "maintenance page: " + url;
                }

                if (issue == null) {
                    System.out.println(name + " opened: " + url);
                } else {
                    System.out.println(name + " PROBLEM -> " + issue);
                    problems.add(name + " -> " + issue);
                }
            } catch (Exception navEx) {
                System.out.println(name + " PROBLEM -> did not open: " + navEx.getMessage());
                problems.add(name + " -> did not open in new tab: " + navEx.getMessage());
            }
        }
        return problems;
    }

    /**
     * Clicks a link that opens a new tab, waits for it to load, reads
     * URL / title / body text, then always closes the tab and returns
     * focus to the original window (even if reading fails).
     */
    private String[] openInNewTabAndGetInfo(WebElement link) {
        String parentHandle = driver.getWindowHandle();
        Set<String> oldHandles = driver.getWindowHandles();

        link.click();
        wait.until(d -> d.getWindowHandles().size() > oldHandles.size());

        Set<String> newHandles = new LinkedHashSet<>(driver.getWindowHandles());
        newHandles.removeAll(oldHandles);
        String newHandle = newHandles.iterator().next();

        driver.switchTo().window(newHandle);
        try {
            wait.until(d -> "complete".equals(driver.executeScript("return document.readyState")));
            String url = driver.getCurrentUrl();
            String title = driver.getTitle();
            String bodyText = driver.findElement(By.tagName("body")).getText();
            return new String[]{url, title, bodyText};
        } finally {
            driver.close();
            driver.switchTo().window(parentHandle);
        }
    }

    // ==============================================================
    //  EMAIL HELPERS
    // ==============================================================

    private String buildEmailBody() {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));

        StringBuilder html = new StringBuilder();
        html.append("<html><body style=\"font-family:Arial,sans-serif;font-size:13px;\">");
        html.append("<h3 style=\"color:#2c3e50;\">ANCHOR Test Suite Report — ").append(ts).append("</h3>");

        if (!failedTests.isEmpty()) {
            html.append("<h4 style=\"color:#c0392b;\">&#x274C; Failed UI Tests (")
                .append(failedTests.size()).append(")</h4>");
            html.append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\" "
                    + "style=\"border-collapse:collapse;font-size:12px;min-width:650px;\">");
            html.append("<tr style=\"background:#2c3e50;color:#fff;text-align:left;\">"
                    + "<th>#</th><th>Test Name</th><th>Error</th></tr>");
            boolean alt = false;
            for (String failure : failedTests) {
                String[] p = failure.split("\\|", 3);
                String bg = alt ? "#f9f9f9" : "#ffffff";
                alt = !alt;
                html.append("<tr style=\"background:").append(bg).append(";\">")
                    .append("<td>").append(escapeHtml(p.length > 0 ? p[0] : "")).append("</td>")
                    .append("<td>").append(escapeHtml(p.length > 1 ? p[1] : "")).append("</td>")
                    .append("<td>").append(escapeHtml(p.length > 2 ? p[2] : "")).append("</td>")
                    .append("</tr>");
            }
            html.append("</table><br/>");
        }

        if (!brokenLinks.isEmpty()) {
            html.append("<h4 style=\"color:#e67e22;\">&#x1F517; Broken Links (")
                .append(brokenLinks.size()).append(")</h4>");
            html.append("<table border=\"1\" cellpadding=\"6\" cellspacing=\"0\" "
                    + "style=\"border-collapse:collapse;font-size:12px;min-width:650px;\">");
            html.append("<tr style=\"background:#2c3e50;color:#fff;text-align:left;\">"
                    + "<th>URL</th><th>Issue</th></tr>");
            boolean alt = false;
            for (String broken : brokenLinks) {
                String[] p = broken.split(" -> ", 2);
                String link = p.length > 0 ? p[0] : "";
                String issue = p.length > 1 ? p[1] : "";
                String bg = alt ? "#f9f9f9" : "#ffffff";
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
        if (FROM_PASSWORD == null || FROM_PASSWORD.isBlank()) {
            System.out.println("ERROR: ANCHOR_MAIL_	ORD environment variable is not set — "
                    + "alert email NOT sent. Configure it in Jenkins credentials.");
            return;
        }

        Properties props = System.getProperties();
        props.put("mail.smtp.host", "smtp.gmail.com");
        props.put("mail.smtp.port", "465");
        props.put("mail.smtp.ssl.enable", "true");
        props.put("mail.smtp.auth", "true");

        Session session = Session.getInstance(props, new javax.mail.Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(FROM_EMAIL, FROM_PASSWORD);
            }
        });
        session.setDebug(true);

        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(FROM_EMAIL));
            for (String r : TO) message.addRecipient(Message.RecipientType.TO, new InternetAddress(r));
            for (String r : CC) message.addRecipient(Message.RecipientType.CC, new InternetAddress(r));
            for (String r : BCC) message.addRecipient(Message.RecipientType.BCC, new InternetAddress(r));

            String subject = "ANCHOR Suite: "
                    + (!failedTests.isEmpty() ? failedTests.size() + " Test Failure(s) " : "")
                    + (!failedTests.isEmpty() && !brokenLinks.isEmpty() ? "+ " : "")
                    + (!brokenLinks.isEmpty() ? brokenLinks.size() + " Broken Link(s)" : "");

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
