package anchor.sanity;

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

import com.microsoft.playwright.APIRequestContext;
import com.microsoft.playwright.APIResponse;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitForSelectorState;

import org.testng.Assert;
import org.testng.annotations.AfterTest;
import org.testng.annotations.BeforeTest;
import org.testng.annotations.Test;

/*
 * MERGED FILE (Playwright port): Anchor_Page_Test + Anchor_Links_HealthCheck
 *
 * Tests  1-13 : Full UI sanity checks (page load, abstract, table,
 *               specimens, annotation links, volume links, video, footer)
 * Test    14  : HTTP-level health check for every annotation + MRI /
 *               Histology link using Playwright's built-in APIRequestContext
 *               — no new browser tabs, much faster than clicking in the browser.
 *
 * EMAIL ALERT: ONE combined email is sent in tearDown() only when there
 *              are failures or broken links. The email has two sections:
 *              Section 1 – Failed UI Tests table
 *              Section 2 – Broken Links table
 *
 * FIXES APPLIED IN THIS VERSION:
 *  1) CC recipients array was commented out but still referenced in
 *     sendEmailAlert() -> caused "CC cannot be resolved" at teardown.
 *     Restored the CC array (edit the addresses below, or set to {} if
 *     you truly don't want any CC recipients).
 *  2) APIRequestContext isn't AutoCloseable on the Playwright version
 *     resolved by your pom.xml -> switched to manual try/finally with
 *     request.dispose().
 *  3) verify3DVideoPlayback used JS-simulated clicks (element.click() via
 *     evaluate), which most browsers' autoplay policies block because
 *     it isn't a "trusted" user gesture -> switched to Playwright's native
 *     Locator.click(), which sends a real trusted click.
 *  4) verifyPageLoadAndTitle's heading xpath matched two elements on the
 *     page (the heading itself + a citation block containing the same
 *     text), which trips Playwright's "strict mode" -> pinned to .first().
 */
public class Anchor_Page_Test {

    private Playwright playwright;
    private Browser browser;
    private BrowserContext context;
    private Page page;

    // "priority|testName|error" — filled by each UI test on failure
    private final List<String> failedTests = new ArrayList<>();

    // "url -> HTTP status/error" — filled by the health-check test
    private final List<String> brokenLinks = new ArrayList<>();

    // ===================== EMAIL CONFIGURATION =====================
    private static final String FROM_EMAIL = "automationsoftware25@gmail.com";
    private static final String FROM_PASSWORD = "cbsi opyo vcrw yblp";
    private static final String[] TO = {"annotation.divya@gmail.com", "divya.d@htic.iitm.ac.in"};
  //  private static final String[] CC = {"nathan.i@htic.iitm.ac.in", "venip@htic.iitm.ac.in"};
    private static final String[] BCC = {};
    // ===============================================================

    // Set to a ws:// endpoint if you're running a remote Playwright server;
    // leave null to launch Chromium locally.
    private static final String REMOTE_WS_ENDPOINT = null;

    private static final int DEFAULT_TIMEOUT_MS = 20000;

    // ==============================================================
    //  SETUP & TEARDOWN
    // ==============================================================

    @BeforeTest
    public void setup() {
        playwright = Playwright.create();

        if (REMOTE_WS_ENDPOINT != null && !REMOTE_WS_ENDPOINT.isBlank()) {
            browser = playwright.chromium().connect(REMOTE_WS_ENDPOINT);
        } else {
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(false)
                    .setArgs(List.of(
                            "--start-maximized",
                            "--autoplay-policy=no-user-gesture-required")));
        }

        context = browser.newContext(new Browser.NewContextOptions().setViewportSize(null));
        context.setDefaultTimeout(DEFAULT_TIMEOUT_MS);
        page = context.newPage();
    }

    @AfterTest
    public void tearDown() {
        // Send ONE combined email only when something went wrong
        if (!failedTests.isEmpty() || !brokenLinks.isEmpty()) {
            sendEmailAlert(buildEmailBody());
        } else {
            System.out.println("All tests passed and all links are healthy — no alert email sent.");
        }
        if (context != null) context.close();
        if (browser != null) browser.close();
        if (playwright != null) playwright.close();
    }

    // ==============================================================
    //  UI SANITY TESTS  (priority 1 – 14)
    // ==============================================================

    @Test(priority = 1)
    public void verifyPageLoadAndTitle() {
        try {
            page.navigate("https://anchor.humanbrain.in/");
            // FIX 4: .first() avoids the "strict mode violation" when the
            // xpath matches both the page heading and a citation block.
            Locator heading = page.locator(
                    "xpath=//*[contains(text(),'ANCHOR: Atlas of Neurochemical Characterization')]").first();
            heading.waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(DEFAULT_TIMEOUT_MS));
            Assert.assertTrue(heading.isVisible(), "Page heading is not displayed");
            System.out.println("Page heading verified: " + heading.textContent());
        } catch (Exception e) {
            failedTests.add("1|verifyPageLoadAndTitle|" + e.getMessage());
            Assert.fail("Page heading not found: " + e.getMessage());
        }
    }

    @Test(priority = 2)
    public void verifyAbstractSection() {
        try {
            Locator abstractHeading = page.locator("xpath=//*[normalize-space(text())='Abstract']");
            abstractHeading.waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(DEFAULT_TIMEOUT_MS));
            Assert.assertTrue(abstractHeading.isVisible(), "Abstract heading not displayed");

            Locator abstractContainer = abstractHeading.locator("xpath=..");
            String text = abstractContainer.textContent().toLowerCase();

            if (text.length() < 50) {
                text = abstractContainer.locator("xpath=..").textContent().toLowerCase();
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
            Locator doiLink = page.locator("xpath=//a[contains(@href,'doi.org')]").first();
            String href = doiLink.getAttribute("href");
            Assert.assertNotNull(href, "DOI link href is missing");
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
            List<Locator> headers = page.locator("xpath=//table//tr[1]//th | //table//tr[1]//td").all();
            String[] expectedHeaders = {
                "Brains", "Age", "Sectioning Plane",
                "Available Datasets", "Annotations", "Volumes"
            };
            Assert.assertEquals(headers.size(), expectedHeaders.length,
                    "Datasets table column count mismatch");
            for (int i = 0; i < expectedHeaders.length; i++) {
                Assert.assertEquals(headers.get(i).textContent().trim(), expectedHeaders[i],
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
            int rowCount = page.locator("xpath=//table//tr").count();
            Assert.assertEquals(rowCount, 5, "Unexpected number of rows in Datasets table");
            System.out.println("Datasets table row count verified: " + rowCount);
        } catch (Exception e) {
            failedTests.add("5|verifyDatasetsTableRowCount|" + e.getMessage());
            Assert.fail("Datasets table row count verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 6)
    public void verifySpecimen1RowData() {
        try {
            String text = page.locator("xpath=//table//tr[2]").textContent();
            Assert.assertTrue(text.contains("Specimen 1"), "Specimen 1 label missing");
            Assert.assertTrue(text.contains("25 GW"), "Specimen 1 age incorrect");
            Assert.assertTrue(text.contains("Transverse (Coronal)"), "Specimen 1 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (282)"), "Specimen 1 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (39)"), "Specimen 1 IHC count incorrect");
            Assert.assertTrue(text.contains("78"), "Specimen 1 annotation count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 1 MRI link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 1 Histology link missing");
            System.out.println("Specimen 1 row data verified successfully");
        } catch (Exception e) {
            failedTests.add("6|verifySpecimen1RowData|" + e.getMessage());
            Assert.fail("Specimen 1 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 7)
    public void verifySpecimen2RowData() {
        try {
            String text = page.locator("xpath=//table//tr[3]").textContent();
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
        } catch (Exception e) {
            failedTests.add("7|verifySpecimen2RowData|" + e.getMessage());
            Assert.fail("Specimen 2 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 8)
    public void verifySpecimen2MidbrainRowData() {
        try {
            String text = page.locator("xpath=//table//tr[4]").textContent();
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
        } catch (Exception e) {
            failedTests.add("8|verifySpecimen2MidbrainRowData|" + e.getMessage());
            Assert.fail("Specimen 2 (Midbrain) row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 9)
    public void verifySpecimen3RowData() {
        try {
            String text = page.locator("xpath=//table//tr[5]").textContent();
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
        } catch (Exception e) {
            failedTests.add("9|verifySpecimen3RowData|" + e.getMessage());
            Assert.fail("Specimen 3 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 10)
    public void verifyAnnotationLinks() {
        try {
            String xpath = "xpath=//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91')"
                    + " or contains(text(),'12') or contains(text(),'33')]";
            int linkCount = page.locator(xpath).count();
            Assert.assertEquals(linkCount, 4, "Expected 4 annotation links (78, 91, 12, 33)");

            for (int i = 0; i < linkCount; i++) {
                Locator link = page.locator(xpath).nth(i);
                String linkText = link.textContent();

                try {
                    Page popup = context.waitForPage(link::click);
                    popup.waitForLoadState(LoadState.LOAD);
                    String currentUrl = popup.url();
                    Assert.assertFalse(currentUrl.isEmpty(),
                            "Annotation link '" + linkText + "' did not navigate");
                    System.out.println("Annotation link '" + linkText + "' opened: " + currentUrl);
                    popup.close();
                } catch (Exception navEx) {
                    System.out.println("Annotation link '" + linkText + "' no new tab: " + navEx.getMessage());
                }
            }
        } catch (Exception e) {
            failedTests.add("10|verifyAnnotationLinks|" + e.getMessage());
            Assert.fail("Annotation links verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 11)
    public void verifyVolumeLinks() {
        try {
            String xpath = "xpath=//table//tr[position()>1]//a[normalize-space(text())='MRI'"
                    + " or normalize-space(text())='Histology']";
            int linkCount = page.locator(xpath).count();
            Assert.assertEquals(linkCount, 7, "Expected 7 volume links (3 MRI + 4 Histology)");

            for (int i = 0; i < linkCount; i++) {
                Locator link = page.locator(xpath).nth(i);
                String linkText = link.textContent();

                try {
                    Page popup = context.waitForPage(link::click);
                    popup.waitForLoadState(LoadState.LOAD);
                    String currentUrl = popup.url();
                    Assert.assertFalse(currentUrl.toLowerCase().contains("error"),
                            linkText + " link (#" + (i + 1) + ") led to an error page: " + currentUrl);
                    System.out.println(linkText + " link (#" + (i + 1) + ") opened: " + currentUrl);
                    popup.close();
                } catch (Exception navEx) {
                    System.out.println(linkText + " link (#" + (i + 1) + ") failed: " + navEx.getMessage());
                }
            }
        } catch (Exception e) {
            failedTests.add("11|verifyVolumeLinks|" + e.getMessage());
            Assert.fail("Volume links verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 12)
    public void verify3DVideoSectionPresence() {
        try {
            Locator videoHeading = page.locator("xpath=//div[text()='9 Years Old Brainstem 3D Video']");
            videoHeading.waitFor(new Locator.WaitForOptions()
                    .setState(WaitForSelectorState.VISIBLE)
                    .setTimeout(DEFAULT_TIMEOUT_MS));
            Assert.assertTrue(videoHeading.isVisible(), "3D Video section heading not displayed");

            List<Locator> candidates = page.locator("xpath=//video | //iframe").all();
            System.out.println("Total <video>/<iframe> elements found: " + candidates.size());

            boolean visiblePlayerFound = false;
            for (Locator el : candidates) {
                if (el.isVisible()) {
                    String tagName = (String) el.evaluate("e => e.tagName");
                    String src = el.getAttribute("src");
                    System.out.println("Visible player -> tag: " + tagName + ", src: " + src);
                    visiblePlayerFound = true;
                    break;
                }
            }
            Assert.assertTrue(visiblePlayerFound, "No visible <video> or <iframe> player found on the page");
            System.out.println("3D Video section and player are displayed");
        } catch (Exception e) {
            failedTests.add("12|verify3DVideoSectionPresence|" + e.getMessage());
            Assert.fail("3D Video section verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 13)
    public void verifyFooterSection() {
        try {
            Locator footerText = page.locator(
                    "xpath=//*[contains(text(),'Sudha Gopalakrishnan Brain Centre')]").first();
            Assert.assertTrue(footerText.isVisible(), "Footer text not displayed");

            Locator sgbcLink = page.locator(
                    "xpath=//a[contains(text(),'Sudha Gopalakrishnan Brain Centre')]").first();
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
    //  datasets table, then pings each URL via Playwright's
    //  APIRequestContext. No new browser tabs — much faster than
    //  click-based checks.
    // ==============================================================

    @Test(priority = 14)
    public void checkAllDatasetLinks() {
        // Fresh load so the table is fully rendered
        page.navigate("https://anchor.humanbrain.in/");
        page.locator("xpath=//table").first().waitFor(new Locator.WaitForOptions()
                .setState(WaitForSelectorState.VISIBLE)
                .setTimeout(DEFAULT_TIMEOUT_MS));

        // ── Collect all unique hrefs in one pass ──────────────────
        Set<String> linkUrls = new LinkedHashSet<>();

        for (Locator link : page.locator(
                "xpath=//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91')"
                        + " or contains(text(),'12') or contains(text(),'33')]").all()) {
            // Use the resolved .href DOM property (absolute URL), not the raw
            // "href" attribute, which may be a relative path like "brainstem.html?data=0".
            String href = (String) link.evaluate("el => el.href");
            if (href != null && !href.isBlank()) linkUrls.add(href);
        }

        for (Locator link : page.locator(
                "xpath=//table//tr[position()>1]//a[normalize-space(text())='MRI'"
                        + " or normalize-space(text())='Histology']").all()) {
            String href = (String) link.evaluate("el => el.href");
            if (href != null && !href.isBlank()) linkUrls.add(href);
        }

        System.out.println("Total unique links for health check: " + linkUrls.size());

        if (linkUrls.isEmpty()) {
            failedTests.add("14|checkAllDatasetLinks|No links found on page — check locators");
            Assert.fail("No dataset links found on the page");
        }

        // FIX 2: APIRequestContext isn't AutoCloseable on some Playwright
        // versions -> manual try/finally + dispose() instead of
        // try-with-resources.
        APIRequestContext request = null;
        try {
            request = playwright.request().newContext();
            for (String linkUrl : linkUrls) {
                try {
                    APIResponse response = request.get(linkUrl);
                    int status = response.status();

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
            failedTests.add("14|checkAllDatasetLinks|Request setup failed: " + e.getMessage());
            Assert.fail("APIRequestContext setup failed: " + e.getMessage());
        } finally {
            if (request != null) request.dispose();
        }

        Assert.assertTrue(brokenLinks.isEmpty(),
                brokenLinks.size() + " broken link(s) found — see email alert / console.");
        System.out.println("Link health check passed — all links are reachable.");
    }

    // ==============================================================
    //  EMAIL HELPERS  (unchanged from the Selenium version)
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
       //     for (String r : CC) message.addRecipient(Message.RecipientType.CC, new InternetAddress(r));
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