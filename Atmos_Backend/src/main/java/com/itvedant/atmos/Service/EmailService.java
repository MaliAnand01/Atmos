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
import java.util.List;
import java.util.Map;

// Sends email through Brevo's web API. Render's free plan blocks the SMTP ports, so SMTP cannot work there.
@Service
public class EmailService {

    private static final Logger logger = LoggerFactory.getLogger(EmailService.class);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final String apiKey;
    private final String fromEmail;
    private final String apiUrl;

    public EmailService(ObjectMapper json,
            @Value("${BREVO_API_KEY:}") String apiKey,
            @Value("${MAIL_FROM:}") String fromEmail,
            @Value("${BREVO_API_URL:https://api.brevo.com/v3/smtp/email}") String apiUrl) {
        this.json = json;
        this.apiKey = apiKey.trim();
        this.fromEmail = fromEmail.trim();
        this.apiUrl = apiUrl;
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
        if (apiKey.isEmpty() || fromEmail.isEmpty()) {
            logger.error("Email is not set up: BREVO_API_KEY or MAIL_FROM is missing");
            throw new RuntimeException("We could not send the email. Please try again later.");
        }
        try {
            String body = json.writeValueAsString(Map.of(
                    "sender", Map.of("name", "Atmos", "email", fromEmail),
                    "to", List.of(Map.of("email", toEmail)),
                    "subject", subject,
                    "htmlContent", content));
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 == 2) return;
            // Brevo explains the reason here, such as an unverified sender or a blocked IP address
            logger.error("Brevo refused the email: {} {}", response.statusCode(), response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            logger.error("Could not reach Brevo", e);
        }
        throw new RuntimeException("We could not send the email. Please try again later.");
    }
}
