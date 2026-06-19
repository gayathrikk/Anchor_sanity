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
 * PURPOSE:
 * Lightweight health check for every MRI / Histology / annotation link
 * shown on the ANCHOR datasets table. Unlike Anchor_Page_Test (which
 * clicks each link in a real browser), this discovers all hrefs via
 * Selenium once, then checks each URL's HTTP status directly - much
 * faster, no new tabs, no dependency on click/window-switch timing.
 *
 * EMAIL ALERT: same pattern as Anchor_Page_Test / QC_Pending_Batches.
 * Sends ONE summary email at the end, only if any link returned a
 * non-200 status or failed to connect.
 */
public class Anchor_Links_HealthCheck {

    private RemoteWebDriver driver;
    private WebDriverWait wait;
    private final List<String> brokenLinks = new ArrayList<>();

    // ===================== EMAIL CONFIGURATION =====================
    private static final String FROM_EMAIL;
    private static final String FROM_PASSWORD;
    static {
        Properties config = new Properties();
        try (java.io.FileInputStream fis = new java.io.FileInputStream("config.properties")) {
            config.load(fis);
        } catch (Exception e) {
            System.out.println("WARNING: config.properties not found or unreadable - email alerts will fail. " + e.getMessage());
        }
        FROM_EMAIL = config.getProperty("from.email", "");
        FROM_PASSWORD = config.getProperty("from.password", "");
    }
    private static final String[] TO = {"annotation.divya@gmail.com", "divya.d@htic.iitm.ac.in"};
    private static final String[] CC = {"nathan.i@htic.iitm.ac.in", "venip@htic.iitm.ac.in"};
    private static final String[] BCC = {};
    // =================================================================

    @BeforeTest
    public void setup() throws MalformedURLException {
        ChromeOptions options = new ChromeOptions();
        options.setCapability("se:name", "Anchor_Links_HealthCheck_" + System.currentTimeMillis());
        URL url = new URL("http://automation.humanbrain.in:4444/");
        driver = new RemoteWebDriver(url, options);
        wait = new WebDriverWait(driver, Duration.ofSeconds(20));
    }

    @Test(priority = 1)
    public void checkAllDatasetLinks() {
        driver.get("https://anchor.humanbrain.in/");
        driver.manage().window().maximize();

        // Wait for the datasets table to be present before reading links
        wait.until(ExpectedConditions.visibilityOfElementLocated(By.xpath("//table")));

        // Collect every annotation (sections) link + every MRI/Histology link
        // in one pass. LinkedHashSet preserves order and removes duplicates.
        Set<String> linkUrls = new LinkedHashSet<>();

        List<WebElement> annotationLinks = driver.findElements(
                By.xpath("//table//tr[position()>1]//a[contains(text(),'78') or contains(text(),'91') or contains(text(),'12') or contains(text(),'33')]"));
        for (WebElement link : annotationLinks) {
            String href = link.getAttribute("href");
            if (href != null && !href.isEmpty()) {
                linkUrls.add(href);
            }
        }

        List<WebElement> volumeLinks = driver.findElements(
                By.xpath("//table//tr[position()>1]//a[normalize-space(text())='MRI' or normalize-space(text())='Histology']"));
        for (WebElement link : volumeLinks) {
            String href = link.getAttribute("href");
            if (href != null && !href.isEmpty()) {
                linkUrls.add(href);
            }
        }

        System.out.println("Total unique links discovered: " + linkUrls.size());
        Assert.assertFalse(linkUrls.isEmpty(), "No dataset links were found on the page - check page structure/locators");

        // Now check each URL's HTTP status directly (fast, no browser navigation needed)
        try (CloseableHttpClient client = HttpClients.createDefault()) {
            for (String linkUrl : linkUrls) {
                try {
                    HttpGet request = new HttpGet(linkUrl);
                    HttpClientResponseHandler<Integer> handler = (ClassicHttpResponse response) -> response.getCode();
                    int statusCode = client.execute(request, handler);

                    if (statusCode >= 200 && statusCode < 400) {
                        System.out.println("OK (" + statusCode + "): " + linkUrl);
                    } else {
                        System.out.println("BROKEN (" + statusCode + "): " + linkUrl);
                        brokenLinks.add(linkUrl + " -> HTTP " + statusCode);
                    }
                } catch (Exception linkEx) {
                    System.out.println("FAILED TO CONNECT: " + linkUrl + " -> " + linkEx.getMessage());
                    brokenLinks.add(linkUrl + " -> Connection failed: " + linkEx.getMessage());
                }
            }
        } catch (Exception e) {
            Assert.fail("HTTP client setup failed: " + e.getMessage());
        }

        Assert.assertTrue(brokenLinks.isEmpty(),
                brokenLinks.size() + " link(s) are broken. See email alert / console for details.");
    }

    @AfterTest
    public void tearDown() {
        if (!brokenLinks.isEmpty()) {
            String emailBody = buildEmailBody();
            sendEmailAlert(emailBody);
        } else {
            System.out.println("All links healthy - no alert email sent.");
        }

        if (driver != null) {
            driver.quit();
        }
    }

    private String buildEmailBody() {
        StringBuilder html = new StringBuilder();
        html.append("<html><body style=\"font-family:Arial, sans-serif; font-size:13px;\">");
        html.append("<p>Broken link(s) detected on ANCHOR datasets page (")
                .append(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")))
                .append("):</p>");

        html.append("<table border=\"1\" cellpadding=\"5\" cellspacing=\"0\" "
                + "style=\"border-collapse:collapse; font-size:12px;\">");
        html.append("<tr style=\"background-color:#2c3e50; color:#ffffff; text-align:left;\">");
        html.append("<th>Link</th><th>Issue</th>");
        html.append("</tr>");

        boolean alternate = false;
        for (String broken : brokenLinks) {
            String[] parts = broken.split(" -> ", 2);
            String link = parts.length > 0 ? parts[0] : "";
            String issue = parts.length > 1 ? parts[1] : "";

            String rowColor = alternate ? "#f2f2f2" : "#ffffff";
            alternate = !alternate;

            html.append("<tr style=\"background-color:").append(rowColor).append(";\">");
            html.append("<td><a href=\"").append(escapeHtml(link)).append("\">").append(escapeHtml(link)).append("</a></td>");
            html.append("<td>").append(escapeHtml(issue)).append("</td>");
            html.append("</tr>");
        }

        html.append("</table>");
        html.append("<p>Total broken: ").append(brokenLinks.size()).append("</p>");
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

            message.setSubject("ANCHOR Link Health Check: Broken Link(s) Found");
            message.setContent(messageBody, "text/html");

            System.out.println("sending...");
            Transport.send(message);
            System.out.println("Sent message successfully....");
        } catch (MessagingException mex) {
            mex.printStackTrace();
        }
    }
}