package com.itvedant.atmos.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itvedant.atmos.Entity.Booking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.Map;

// Sends email through a small Google Apps Script (gmail-sender.gs), which uses Gmail over HTTPS.
// Render's free plan blocks the SMTP ports, so SMTP cannot work there.
@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL).build(); // Apps Script answers through a redirect
    private final ObjectMapper json;
    private final String scriptUrl;
    private final String secret;

    public EmailService(ObjectMapper json,
            @Value("${MAIL_SCRIPT_URL:}") String scriptUrl,
            @Value("${MAIL_SECRET:}") String secret) {
        this.json = json;
        this.scriptUrl = scriptUrl.trim();
        this.secret = secret.trim();
    }

    // Waits for the result and throws on failure: without the code the user is stuck
    public void sendOtpEmail(String toEmail, String otp) {
        String subject = "Your Atmos verification code";
        String content = "<html>" +
                "<body style='font-family: sans-serif; background-color: #0d0f14; color: #ffffff; padding: 40px; text-align: center;'>" +
                "<div style='max-width: 600px; margin: auto; background-color: #14161e; padding: 40px; border-radius: 20px; border: 1px solid #1e212b;'>" +
                "<h1 style='color: #00f0ff; margin-bottom: 20px;'>Welcome to Atmos</h1>" +
                "<p style='color: #a0a0a0; font-size: 16px; line-height: 1.6;'>Elevate your experience. Use the code below to continue.</p>" +
                "<div style='background-color: #0d0f14; padding: 20px; border-radius: 12px; margin: 30px 0; border: 1px dashed #00f0ff;'>" +
                "<span style='font-size: 32px; font-weight: bold; letter-spacing: 12px; color: #00f0ff;'>" + otp + "</span>" +
                "</div>" +
                "<p style='color: #a0a0a0; font-size: 14px;'>This code will expire in 10 minutes.</p>" +
                "</div>" +
                "</body>" +
                "</html>";

        send(toEmail, subject, content);
    }

    @org.springframework.scheduling.annotation.Async
    public void sendBookingConfirmationEmail(String toEmail, Booking booking) {
        String subject = "Your Ticket to Atmos: " + booking.getEvent().getTitle();
        String dateStr = booking.getEvent().getDateTime().format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a"));
        
        String content = "<html>" +
                "<body style='font-family: sans-serif; background-color: #0d0f14; color: #ffffff; padding: 40px; text-align: center;'>" +
                "<div style='max-width: 600px; margin: auto; background-color: #14161e; padding: 40px; border-radius: 20px; border: 1px solid #1e212b;'>" +
                "<h1 style='color: #00f0ff; margin-bottom: 20px;'>Booking Confirmed</h1>" +
                "<p style='color: #a0a0a0; font-size: 16px; line-height: 1.6;'>You're all set! Here are your ticket details for <strong>" + booking.getEvent().getTitle() + "</strong>.</p>" +
                "<div style='background-color: #0d0f14; padding: 20px; border-radius: 12px; margin: 30px 0; border: 1px dashed #00f0ff; text-align: left;'>" +
                "<p style='margin: 5px 0; color: #a0a0a0;'><strong>Venue:</strong> <span style='color: #ffffff;'>" + booking.getEvent().getVenue().getName() + "</span></p>" +
                "<p style='margin: 5px 0; color: #a0a0a0;'><strong>Date & Time:</strong> <span style='color: #ffffff;'>" + dateStr + "</span></p>" +
                "<p style='margin: 5px 0; color: #a0a0a0;'><strong>Quantity:</strong> <span style='color: #ffffff;'>" + booking.getQuantity() + " Ticket(s)</span></p>" +
                "<p style='margin: 5px 0; color: #a0a0a0;'><strong>Booking Ref:</strong> <span style='color: #00f0ff; font-weight: bold;'>" + booking.getBookingHash().substring(0, 8).toUpperCase() + "</span></p>" +
                "</div>" +
                "<p style='color: #a0a0a0; font-size: 14px;'>Show this email or your dashboard ticket at the entrance.</p>" +
                "</div>" +
                "</body>" +
                "</html>";

        sendEmailWrapper(toEmail, subject, content);
    }

    @org.springframework.scheduling.annotation.Async
    public void sendCancellationEmail(String toEmail, Booking booking) {
        String subject = "Booking Cancelled: " + booking.getEvent().getTitle();
        
        String content = "<html>" +
                "<body style='font-family: sans-serif; background-color: #0d0f14; color: #ffffff; padding: 40px; text-align: center;'>" +
                "<div style='max-width: 600px; margin: auto; background-color: #14161e; padding: 40px; border-radius: 20px; border: 1px solid #1e212b;'>" +
                "<h1 style='color: #ff007f; margin-bottom: 20px;'>Booking Cancelled</h1>" +
                "<p style='color: #a0a0a0; font-size: 16px; line-height: 1.6;'>This is to confirm that your booking for <strong>" + booking.getEvent().getTitle() + "</strong> has been successfully cancelled.</p>" +
                "<div style='background-color: #0d0f14; padding: 20px; border-radius: 12px; margin: 30px 0; border: 1px dashed #ff007f;'>" +
                "<p style='color: #a0a0a0; margin: 0;'>Any applicable refunds will be processed according to our cancellation policy.</p>" +
                "</div>" +
                "<p style='color: #a0a0a0; font-size: 14px;'>We hope to see you at another event soon.</p>" +
                "</div>" +
                "</body>" +
                "</html>";

        sendEmailWrapper(toEmail, subject, content);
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
