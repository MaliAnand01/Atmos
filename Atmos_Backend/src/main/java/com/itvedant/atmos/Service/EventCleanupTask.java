package com.itvedant.atmos.Service;

import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Entity.User;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import com.itvedant.atmos.Repo.UserRepository;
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

    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;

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

    // Gives back seats held by checkouts that were never paid
    @Transactional
    @Scheduled(fixedDelay = 10 * 60 * 1000)
    public void releaseUnpaidSeats() {
        List<Booking> unpaid = bookingRepository.findByStatusAndBookingTimeBefore(
                "PENDING_PAYMENT", LocalDateTime.now().minusMinutes(PAYMENT_MINUTES));
        for (Booking booking : unpaid) {
            booking.setStatus("EXPIRED");
            Event event = booking.getEvent();
            event.setAvailableCapacity(event.getAvailableCapacity() + booking.getQuantity());
        }
        if (!unpaid.isEmpty()) logger.info("Released seats from {} unpaid bookings", unpaid.size());
    }
}
