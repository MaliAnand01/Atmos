package com.itvedant.atmos;

import com.itvedant.atmos.DTO.EventUpdateDTO;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import com.itvedant.atmos.Service.EventService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "TEST_DB_NAME=race")
class SeatRaceTests {

    static final long EVENT = 5L, BUYER = 2L;

    @Autowired EventService eventService;
    @Autowired EventRepository events;
    @Autowired BookingRepository bookings;

    @Test
    void oneSeatIsSoldOnce() throws Exception {
        sellTo(8, 1);
    }

    @Test
    void aHundredBuyersShareTwentySeats() throws Exception {
        sellTo(100, 20);
    }

    @Test
    void editingAnEventDoesNotBringSoldSeatsBack() throws Exception {
        openWith(20);
        EventUpdateDTO newTitle = new EventUpdateDTO();
        newTitle.setTitle("New title");
        Callable<Object> buy = () -> eventService.bookEvent(BUYER, EVENT, 1);
        Callable<Object> edit = () -> eventService.updateEvent(EVENT, newTitle);
        int done = atTheSameMoment(Stream.concat(times(20, buy), times(20, edit)).toList());
        assertEquals(40, done);
        assertEquals(0, seatsLeft());
    }

    @Test
    void capacityCannotDropBelowSoldSeats() {
        openWith(10);
        eventService.bookEvent(BUYER, EVENT, 6);

        EventUpdateDTO smaller = new EventUpdateDTO();
        smaller.setTotalCapacity(5);
        assertThrows(RuntimeException.class, () -> eventService.updateEvent(EVENT, smaller));
        assertEquals(4, seatsLeft());

        smaller.setTotalCapacity(8);
        assertEquals(2, eventService.updateEvent(EVENT, smaller).getAvailableCapacity());
    }

    void sellTo(int buyers, int seats) throws Exception {
        openWith(seats);
        long before = bookings.count();
        int sold = atTheSameMoment(times(buyers, () -> eventService.bookEvent(BUYER, EVENT, 1)).toList());
        assertEquals(seats, sold);
        assertEquals(seats, bookings.count() - before);
        assertEquals(0, seatsLeft());
    }

    void openWith(int seats) {
        Event event = events.findById(EVENT).orElseThrow();
        event.setTotalCapacity(seats);
        event.setAvailableCapacity(seats);
        events.save(event);
    }

    int seatsLeft() {
        return events.findById(EVENT).orElseThrow().getAvailableCapacity();
    }

    Stream<Callable<Object>> times(int count, Callable<Object> action) {
        return IntStream.range(0, count).mapToObj(i -> action);
    }

    static int atTheSameMoment(List<Callable<Object>> actions) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(actions.size());
        for (Callable<Object> action : actions) {
            pool.submit(() -> {
                start.await();
                action.call();
                return succeeded.incrementAndGet();
            });
        }
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(30, TimeUnit.SECONDS));
        return succeeded.get();
    }
}
