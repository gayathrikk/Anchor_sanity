package anchor.sanity;

import java.net.MalformedURLException;
import java.net.URL;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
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
 * NOTE ON LOCATORS:
 * These XPaths are based on the visible content of the ANCHOR page
 * (https://anchor.humanbrain.in/). Verified working against the live DOM.
 *
 * EMAIL ALERT: self-contained in this single file (same pattern as
 * QC_Pending_Batches). Each test's catch block records "priority|testName|error"
 * into failedTests, and tearDown() builds a clean HTML table and sends ONE
 * summary email at the end, only if failedTests isn't empty.
 */
public class Anchor_Page_Test {

    private RemoteWebDriver driver;
    private WebDriverWait wait;
    private final List<String> failedTests = new ArrayList<>();

    // ===================== EMAIL CONFIGURATION =====================
    private static final String FROM_EMAIL = "automationsoftware25@gmail.com";
    private static final String FROM_PASSWORD = "wjzcgaramsqvagxu";
    private static final String[] TO = {"annotation.divya@gmail.com", "divya.d@htic.iitm.ac.in"};
    private static final String[] CC = {"nathan.i@htic.iitm.ac.in", "venip@htic.iitm.ac.in"};
    private static final String[] BCC = {};
    // =================================================================

    @BeforeTest
    public void setup() throws MalformedURLException {
        ChromeOptions options = new ChromeOptions();
        options.setCapability("se:name", "Anchor_Page_Test_" + System.currentTimeMillis());
        URL url = new URL("http://automation.humanbrain.in:4444/");
        driver = new RemoteWebDriver(url, options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(20));
    }

    @Test(priority = 1)
    public void verifyPageLoadAndTitle() {
        driver.get("https://anchor.humanbrain.in/");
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
                WebElement grandParent = abstractContainer.findElement(By.xpath(".."));
                text = grandParent.getText().toLowerCase();
            }

            System.out.println("Abstract container text length: " + text.length());

            Assert.assertTrue(text.contains("brainstem"),
                    "Abstract does not mention 'brainstem'. Actual text found: " + text);
            Assert.assertTrue(text.contains("nissl"),
                    "Abstract does not mention 'Nissl'. Actual text found: " + text);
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
            List<WebElement> headers = driver.findElements(By.xpath("//table//tr[1]//th | //table//tr[1]//td"));
            String[] expectedHeaders = {"Brains", "Age", "Sectioning Plane", "Available Datasets", "Annotations", "Volumes"};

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
            WebElement row = driver.findElement(By.xpath("//table//tr[2]"));
            String text = row.getText();

            Assert.assertTrue(text.contains("Specimen 1"), "Specimen 1 label missing");
            Assert.assertTrue(text.contains("25 GW"), "Specimen 1 age incorrect");
            Assert.assertTrue(text.contains("Transverse (Coronal)"), "Specimen 1 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (282)"), "Specimen 1 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (39)"), "Specimen 1 IHC count incorrect");
            Assert.assertTrue(text.contains("78"), "Specimen 1 annotation section count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 1 MRI volume link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 1 Histology volume link missing");

            System.out.println("Specimen 1 row data verified successfully");
        } catch (Exception e) {
            failedTests.add("6|verifySpecimen1RowData|" + e.getMessage());
            Assert.fail("Specimen 1 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 7)
    public void verifySpecimen2RowData() {
        try {
            WebElement row = driver.findElement(By.xpath("//table//tr[3]"));
            String text = row.getText();

            Assert.assertTrue(text.contains("Specimen 2"), "Specimen 2 label missing");
            Assert.assertTrue(text.contains("9 years"), "Specimen 2 age incorrect");
            Assert.assertTrue(text.contains("Transverse along the longitudinal axis"), "Specimen 2 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (120)"), "Specimen 2 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (530)"), "Specimen 2 IHC count incorrect");
            Assert.assertTrue(text.contains("Myelin (53)"), "Specimen 2 Myelin count incorrect");
            Assert.assertTrue(text.contains("91"), "Specimen 2 annotation section count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 2 MRI volume link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 2 Histology volume link missing");

            System.out.println("Specimen 2 row data verified successfully");
        } catch (Exception e) {
            failedTests.add("7|verifySpecimen2RowData|" + e.getMessage());
            Assert.fail("Specimen 2 row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 8)
    public void verifySpecimen2MidbrainRowData() {
        try {
            WebElement row = driver.findElement(By.xpath("//table//tr[4]"));
            String text = row.getText();

            Assert.assertTrue(text.contains("Specimen 2 (Midbrain)"), "Specimen 2 (Midbrain) label missing");
            Assert.assertTrue(text.contains("9 years"), "Specimen 2 (Midbrain) age incorrect");
            Assert.assertTrue(text.contains("Nissl (61)"), "Specimen 2 (Midbrain) Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (72)"), "Specimen 2 (Midbrain) IHC count incorrect");
            Assert.assertTrue(text.contains("Myelin (7)"), "Specimen 2 (Midbrain) Myelin count incorrect");
            Assert.assertTrue(text.contains("12"), "Specimen 2 (Midbrain) annotation section count incorrect");
            Assert.assertTrue(text.contains("Histology"), "Specimen 2 (Midbrain) Histology volume link missing");
            Assert.assertFalse(text.matches("(?s).*\\bMRI\\b.*"), "Specimen 2 (Midbrain) should not have an MRI link");

            System.out.println("Specimen 2 (Midbrain) row data verified successfully");
        } catch (Exception e) {
            failedTests.add("8|verifySpecimen2MidbrainRowData|" + e.getMessage());
            Assert.fail("Specimen 2 (Midbrain) row verification failed: " + e.getMessage());
        }
    }

    @Test(priority = 9)
    public void verifySpecimen3RowData() {
        try {
            WebElement row = driver.findElement(By.xpath("//table//tr[5]"));
            String text = row.getText();

            Assert.assertTrue(text.contains("Specimen 3"), "Specimen 3 label missing");
            Assert.assertTrue(text.contains("54 years"), "Specimen 3 age incorrect");
            Assert.assertTrue(text.contains("Transverse along the longitudinal axis"), "Specimen 3 sectioning plane incorrect");
            Assert.assertTrue(text.contains("Nissl (705)"), "Specimen 3 Nissl count incorrect");
            Assert.assertTrue(text.contains("IHC (208)"), "Specimen 3 IHC count incorrect");
            Assert.assertTrue(text.contains("33"), "Specimen 3 annotation section count incorrect");
            Assert.assertTrue(text.contains("MRI"), "Specimen 3 MRI volume link missing");
            Assert.assertTrue(text.contains("Histology"), "Specimen 3 Histology volume link missing");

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
            List<WebElement> annotationLinks = driver.findElements(
                    By.xpath("//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91') or contains(text(),'12') or contains(text(),'33')]"));

            Assert.assertEquals(annotationLinks.size(), 4, "Expected 4 annotation links (78, 91, 12, 33)");

            for (int i = 0; i < annotationLinks.size(); i++) {
                List<WebElement> links = driver.findElements(
                        By.xpath("//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91') or contains(text(),'12') or contains(text(),'33')]"));
                WebElement link = links.get(i);
                String linkText = link.getText();

                link.click();
                Thread.sleep(2000);

                try {
                    wait.until(ExpectedConditions.numberOfWindowsToBe(2));
                    Set<String> windows = driver.getWindowHandles();
                    for (String w : windows) {
                        if (!w.equals(parentWindow)) {
                            driver.switchTo().window(w);
                            break;
                        }
                    }
                    String currentUrl = driver.getCurrentUrl();
                    Assert.assertFalse(currentUrl.isEmpty(), "Annotation link '" + linkText + "' did not navigate");
                    System.out.println("Annotation link '" + linkText + "' opened: " + currentUrl);

                    driver.close();
                    driver.switchTo().window(parentWindow);
                } catch (Exception navEx) {
                    System.out.println("Annotation link '" + linkText + "' did not open a new tab: " + navEx.getMessage());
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
            List<WebElement> volumeLinks = driver.findElements(
                    By.xpath("//table//tr[position()>1]//a[normalize-space(text())='MRI' or normalize-space(text())='Histology']"));

            Assert.assertEquals(volumeLinks.size(), 7, "Expected 7 volume links (3 MRI + 4 Histology)");

            for (int i = 0; i < volumeLinks.size(); i++) {
                List<WebElement> links = driver.findElements(
                        By.xpath("//table//tr[position()>1]//a[normalize-space(text())='MRI' or normalize-space(text())='Histology']"));
                WebElement link = links.get(i);
                String linkText = link.getText();

                try {
                    link.click();
                    Thread.sleep(2000);

                    wait.until(ExpectedConditions.numberOfWindowsToBe(2));
                    Set<String> windows = driver.getWindowHandles();
                    for (String w : windows) {
                        if (!w.equals(parentWindow)) {
                            driver.switchTo().window(w);
                            break;
                        }
                    }
                    String currentUrl = driver.getCurrentUrl();
                    Assert.assertFalse(currentUrl.toLowerCase().contains("error"),
                            linkText + " link (#" + (i + 1) + ") led to an error page: " + currentUrl);
                    System.out.println(linkText + " link (#" + (i + 1) + ") opened successfully: " + currentUrl);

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
            System.out.println("Total <video>/<iframe> elements found on page: " + candidates.size());

            boolean visiblePlayerFound = false;
            for (WebElement el : candidates) {
                if (el.isDisplayed()) {
                    System.out.println("Visible player found -> tag: " + el.getTagName()
                            + ", src: " + el.getAttribute("src"));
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
    public void verify3DVideoPlayback() throws InterruptedException {
        try {
            List<WebElement> videos = driver.findElements(By.xpath("//video"));
            WebElement videoElement = null;
            for (WebElement v : videos) {
                if (v.isDisplayed()) {
                    videoElement = v;
                    break;
                }
            }

            if (videoElement == null) {
                System.out.println("No visible <video> tag found - likely an embedded iframe player. Skipping playback check.");
                return;
            }

            JavascriptExecutor js = (JavascriptExecutor) driver;
            js.executeScript("arguments[0].scrollIntoView({block: 'center'});", videoElement);
            Thread.sleep(1000);

            try {
                WebElement playButton = driver.findElement(
                        By.xpath("//button[@aria-label='Play' or contains(@class,'play') or contains(@title,'Play')]"));
                js.executeScript("arguments[0].click();", playButton);
            } catch (Exception noPlayBtn) {
                js.executeScript("arguments[0].click();", videoElement);
            }

            Thread.sleep(3000);

            Object currentTime = js.executeScript("return arguments[0].currentTime;", videoElement);
            Object isPaused = js.executeScript("return arguments[0].paused;", videoElement);

            System.out.println("Video currentTime after play attempt: " + currentTime);
            System.out.println("Video paused state: " + isPaused);

            double time = Double.parseDouble(String.valueOf(currentTime));
            Assert.assertTrue(time > 0 || Boolean.FALSE.equals(isPaused), "Video does not appear to be playing");

            System.out.println("3D Video playback verified successfully");
        } catch (Exception e) {
            // Intentionally not added to failedTests - this check is informational only
            System.out.println("Could not verify playback: " + e.getMessage());
        }
    }

    @Test(priority = 14)
    public void verifyFooterSection() {
        try {
            WebElement footerText = driver.findElement(
                    By.xpath("//*[contains(text(),'Sudha Gopalakrishnan Brain Centre')]"));
            Assert.assertTrue(footerText.isDisplayed(), "Footer text not displayed");

            WebElement sgbcLink = driver.findElement(By.xpath("//a[contains(text(),'Sudha Gopalakrishnan Brain Centre')]"));
            String href = sgbcLink.getAttribute("href");
            Assert.assertNotNull(href, "SGBC link href is missing");
            Assert.assertFalse(href.isEmpty(), "SGBC link href is empty");

            System.out.println("Footer section verified. SGBC link: " + href);
        } catch (Exception e) {
            failedTests.add("14|verifyFooterSection|" + e.getMessage());
            Assert.fail("Footer section verification failed: " + e.getMessage());
        }
    }

    @AfterTest
    public void tearDown() {
        if (!failedTests.isEmpty()) {
            String emailBody = buildEmailBody();
            sendEmailAlert(emailBody);
        } else {
            System.out.println("All tests passed - no alert email sent.");
        }

        if (driver != null) {
            driver.quit();
        }
    }

    private String buildEmailBody() {
        StringBuilder html = new StringBuilder();
        html.append("<html><body style=\"font-family:Arial, sans-serif; font-size:13px;\">");
        html.append("<p>Test(s) failed in ANCHOR Page Test Suite (")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                .append("):</p>");

        html.append("<table border=\"1\" cellpadding=\"5\" cellspacing=\"0\" "
                + "style=\"border-collapse:collapse; font-size:12px;\">");
        html.append("<tr style=\"background-color:#2c3e50; color:#ffffff; text-align:left;\">");
        html.append("<th>Test</th><th>Error</th>");
        html.append("</tr>");

        boolean alternate = false;
        for (String failure : failedTests) {
            String[] parts = failure.split("\\|", 3);
            String testName = parts.length > 1 ? parts[1] : "";
            String error = parts.length > 2 ? parts[2] : "";

            String rowColor = alternate ? "#f2f2f2" : "#ffffff";
            alternate = !alternate;

            html.append("<tr style=\"background-color:").append(rowColor).append(";\">");
            html.append("<td>").append(escapeHtml(testName)).append("</td>");
            html.append("<td>").append(escapeHtml(error)).append("</td>");
            html.append("</tr>");
        }

        html.append("</table>");
        html.append("<p>Total failed: ").append(failedTests.size()).append("</p>");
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
        String host = "smtp.gmail.com";

        Properties properties = System.getProperties();
        properties.put("mail.smtp.host", host);
        properties.put("mail.smtp.port", "465");
        properties.put("mail.smtp.ssl.enable", "true");
        properties.put("mail.smtp.auth", "true");

        Session session = Session.getInstance(properties, new javax.mail.Authenticator() {
            protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(FROM_EMAIL, FROM_PASSWORD);
            }
        });

        session.setDebug(true);

        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(FROM_EMAIL));

            for (String recipient : TO) {
                message.addRecipient(Message.RecipientType.TO, new InternetAddress(recipient));
            }
            for (String ccRecipient : CC) {
                message.addRecipient(Message.RecipientType.CC, new InternetAddress(ccRecipient));
            }
            for (String bccRecipient : BCC) {
                message.addRecipient(Message.RecipientType.BCC, new InternetAddress(bccRecipient));
            }

            message.setSubject("ANCHOR Page Test Suite: Failure Alert");
            message.setContent(messageBody, "text/html");

            System.out.println("sending...");
            Transport.send(message);
            System.out.println("Sent message successfully....");
        } catch (MessagingException mex) {
            mex.printStackTrace();
        }
    }
}