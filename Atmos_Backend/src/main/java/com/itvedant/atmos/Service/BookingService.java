package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final NotificationService notificationService;
    private final EmailService emailService;
    private final RazorpayService razorpayService;

    public List<Booking> getUserBookings(Long userId) {
        if (userId == null)
            return List.of();
        return bookingRepository.findByUserId(userId);
    }

    public List<Booking> getOrganizerBookings(Long organizerId) {
        if (organizerId == null)
            return List.of();
        return bookingRepository.findByEventOrganizerId(organizerId);
    }

    // Cancels a ticket for its owner; returns true if money was sent back
    @Transactional
    public boolean cancelBooking(Long bookingId) {
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new RuntimeException("Booking not found"));

        com.itvedant.atmos.security.CurrentUser.requireOwner(booking.getUser().getId());

        if ("CANCELLED".equals(booking.getStatus()) || "EXPIRED".equals(booking.getStatus())) {
            throw new RuntimeException("Booking is already cancelled.");
        }
        if (!isUpcoming(booking)) {
            throw new RuntimeException("This event has already started, so the ticket can no longer be cancelled.");
        }
        return cancel(booking, false);
    }

    // Used before an event is deleted: ticket holders get their money back and are told
    @Transactional
    public void cancelAllForEvent(Long eventId) {
        bookingRepository.findByEventId(eventId).forEach(booking -> cancelIfHeld(booking, true));
    }

    // Used before an account is deleted
    @Transactional
    public void cancelAllForUser(Long userId) {
        bookingRepository.findByUserId(userId).forEach(booking -> cancelIfHeld(booking, false));
    }

    private void cancelIfHeld(Booking booking, boolean eventRemoved) {
        boolean held = "ACTIVE".equals(booking.getStatus()) || "PENDING_PAYMENT".equals(booking.getStatus());
        if (held && isUpcoming(booking)) cancel(booking, eventRemoved);
    }

    private boolean isUpcoming(Booking booking) {
        return booking.getEvent().getDateTime().isAfter(java.time.LocalDateTime.now());
    }

    // The refund goes first: if it fails, the exception leaves the ticket untouched
    private boolean cancel(Booking booking, boolean eventRemoved) {
        boolean wasTicket = "ACTIVE".equals(booking.getStatus());
        boolean paid = wasTicket && booking.getRazorpayPaymentId() != null;
        if (paid) {
            razorpayService.refund(booking.getRazorpayPaymentId());
            booking.setPaymentStatus("REFUNDED");
        }
        booking.setStatus("CANCELLED");
        bookingRepository.save(booking);

        Event event = booking.getEvent();
        event.setAvailableCapacity(event.getAvailableCapacity() + booking.getQuantity());
        eventRepository.save(event);

        if (wasTicket) {
            notificationService.createNotification(booking.getUser().getId(),
                (eventRemoved ? event.getTitle() + " will not take place, so your booking is cancelled."
                              : "Your booking for " + event.getTitle() + " has been cancelled.")
                    + (paid ? " Your full payment is on its way back." : ""),
                "CANCELLATION");
            emailService.sendCancellationEmail(booking.getUser().getEmail(), booking, paid, eventRemoved);
            if (!eventRemoved) {
                notificationService.createNotification(event.getOrganizerId(),
                    booking.getUser().getUsername() + " cancelled " + booking.getQuantity()
                        + (booking.getQuantity() > 1 ? " tickets for " : " ticket for ") + event.getTitle() + ".",
                    "ORGANIZER_NOTIFICATION");
            }
        }
        return paid;
    }
}
