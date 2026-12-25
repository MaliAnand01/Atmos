package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Entity.User;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import com.itvedant.atmos.Repo.UserRepository;
import com.itvedant.atmos.Service.RazorpayService.OrderPayment;
import com.itvedant.atmos.config.DataLoader;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

// @Lazy(false): the app starts beans lazily, and a scheduled task nobody asks for would never run
@Service
@Lazy(false)
@RequiredArgsConstructor
public class EventCleanupTask {

    private static final Logger logger = LoggerFactory.getLogger(EventCleanupTask.class);
    private static final int PAYMENT_MINUTES = 30;
    private static final int LATE_PAYMENT_DAYS = 3;

    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final RazorpayService razorpayService;
    private final PaymentService paymentService;

    // Hides past events. The demo organizer's events move ahead 30 days instead, so the site never runs empty.
    @Transactional
    @Scheduled(fixedDelay = 10 * 60 * 1000)
    public void updatePastEvents() {
        LocalDateTime now = LocalDateTime.now();
        Long demoOrganizer = userRepository.findByEmail(DataLoader.DEMO_ORGANIZER_EMAIL).map(User::getId).orElse(null);
        List<Event> pastEvents = eventRepository.findAllByDateTimeBeforeAndActiveTrue(now);
        for (Event event : pastEvents) {
            if (demoOrganizer != null && demoOrganizer.equals(event.getOrganizerId())) {
                while (event.getDateTime().isBefore(now)) event.setDateTime(event.getDateTime().plusDays(30));
            } else {
                event.setActive(false);
            }
        }
        if (!pastEvents.isEmpty()) logger.info("Updated {} past events", pastEvents.size());
    }

    // Gives back seats held by checkouts that were never paid, after asking Razorpay whether that is true
    @Scheduled(fixedDelay = 10 * 60 * 1000)
    public void releaseUnpaidSeats() {
        List<Booking> unpaid = bookingRepository.findByStatusAndBookingTimeBefore(
                "PENDING_PAYMENT", LocalDateTime.now().minusMinutes(PAYMENT_MINUTES));
        for (Booking booking : unpaid) {
            reconcile(booking, () -> paymentService.expire(booking.getId()));
        }
    }

    // A payment can still arrive after its booking was closed. It becomes a ticket or goes back.
    @Scheduled(fixedDelay = 60 * 60 * 1000)
    public void checkClosedBookings() {
        List<Booking> closed = bookingRepository.findByStatusInAndPaymentStatusAndRazorpayOrderIdNotNullAndBookingTimeAfter(
                List.of("EXPIRED", "CANCELLED"), "PENDING", LocalDateTime.now().minusDays(LATE_PAYMENT_DAYS));
        for (Booking booking : closed) {
            reconcile(booking, () -> { });
        }
    }

    // Razorpay is asked outside a transaction, so a slow answer holds no locks.
    // One booking that fails is tried again next time and does not stop the others.
    private void reconcile(Booking booking, Runnable whenUnpaid) {
        try {
            String orderId = booking.getRazorpayOrderId();
            OrderPayment payment = orderId == null ? null : razorpayService.findPayment(orderId);
            if (payment == null) {
                whenUnpaid.run();
            } else if (payment.captured()) {
                logger.info("Booking {}: found a payment nobody reported, {}", booking.getId(),
                        paymentService.settle(orderId, payment.id()));
            }
        } catch (RuntimeException e) {
            logger.warn("Booking {} could not be checked: {}", booking.getId(), e.getMessage());
        }
    }
}
