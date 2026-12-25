package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import com.itvedant.atmos.security.CurrentUser;
import com.razorpay.Order;
import com.razorpay.RazorpayException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

// Every change from "waiting for payment" goes through here, with the booking row locked
@Service
@RequiredArgsConstructor
public class PaymentService {

    public enum Result { CONFIRMED, CANCELLED, SOLD_OUT }

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final RazorpayService razorpayService;

    // Returns the order to pay, or nothing when the ticket is free and already confirmed
    @Transactional
    public Optional<Order> start(Long bookingId) throws RazorpayException {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));
        CurrentUser.requireOwner(booking.getUser().getId());
        if (!"PENDING_PAYMENT".equals(booking.getStatus())) {
            throw new IllegalArgumentException("This booking is not waiting for payment.");
        }
        // A second order would replace the first, and a payment for the first could not be found again
        if (booking.getRazorpayOrderId() != null) {
            return Optional.of(razorpayService.fetchOrder(booking.getRazorpayOrderId()));
        }

        double amount = booking.getEvent().getPrice() * booking.getQuantity();
        // Razorpay does not accept orders for 0 rupees, and a free ticket needs no payment
        if (amount <= 0) {
            confirm(booking, null);
            return Optional.empty();
        }
        Order order = razorpayService.createOrder(amount, "INR", bookingId);
        booking.setRazorpayOrderId(order.get("id"));
        return Optional.of(order);
    }

    // Called by the browser, the webhook and the clean-up job. Calling it again for the same payment changes nothing.
    @Transactional
    public Result settle(String orderId, String paymentId) {
        Booking booking = bookingRepository.findByRazorpayOrderIdForUpdate(orderId).orElse(null);
        // The event or account was deleted while the payment was going through
        if (booking == null) {
            razorpayService.refund(paymentId);
            return Result.CANCELLED;
        }

        boolean samePayment = paymentId.equals(booking.getRazorpayPaymentId());
        switch (booking.getStatus()) {
            case "ACTIVE" -> {
                if (!samePayment) razorpayService.refund(paymentId);
                return Result.CONFIRMED;
            }
            case "CANCELLED" -> {
                if (!samePayment || !"REFUNDED".equals(booking.getPaymentStatus())) refund(booking, paymentId);
                return Result.CANCELLED;
            }
            case "EXPIRED" -> {
                if (eventRepository.takeSeats(booking.getEvent().getId(), booking.getQuantity()) == 0) {
                    refund(booking, paymentId);
                    return Result.SOLD_OUT;
                }
            }
            default -> { }
        }
        confirm(booking, paymentId);
        return Result.CONFIRMED;
    }

    // Gives the seats back, unless the booking was paid or cancelled in the meantime
    @Transactional
    public void expire(Long bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId).orElse(null);
        if (booking == null || !"PENDING_PAYMENT".equals(booking.getStatus())) return;
        booking.setStatus("EXPIRED");
        eventRepository.returnSeats(booking.getEvent().getId(), booking.getQuantity());
    }

    // If the refund fails, the exception undoes the rest and the next attempt starts again
    private void refund(Booking booking, String paymentId) {
        razorpayService.refund(paymentId);
        booking.setRazorpayPaymentId(paymentId);
        booking.setPaymentStatus("REFUNDED");
        booking.setStatus("CANCELLED");
    }

    // Turns a booking into a ticket and tells both sides
    private void confirm(Booking booking, String paymentId) {
        booking.setPaymentStatus("SUCCESS");
        booking.setStatus("ACTIVE");
        booking.setRazorpayPaymentId(paymentId);
        booking.setBookingHash(UUID.randomUUID().toString());

        Event event = booking.getEvent();
        boolean several = booking.getQuantity() > 1;
        notificationService.createNotification(booking.getUser().getId(),
            (several ? "Your " + booking.getQuantity() + " tickets for " : "Your ticket for ")
                + event.getTitle() + (several ? " are" : " is") + " confirmed.",
            "BOOKING");
        notificationService.createNotification(event.getOrganizerId(),
            booking.getUser().getUsername() + " booked " + booking.getQuantity()
                + (several ? " tickets for " : " ticket for ") + event.getTitle() + ".",
            "ORGANIZER_NOTIFICATION");
        emailService.sendBookingConfirmationEmail(booking.getUser().getEmail(), booking);
    }
}
