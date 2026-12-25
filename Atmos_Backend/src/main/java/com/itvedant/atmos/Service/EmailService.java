package com.itvedant.atmos.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.text.DecimalFormat;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;

// Sends email through a small Google Apps Script (gmail-sender.gs), which uses Gmail over HTTPS.
// Render's free plan blocks the SMTP ports, so SMTP cannot work there.
@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build(); // Apps Script answers through a redirect
    private final ObjectMapper json;
    private final String scriptUrl;
    private final String secret;
    private final String siteUrl;
    private final Executor background;

    public EmailService(ObjectMapper json,
            @Value("${MAIL_SCRIPT_URL:}") String scriptUrl,
            @Value("${MAIL_SECRET:}") String secret,
            @Value("${SITE_URL:https://theatmos.vercel.app}") String siteUrl,
            @Qualifier("applicationTaskExecutor") Executor background) {
        this.json = json;
        this.scriptUrl = scriptUrl.trim();
        this.secret = secret.trim();
        this.siteUrl = siteUrl.trim();
        this.background = background;
    }

    // Waits for the result and throws on failure: without the code the user is stuck
    public void sendOtpEmail(String toEmail, String otp, boolean passwordReset) {
        String code = "<div style='background-color:#0d0f14;border:1px solid #2a2e3a;border-radius:12px;padding:22px 8px;text-align:center;"
                + "font-family:Consolas,Menlo,monospace;font-size:34px;font-weight:bold;letter-spacing:8px;color:" + EmailLayout.CYAN + ";'>" + otp + "</div>";
        send(toEmail, passwordReset ? "Your Atmos password reset code" : "Your Atmos verification code", EmailLayout.page(
                EmailLayout.CYAN,
                "Your code is " + otp + ". It works for 10 minutes.",
                passwordReset ? "Reset your password" : "Confirm your email",
                passwordReset ? "Enter this code in Atmos to choose a new password." : "Welcome to Atmos. Enter this code to finish creating your account.",
                code, null, null,
                passwordReset ? "The code works for 10 minutes. If you did not ask for it, ignore this email and your password stays the same."
                              : "The code works for 10 minutes. If you did not sign up for Atmos, ignore this email."));
    }

    public void sendBookingConfirmationEmail(String toEmail, Booking booking) {
        Event event = booking.getEvent();
        double total = (event.getPrice() == null ? 0 : event.getPrice()) * booking.getQuantity();
        Map<String, String> details = eventDetails(booking);
        details.put("Total", total > 0 ? "\u20B9" + new DecimalFormat("#,##0.##").format(total) : "Free");
        details.put("Booking ref", booking.getBookingHash().substring(0, 8).toUpperCase());
        sendInBackground(toEmail, "Your ticket for " + event.getTitle(), EmailLayout.page(
                EmailLayout.CYAN,
                event.getDateTime().format(DATE) + " at " + event.getDateTime().format(TIME),
                "You're going to " + event.getTitle(),
                "Your booking is confirmed. Open your ticket and show its QR code at the entrance.",
                EmailLayout.details(details), "Open your ticket", siteUrl + "/tickets",
                "Can't make it? You can cancel from your tickets page any time before the event starts."));
    }

    public void sendCancellationEmail(String toEmail, Booking booking, boolean refunded, boolean eventRemoved) {
        Event event = booking.getEvent();
        String money = refunded
                ? "We have sent your full payment back. Banks usually take 5 to 7 working days to show it."
                : "This was a free ticket, so there is nothing to refund.";
        sendInBackground(toEmail, (eventRemoved ? "Event cancelled: " : "Booking cancelled: ") + event.getTitle(), EmailLayout.page(
                EmailLayout.PINK, money,
                eventRemoved ? event.getTitle() + " will not take place" : "Your booking is cancelled",
                (eventRemoved ? "Sorry, this event was removed, so your booking is cancelled. " : "Your ticket can no longer be used. ") + money,
                EmailLayout.details(eventDetails(booking)), "Find another event", siteUrl + "/discover",
                "You are getting this email because you had a ticket for this event."));
    }

    public void sendOrganizerApprovedEmail(String toEmail, String name) {
        sendInBackground(toEmail, "You can now create events on Atmos", EmailLayout.page(
                EmailLayout.CYAN, "Your organizer account is approved.",
                "You're approved, " + name,
                "Your organizer account is ready. Add your first event and it will appear on Atmos.",
                "", "Create an event", siteUrl + "/dashboard?tab=events",
                "You are getting this email because you applied to be an organizer."));
    }

    private Map<String, String> eventDetails(Booking booking) {
        Event event = booking.getEvent();
        Map<String, String> details = new LinkedHashMap<>();
        details.put("Event", event.getTitle());
        details.put("Date", event.getDateTime().format(DATE));
        details.put("Time", event.getDateTime().format(TIME));
        if (event.getVenue() != null) details.put("Venue", event.getVenue().getName());
        details.put("Tickets", String.valueOf(booking.getQuantity()));
        return details;
    }

    // The text is ready before this runs, so it no longer matters if the event is deleted meanwhile.
    // Inside a transaction it waits for the commit: work that is undone and tried again must not send twice.
    private void sendInBackground(String toEmail, String subject, String content) {
        Runnable send = () -> background.execute(() -> sendEmailWrapper(toEmail, subject, content));
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            send.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                send.run();
            }
        });
    }

    // For emails that should not stop the booking when they fail
    private void sendEmailWrapper(String toEmail, String subject, String content) {
        try {
            send(toEmail, subject, content);
        } catch (RuntimeException e) {
            logger.warn("\"{}\" was not sent: {}", subject, e.getMessage());
        }
    }

    private void send(String toEmail, String subject, String content) {
        if (scriptUrl.isEmpty() || secret.isEmpty()) {
            logger.error("Email is not set up: MAIL_SCRIPT_URL or MAIL_SECRET is missing");
            throw new RuntimeException("We could not send the email. Please try again later.");
        }
        try {
            String body = json.writeValueAsString(Map.of(
                    "secret", secret, "to", toEmail, "subject", subject, "html", content));
            HttpRequest request = HttpRequest.newBuilder(URI.create(scriptUrl))
                    .timeout(Duration.ofSeconds(20))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            // Google answers 200 even for errors, so only {"ok":true} counts as sent
            String reply = response.body();
            if (reply.startsWith("{") && json.readTree(reply).path("ok").asBoolean()) return;
            logger.error("The mail script did not send the email: {} {}", response.statusCode(),
                    reply.substring(0, Math.min(300, reply.length())));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            logger.error("Could not reach the mail script", e);
        }
        throw new RuntimeException("We could not send the email. Please try again later.");
    }
}
