package com.expensetracker.service;

import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Sends the password reset code by e-mail through Brevo's HTTPS API (https://www.brevo.com, free plan:
 * 300 e-mails a day, no own domain needed, only a verified sender address).
 *
 * Why HTTPS and not SMTP: Render's free web services block outbound SMTP ports 25, 465 and 587, so
 * JavaMail/Gmail SMTP would time out there. An HTTPS call on port 443 always works.
 *
 * Sending happens on a background thread, so the reset request answers instantly and takes the same
 * time whether or not the e-mail address is registered.
 */
@Component
public class PasswordResetMailer {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);
    private static final URI BREVO_URI = URI.create("https://api.brevo.com/v3/smtp/email");

    private final String apiKey;
    private final String fromEmail;
    private final String fromName;
    private final String appUrl;
    private final HttpClient http;
    private final ExecutorService executor;

    public PasswordResetMailer(@Value("${app.mail.brevo-api-key:}") String apiKey,
                               @Value("${app.mail.from-email:}") String fromEmail,
                               @Value("${app.mail.from-name:Expense Tracker}") String fromName,
                               @Value("${app.mail.app-url:}") String appUrl) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.fromEmail = fromEmail == null ? "" : fromEmail.trim();
        this.fromName = fromName == null || fromName.isBlank() ? "Expense Tracker" : fromName.trim();
        this.appUrl = appUrl == null ? "" : appUrl.trim();
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "reset-mailer");
            thread.setDaemon(true);
            return thread;
        });
        if (!isConfigured()) {
            log.warn("Password reset e-mail is NOT configured (set BREVO_API_KEY and MAIL_FROM_EMAIL). "
                    + "Reset codes cannot reach users until it is.");
        }
    }

    public boolean isConfigured() {
        return !apiKey.isEmpty() && !fromEmail.isEmpty();
    }

    /** Queues the e-mail and returns immediately. Failures are logged, never shown to the requester. */
    public void sendResetCodeAsync(String toEmail, String toName, String code, int validMinutes) {
        if (!isConfigured()) {
            return;
        }
        executor.execute(() -> send(toEmail, toName, code, validMinutes));
    }

    void send(String toEmail, String toName, String code, int validMinutes) {
        String shownCode = code.substring(0, 4) + "-" + code.substring(4);
        String name = toName == null || toName.isBlank() ? "there" : toName.trim();
        String subject = "Your Expense Tracker reset code: " + shownCode;
        String link = appUrl.isEmpty() ? "" : appUrl;

        String text = "Hi " + name + ",\n\n"
                + "Your password reset code is: " + shownCode + "\n\n"
                + "Enter it on the Reset password screen" + (link.isEmpty() ? "" : " at " + link) + ". "
                + "The code expires in " + validMinutes + " minutes and can be used once.\n\n"
                + "If you did not ask for this, ignore this e-mail. Your password stays the same.";

        String html = "<div style=\"font-family:Arial,sans-serif;max-width:480px;margin:auto;color:#14180f\">"
                + "<h2 style=\"margin:0 0 12px\">Reset your password</h2>"
                + "<p>Hi " + html(name) + ",</p>"
                + "<p>Use this code on the <b>Reset password</b> screen"
                + (link.isEmpty() ? "" : " at <a href=\"" + html(link) + "\">" + html(link) + "</a>") + ":</p>"
                + "<p style=\"font-size:30px;font-weight:700;letter-spacing:6px;background:#eef5dc;"
                + "padding:14px 18px;border-radius:12px;text-align:center;font-family:monospace\">"
                + html(shownCode) + "</p>"
                + "<p>The code expires in " + validMinutes + " minutes and can be used once.</p>"
                + "<p style=\"color:#68715f;font-size:12px\">If you did not ask for this, ignore this e-mail. "
                + "Your password stays the same.</p></div>";

        String json = "{"
                + "\"sender\":{\"name\":" + json(fromName) + ",\"email\":" + json(fromEmail) + "},"
                + "\"to\":[{\"email\":" + json(toEmail) + ",\"name\":" + json(name) + "}],"
                + "\"subject\":" + json(subject) + ","
                + "\"htmlContent\":" + json(html) + ","
                + "\"textContent\":" + json(text)
                + "}";

        HttpRequest request = HttpRequest.newBuilder(BREVO_URI)
                .timeout(Duration.ofSeconds(15))
                .header("api-key", apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                log.error("Brevo refused the reset e-mail (HTTP {}): {}", response.statusCode(),
                        cut(response.body(), 300));
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            log.error("Could not send the reset e-mail: {}", ex.getMessage());
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    /** A JSON string literal with every character that JSON requires escaped. */
    static String json(String value) {
        String text = value == null ? "" : value;
        StringBuilder out = new StringBuilder(text.length() + 16).append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20 || c == '<' || c == '>' || c == '&' || c == 0x2028 || c == 0x2029) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        return out.append('"').toString();
    }

    private static String html(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String cut(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max);
    }
}
