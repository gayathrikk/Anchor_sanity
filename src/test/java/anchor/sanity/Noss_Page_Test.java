package anchor.sanity;

import java.io.*;
import java.net.MalformedURLException;
import java.net.URL;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import javax.mail.*;
import javax.mail.internet.*;

import org.openqa.selenium.*;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.support.ui.*;
import org.testng.Assert;
import org.testng.annotations.*;

public class Noss_Page_Test {

    private RemoteWebDriver driver;
    private WebDriverWait   wait;
    private final List<String> failedTests = new ArrayList<>();

    private static final String BASE_URL    = "https://neuroos.humanbrain.in";
    private static final String COOKIE_FILE = "noss_cookies.ser";

    // ===================== GOOGLE CREDENTIALS =====================
    private static final String GOOGLE_EMAIL    = "qatestingengineer01@gmail.com";
    private static final String GOOGLE_PASSWORD = "Health#123";
    // ==============================================================

    // ===================== EMAIL CONFIGURATION =====================
    private static final String   FROM_EMAIL    = "automationsoftware25@gmail.com";
    private static final String   FROM_PASSWORD = "wjzcgaramsqvagxu";
    private static final String[] TO  = {"annotation.divya@gmail.com", "divya.d@htic.iitm.ac.in"};
   // private static final String[] CC  = {"nathan.i@htic.iitm.ac.in", "venip@htic.iitm.ac.in"};
    private static final String[] BCC = {};
    // ===============================================================

    // ==============================================================
    //  SETUP
    // ==============================================================
    @BeforeTest
    public void setup() throws MalformedURLException {
        ChromeOptions options = new ChromeOptions();
        options.addArguments("--disable-blink-features=AutomationControlled");
        options.addArguments("--disable-popup-blocking");
        options.addArguments("--no-sandbox");
        options.addArguments("--disable-dev-shm-usage");
        options.setExperimentalOption("excludeSwitches", new String[]{"enable-automation"});
        options.setExperimentalOption("useAutomationExtension", false);
        options.setCapability("se:name", "Noss_Page_Test_" + System.currentTimeMillis());

        driver = new RemoteWebDriver(new URL("http://automation.humanbrain.in:4444/"), options);
        wait   = new WebDriverWait(driver, Duration.ofSeconds(30));
        driver.manage().window().maximize();

        // Hide webdriver flag from Google
        ((JavascriptExecutor) driver).executeScript(
            "Object.defineProperty(navigator, 'webdriver', {get: () => undefined})");
    }

    @AfterTest
    public void tearDown() {
        if (!failedTests.isEmpty()) {
            sendEmailAlert(buildEmailBody());
        } else {
            System.out.println("All NOSS tests passed — no alert email sent.");
        }
        if (driver != null) driver.quit();
    }

    // ==============================================================
    //  TEST 0 — Login
    //  Flow:
    //  1. Try loading saved cookies first (fastest)
    //  2. If no cookies → try auto login with credentials
    //  3. If Google blocks auto login → wait 60s for manual login
    //  4. After any successful login → save cookies for next run
    // ==============================================================
    @Test(priority = 0)
    public void verifyLogin() throws InterruptedException {
        try {
            // ── STEP 1: Try loading saved cookies ─────────────────
            driver.get(BASE_URL);
            Thread.sleep(3000);

            File cookieFile = new File(COOKIE_FILE);
            if (cookieFile.exists()) {
                System.out.println("Cookie file found — loading saved session...");
                loadCookies();
                driver.navigate().refresh();
                Thread.sleep(3000);

                String url = driver.getCurrentUrl();
                System.out.println("URL after cookie load: " + url);

                if (url.contains("neuroos.humanbrain.in") && !url.contains("login")) {
                    System.out.println("✅ Session restored from cookies — skipping login.");
                    return;
                }
                System.out.println("Cookies expired — attempting fresh login...");
            }

            // ── STEP 2: Cookies missing/expired → go to login page ─
            driver.get(BASE_URL);
            Thread.sleep(3000);

            // Wait for redirect to login page
            try {
                wait.until(ExpectedConditions.urlContains("login"));
                System.out.println("Redirected to login: " + driver.getCurrentUrl());
            } catch (Exception e) {
                System.out.println("Already on target page: " + driver.getCurrentUrl());
            }

            // ── STEP 3: Click "Sign in with Google" button ─────────
            try {
                WebElement signInBtn = wait.until(ExpectedConditions.elementToBeClickable(
                        By.xpath("//button[contains(text(),'Sign in with Google')] " +
                                 "| //a[contains(text(),'Sign in with Google')] " +
                                 "| //*[contains(@class,'google') and contains(text(),'Sign')]")));
                System.out.println("'Sign in with Google' button found — clicking...");
                String parentWindow = driver.getWindowHandle();
                signInBtn.click();
                Thread.sleep(3000);

                // Check if Google opened in new tab or same tab
                Set<String> allWindows = driver.getWindowHandles();
                if (allWindows.size() > 1) {
                    for (String w : allWindows) {
                        if (!w.equals(parentWindow)) {
                            driver.switchTo().window(w);
                            break;
                        }
                    }
                }

                // ── STEP 4: Try auto-enter credentials ────────────
                boolean autoLoginSuccess = tryAutoLogin();

                if (!autoLoginSuccess) {
                    // ── STEP 5: Google blocked — wait for manual ──
                    System.out.println("⚠️  Google verification required.");
                    System.out.println("Please complete verification manually within 60 seconds...");

                    // Switch back to main window if needed
                    if (driver.getWindowHandles().size() > 1) {
                        driver.switchTo().window(parentWindow);
                    }
                }

            } catch (Exception noBtn) {
                System.out.println("Sign in button not found: " + noBtn.getMessage());
                System.out.println("Please login manually within 60 seconds...");
            }

            // ── STEP 6: Wait for successful login (auto or manual) ─
            System.out.println("Waiting for login to complete...");
            boolean loggedIn = false;
            for (int i = 0; i < 60; i++) {
                Thread.sleep(1000);
                try {
                    String currentUrl = driver.getCurrentUrl();
                    if (currentUrl.contains("neuroos.humanbrain.in")
                            && !currentUrl.contains("login")) {
                        loggedIn = true;
                        System.out.println("✅ Login successful! URL: " + currentUrl);
                        break;
                    }
                } catch (Exception ignored) {}
            }

            Assert.assertTrue(loggedIn,
                    "Login did not complete within 60 seconds. URL: "
                    + driver.getCurrentUrl());

            // ── STEP 7: Save cookies for future runs ───────────────
            saveCookies();
            System.out.println("✅ Cookies saved — next run will skip login.");

        } catch (Exception e) {
            failedTests.add("0|verifyLogin|" + e.getMessage());
            Assert.fail("Login failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  Auto Login Helper
    //  Returns true  → credentials entered, no verification asked
    //  Returns false → Google asked for phone/captcha verification
    // ==============================================================
    private boolean tryAutoLogin() throws InterruptedException {
        try {
            // Enter Email
            WebElement emailField = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//input[@type='email' or @id='identifierId']")));
            emailField.clear();
            emailField.sendKeys(GOOGLE_EMAIL);
            System.out.println("Email entered: " + GOOGLE_EMAIL);

            // Click Next after email
            WebElement emailNext = wait.until(ExpectedConditions.elementToBeClickable(
                    By.xpath("//*[@id='identifierNext'] " +
                             "| //button[.//span[text()='Next']]")));
            emailNext.click();
            Thread.sleep(2000);

            // Enter Password
            WebElement passwordField = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//input[@type='password' or @name='Passwd']")));
            passwordField.clear();
            passwordField.sendKeys(GOOGLE_PASSWORD);
            System.out.println("Password entered.");

            // Click Next after password
            WebElement passwordNext = wait.until(ExpectedConditions.elementToBeClickable(
                    By.xpath("//*[@id='passwordNext'] " +
                             "| //button[.//span[text()='Next']]")));
            passwordNext.click();
            Thread.sleep(4000);

            // Check if Google asked for phone verification
            String pageSource = driver.getPageSource().toLowerCase();
            String currentUrl = driver.getCurrentUrl().toLowerCase();

            if (pageSource.contains("verify it's you")
                    || pageSource.contains("verify its you")
                    || pageSource.contains("verification code")
                    || pageSource.contains("phone number")
                    || pageSource.contains("unusual activity")
                    || currentUrl.contains("challenge")) {
                System.out.println("⚠️  Google is asking for phone/security verification.");
                return false; // Signal to fall back to manual
            }

            System.out.println("✅ Auto login completed — no verification required.");
            return true;

        } catch (Exception e) {
            System.out.println("Auto login attempt failed: " + e.getMessage());
            return false;
        }
    }

    // ==============================================================
    //  COOKIE HELPERS
    // ==============================================================
    @SuppressWarnings("unchecked")
    private void loadCookies() {
        try (ObjectInputStream ois = new ObjectInputStream(
                new FileInputStream(COOKIE_FILE))) {
            List<Map<String, Object>> cookieList =
                    (List<Map<String, Object>>) ois.readObject();
            for (Map<String, Object> cookieMap : cookieList) {
                try {
                    Cookie cookie = new Cookie(
                        (String) cookieMap.get("name"),
                        (String) cookieMap.get("value"),
                        (String) cookieMap.get("domain"),
                        (String) cookieMap.get("path"),
                        null,
                        Boolean.TRUE.equals(cookieMap.get("secure")),
                        Boolean.TRUE.equals(cookieMap.get("httpOnly"))
                    );
                    driver.manage().addCookie(cookie);
                } catch (Exception ex) {
                    System.out.println("Skipping cookie: " + cookieMap.get("name"));
                }
            }
            System.out.println("Cookies loaded: " + cookieList.size());
        } catch (Exception e) {
            System.out.println("Could not load cookies: " + e.getMessage());
        }
    }

    private void saveCookies() {
        try {
            Set<Cookie> cookies = driver.manage().getCookies();
            List<Map<String, Object>> cookieList = new ArrayList<>();
            for (Cookie cookie : cookies) {
                Map<String, Object> map = new HashMap<>();
                map.put("name",     cookie.getName());
                map.put("value",    cookie.getValue());
                map.put("domain",   cookie.getDomain());
                map.put("path",     cookie.getPath());
                map.put("secure",   cookie.isSecure());
                map.put("httpOnly", cookie.isHttpOnly());
                cookieList.add(map);
            }
            try (ObjectOutputStream oos = new ObjectOutputStream(
                    new FileOutputStream(COOKIE_FILE))) {
                oos.writeObject(cookieList);
            }
            System.out.println("Saved " + cookieList.size() + " cookies to " + COOKIE_FILE);
        } catch (Exception e) {
            System.out.println("Could not save cookies: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 1 — Page Load & Title
    // ==============================================================
    @Test(priority = 1, dependsOnMethods = "verifyLogin")
    public void verifyPageLoadAndTitle() {
        try {
            WebElement title = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//*[contains(text(),'NosS - Neuro Operating System Suite')]")));
            Assert.assertTrue(title.isDisplayed(), "Page title not displayed");
            System.out.println("Page title verified: " + title.getText());
        } catch (Exception e) {
            failedTests.add("1|verifyPageLoadAndTitle|" + e.getMessage());
            Assert.fail("Page title not found: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 2 — Page Subtitle
    // ==============================================================
    @Test(priority = 2, dependsOnMethods = "verifyLogin")
    public void verifyPageSubtitle() {
        try {
            WebElement subtitle = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//*[contains(text(),'Histology & molecular-level studies')]")));
            Assert.assertTrue(subtitle.isDisplayed(), "Subtitle not displayed");
            System.out.println("Subtitle verified: " + subtitle.getText());
        } catch (Exception e) {
            failedTests.add("2|verifyPageSubtitle|" + e.getMessage());
            Assert.fail("Subtitle verification failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 3 — Left Sidebar Menu Items
    // ==============================================================
    @Test(priority = 3, dependsOnMethods = "verifyLogin")
    public void verifyLeftSidebarMenuItems() {
        try {
            String[] expectedMenus = {
                "NOSS Stack", "Data Release", "Lab Apps", "Core Service", "Deployment"
            };
            for (String menu : expectedMenus) {
                WebElement menuItem = wait.until(ExpectedConditions.presenceOfElementLocated(
                        By.xpath("//*[contains(text(),'" + menu + "')]")));
                ((JavascriptExecutor) driver).executeScript(
                        "arguments[0].scrollIntoView({block:'center'});", menuItem);
                wait.until(ExpectedConditions.visibilityOf(menuItem));
                Assert.assertTrue(menuItem.isDisplayed(), "Sidebar missing: " + menu);
                System.out.println("Sidebar verified: " + menu);
            }
        } catch (Exception e) {
            failedTests.add("3|verifyLeftSidebarMenuItems|" + e.getMessage());
            Assert.fail("Sidebar menu failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 4 — NOSS Stack Active
    // ==============================================================
    @Test(priority = 4, dependsOnMethods = "verifyLogin")
    public void verifyNossStackActiveByDefault() {
        try {
            WebElement nossStack = wait.until(ExpectedConditions.elementToBeClickable(
                    By.xpath("//*[contains(text(),'NOSS Stack')]")));
            nossStack.click();
            WebElement firstCard = wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//*[contains(text(),'LIMS')]")));
            Assert.assertTrue(firstCard.isDisplayed(), "LIMS card not visible");
            System.out.println("NOSS Stack default verified");
        } catch (Exception e) {
            failedTests.add("4|verifyNossStackActiveByDefault|" + e.getMessage());
            Assert.fail("NOSS Stack default failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 5 — Row 1 App Cards
    // ==============================================================
    @Test(priority = 5, dependsOnMethods = "verifyLogin")
    public void verifyRow1AppCards() {
        try {
            String[] row1Cards = {
                "LIMS", "MRI Viewer", "2D Viewer", "3D Viewer",
                "OpenAtlas", "AI Discovery", "AI Tracer", "AI Searcher"
            };
            for (String cardName : row1Cards) {
                WebElement card = wait.until(ExpectedConditions.visibilityOfElementLocated(
                        By.xpath("//*[contains(text(),'" + cardName + "')]")));
                Assert.assertTrue(card.isDisplayed(), "Row 1 card missing: " + cardName);
                System.out.println("Row 1 verified: " + cardName);
            }
        } catch (Exception e) {
            failedTests.add("5|verifyRow1AppCards|" + e.getMessage());
            Assert.fail("Row 1 cards failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 6 — Row 2 App Cards
    // ==============================================================
    @Test(priority = 6, dependsOnMethods = "verifyLogin")
    public void verifyRow2AppCards() {
        try {
            String[] row2Cards = {
                "Dharani - 2D Viewer", "Dharani - 3D Viewer",
                "Stroke 2D Viewer",    "Anchor Brainstem",
                "Backup Management",   "Portainer",
                "Jenkins",             "Zabbix", "Grafana"
            };
            for (String cardName : row2Cards) {
                WebElement card = wait.until(ExpectedConditions.visibilityOfElementLocated(
                        By.xpath("//*[contains(text(),'" + cardName + "')]")));
                Assert.assertTrue(card.isDisplayed(), "Row 2 card missing: " + cardName);
                System.out.println("Row 2 verified: " + cardName);
            }
        } catch (Exception e) {
            failedTests.add("6|verifyRow2AppCards|" + e.getMessage());
            Assert.fail("Row 2 cards failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 7 — Total App Card Count (17)
    // ==============================================================
    @Test(priority = 7, dependsOnMethods = "verifyLogin")
    public void verifyTotalAppCardCount() {
        try {
            String[] allApps = {
                "LIMS", "MRI Viewer", "2D Viewer", "3D Viewer",
                "OpenAtlas", "AI Discovery", "AI Tracer", "AI Searcher",
                "Dharani - 2D Viewer", "Dharani - 3D Viewer",
                "Stroke 2D Viewer", "Anchor Brainstem",
                "Backup Management", "Portainer", "Jenkins", "Zabbix", "Grafana"
            };
            int count = 0;
            for (String app : allApps) {
                List<WebElement> found = driver.findElements(
                        By.xpath("//*[contains(text(),'" + app + "')]"));
                if (!found.isEmpty() && found.get(0).isDisplayed()) count++;
            }
            Assert.assertEquals(count, 17, "Expected 17 cards, found: " + count);
            System.out.println("Total card count verified: " + count);
        } catch (Exception e) {
            failedTests.add("7|verifyTotalAppCardCount|" + e.getMessage());
            Assert.fail("Card count failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 8 — Info Icons
    // ==============================================================
    @Test(priority = 8, dependsOnMethods = "verifyLogin")
    public void verifyInfoIconsOnCards() {
        try {
            List<WebElement> infoIcons = driver.findElements(By.xpath(
                    "//button[contains(@class,'info') or @aria-label='info'] " +
                    "| //*[contains(@class,'info-icon')] " +
                    "| //*[contains(@title,'info') or contains(@aria-label,'info')]"));
            Assert.assertTrue(infoIcons.size() > 0, "No info icons found");
            System.out.println("Info icons verified: " + infoIcons.size());
        } catch (Exception e) {
            failedTests.add("8|verifyInfoIconsOnCards|" + e.getMessage());
            Assert.fail("Info icons failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 9 — LIMS Card Click
    // ==============================================================
    @Test(priority = 9, dependsOnMethods = "verifyLogin")
    public void verifyAppCardClickNavigation() throws InterruptedException {
        String parentWindow = driver.getWindowHandle();
        try {
            WebElement limsCard = wait.until(ExpectedConditions.elementToBeClickable(
                    By.xpath("//*[normalize-space(text())='LIMS']")));
            limsCard.click();
            Thread.sleep(2000);
            Set<String> windows = driver.getWindowHandles();
            if (windows.size() > 1) {
                for (String w : windows) {
                    if (!w.equals(parentWindow)) {
                        driver.switchTo().window(w);
                        break;
                    }
                }
                String url = driver.getCurrentUrl();
                Assert.assertFalse(url.isEmpty(), "LIMS did not navigate");
                System.out.println("LIMS navigation verified: " + url);
                driver.close();
                driver.switchTo().window(parentWindow);
            } else {
                String url = driver.getCurrentUrl();
                Assert.assertFalse(url.equals(BASE_URL), "LIMS did not navigate away");
                driver.navigate().back();
            }
        } catch (Exception e) {
            driver.switchTo().window(parentWindow);
            failedTests.add("9|verifyAppCardClickNavigation|" + e.getMessage());
            Assert.fail("LIMS card click failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 10-13 — Sidebar Items
    // ==============================================================
    @Test(priority = 10, dependsOnMethods = "verifyLogin")
    public void verifySidebarDataReleaseNavigation() {
        clickSidebarItem("10", "Data Release");
    }

    @Test(priority = 11, dependsOnMethods = "verifyLogin")
    public void verifySidebarLabAppsNavigation() {
        clickSidebarItem("11", "Lab Apps");
    }

    @Test(priority = 12, dependsOnMethods = "verifyLogin")
    public void verifySidebarCoreServiceNavigation() {
        clickSidebarItem("12", "Core Service");
    }

    @Test(priority = 13, dependsOnMethods = "verifyLogin")
    public void verifySidebarDeploymentNavigation() {
        clickSidebarItem("13", "Deployment");
        try {
            WebElement noss = wait.until(ExpectedConditions.presenceOfElementLocated(
                    By.xpath("//*[contains(text(),'NOSS Stack')]")));
            ((JavascriptExecutor) driver).executeScript(
                    "arguments[0].scrollIntoView({block:'center'});", noss);
            wait.until(ExpectedConditions.elementToBeClickable(noss)).click();
        } catch (Exception ignored) {}
    }

    private void clickSidebarItem(String priority, String menuName) {
        try {
            WebElement menu = wait.until(ExpectedConditions.presenceOfElementLocated(
                    By.xpath("//*[contains(text(),'" + menuName + "')]")));
            ((JavascriptExecutor) driver).executeScript(
                    "arguments[0].scrollIntoView({block:'center'});", menu);
            wait.until(ExpectedConditions.elementToBeClickable(menu)).click();
            wait.until(ExpectedConditions.visibilityOfElementLocated(
                    By.xpath("//*[contains(text(),'" + menuName + "')]")));
            Assert.assertTrue(menu.isDisplayed(), menuName + " not visible");
            System.out.println("Sidebar '" + menuName + "' verified");
        } catch (Exception e) {
            failedTests.add(priority + "|sidebar" + menuName + "|" + e.getMessage());
            Assert.fail(menuName + " sidebar failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 14 — Footer Links
    // ==============================================================
    @Test(priority = 14, dependsOnMethods = "verifyLogin")
    public void verifyFooterLinks() {
        try {
            String[] footerLinks = {"About", "Contact", "Developers"};
            for (String linkText : footerLinks) {
                WebElement link = driver.findElement(
                        By.xpath("//a[normalize-space(text())='" + linkText + "']"));
                Assert.assertTrue(link.isDisplayed(), "Footer link missing: " + linkText);
                System.out.println("Footer link verified: " + linkText);
            }
        } catch (Exception e) {
            failedTests.add("14|verifyFooterLinks|" + e.getMessage());
            Assert.fail("Footer links failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  TEST 15 — Footer Copyright
    // ==============================================================
    @Test(priority = 15, dependsOnMethods = "verifyLogin")
    public void verifyFooterCopyrightText() {
        try {
            WebElement copyright = driver.findElement(
                    By.xpath("//*[contains(text(),'Human Brain Project')]"));
            Assert.assertTrue(copyright.isDisplayed(), "Copyright not displayed");
            System.out.println("Footer copyright verified: " + copyright.getText());
        } catch (Exception e) {
            failedTests.add("15|verifyFooterCopyrightText|" + e.getMessage());
            Assert.fail("Footer copyright failed: " + e.getMessage());
        }
    }

    // ==============================================================
    //  EMAIL HELPERS
    // ==============================================================
    private String buildEmailBody() {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        StringBuilder html = new StringBuilder();
        html.append("<html><body style=\"font-family:Arial,sans-serif;font-size:13px;\">");
        html.append("<h3 style=\"color:#2c3e50;\">NOSS Page Test Suite Report — ")
            .append(ts).append("</h3>");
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
        html.append("</table><p style=\"font-size:11px;color:#888;\">Total failed: ")
            .append(failedTests.size()).append("</p></body></html>");
        return html.toString();
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;")
                   .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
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
        try {
            MimeMessage message = new MimeMessage(session);
            message.setFrom(new InternetAddress(FROM_EMAIL));
            for (String r : TO)  message.addRecipient(Message.RecipientType.TO,  new InternetAddress(r));
     //       for (String r : CC)  message.addRecipient(Message.RecipientType.CC,  new InternetAddress(r));
            for (String r : BCC) message.addRecipient(Message.RecipientType.BCC, new InternetAddress(r));
            message.setSubject("NOSS Page Test Suite: " + failedTests.size() + " Failure(s)");
            message.setContent(messageBody, "text/html");
            Transport.send(message);
            System.out.println("Alert email sent.");
        } catch (MessagingException mex) {
            mex.printStackTrace();
        }
    }}
