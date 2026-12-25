package com.itvedant.atmos;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.itvedant.atmos.Entity.Booking;
import com.itvedant.atmos.Entity.Event;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Repo.EventRepository;
import com.itvedant.atmos.Repo.NotificationRepository;
import com.itvedant.atmos.Service.EmailService;
import com.itvedant.atmos.Service.EventCleanupTask;
import com.itvedant.atmos.Service.EventService;
import com.itvedant.atmos.Service.RazorpayService;
import com.itvedant.atmos.Service.RazorpayService.OrderPayment;
import com.itvedant.atmos.Service.RefundFailedException;
import com.razorpay.Order;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static com.itvedant.atmos.SeatRaceTests.atTheSameMoment;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {"TEST_DB_NAME=payments", "RAZORPAY_WEBHOOK_SECRET=test-webhook-secret"})
@AutoConfigureMockMvc
class PaymentTests {

    static final long EVENT = 5L, BUYER = 2L;
    static int next = 0;

    @MockitoSpyBean RazorpayService razorpay;
    @MockitoBean EmailService email;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired EventService eventService;
    @Autowired EventCleanupTask cleanup;
    @Autowired EventRepository events;
    @Autowired BookingRepository bookings;
    @Autowired NotificationRepository notifications;

    @BeforeEach
    void razorpayKnowsNothingYet() {
        doReturn(true).when(razorpay).verifySignature(anyString(), anyString(), anyString());
        doReturn(null).when(razorpay).findPayment(anyString());
        doReturn(true).when(razorpay).isAtmosOrder(anyString());
        doNothing().when(razorpay).refund(anyString());
        cleanup.releaseUnpaidSeats();
    }

    @Test
    void theTicketArrivesWhenTheBrowserNeverComesBack() throws Exception {
        Booking booking = waitingForPayment(EVENT);
        assertEquals(200, webhook(booking));
        assertEquals("ACTIVE", status(booking));
    }

    @Test
    void aWebhookWithoutTheRightSignatureIsRefused() throws Exception {
        Booking booking = waitingForPayment(EVENT);
        String body = captured(booking);
        assertEquals(400, webhook(body, null));
        assertEquals(400, webhook(body, sign(body.replace("captured", "failed"))));
        assertEquals(400, webhook(body + " ", sign(body)));
        assertEquals("PENDING_PAYMENT", status(booking));
    }

    @Test
    void browserAndWebhookTogetherGiveOneTicket() throws Exception {
        for (int i = 0; i < 10; i++) {
            Booking booking = waitingForPayment(EVENT);
            long notices = notifications.countByUserIdAndIsReadFalse(BUYER);
            Callable<Object> browser = () -> browser(booking), webhook = () -> webhook(booking);
            assertEquals(6, atTheSameMoment(List.of(browser, webhook, browser, webhook, browser, webhook)));
            assertEquals("ACTIVE", status(booking));
            assertEquals(1, notifications.countByUserIdAndIsReadFalse(BUYER) - notices);
            verify(email, times(1)).sendBookingConfirmationEmail(any(), argThat(b -> b.getId().equals(booking.getId())));
        }
        verify(razorpay, never()).refund(anyString());
    }

    @Test
    void cleanupAsksRazorpayBeforeReleasingSeats() {
        int seats = seatsLeft();
        Booking paid = old(waitingForPayment(EVENT)), unpaid = old(waitingForPayment(EVENT));
        doReturn(new OrderPayment(payment(paid), true)).when(razorpay).findPayment(paid.getRazorpayOrderId());
        cleanup.releaseUnpaidSeats();
        assertEquals("ACTIVE", status(paid));
        assertEquals("EXPIRED", status(unpaid));
        assertEquals(seats - 2, seatsLeft());
    }

    @Test
    void seatsStayHeldWhileThePaymentIsUnclear() {
        Booking onItsWay = old(waitingForPayment(EVENT)), unknown = old(waitingForPayment(EVENT)), unpaid = old(waitingForPayment(EVENT));
        doReturn(new OrderPayment(payment(onItsWay), false)).when(razorpay).findPayment(onItsWay.getRazorpayOrderId());
        doThrow(new IllegalStateException("Razorpay is down")).when(razorpay).findPayment(unknown.getRazorpayOrderId());
        cleanup.releaseUnpaidSeats();
        assertEquals("PENDING_PAYMENT", status(onItsWay));
        assertEquals("PENDING_PAYMENT", status(unknown));
        assertEquals("EXPIRED", status(unpaid));
    }

    @Test
    void paymentAndCleanupAtTheSameMomentKeepTheSeatCountRight() throws Exception {
        int seats = seatsLeft();
        List<Booking> paid = new ArrayList<>();
        List<Callable<Object>> actions = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            Booking booking = old(waitingForPayment(EVENT));
            paid.add(booking);
            actions.add(() -> browser(booking));
        }
        for (int i = 0; i < 3; i++) actions.add(() -> { cleanup.releaseUnpaidSeats(); return null; });
        atTheSameMoment(actions);
        for (Booking booking : paid) assertEquals("ACTIVE", status(booking));
        assertEquals(seats - 30, seatsLeft());
    }

    @Test
    void aPaymentFoundAfterTheBookingClosedIsSettled() {
        int seats = seatsLeft();
        Booking expired = old(waitingForPayment(EVENT)), cancelled = old(waitingForPayment(EVENT));
        cleanup.releaseUnpaidSeats();
        cancelled.setStatus("CANCELLED");
        bookings.save(cancelled);
        assertEquals("EXPIRED", status(expired));
        assertEquals(seats, seatsLeft());

        for (Booking booking : List.of(expired, cancelled)) {
            doReturn(new OrderPayment(payment(booking), true)).when(razorpay).findPayment(booking.getRazorpayOrderId());
        }
        cleanup.checkClosedBookings();
        cleanup.checkClosedBookings();
        assertEquals("ACTIVE", status(expired));
        assertEquals("CANCELLED", status(cancelled));
        assertEquals(seats - 2, seatsLeft());
        verify(razorpay, times(1)).refund(payment(cancelled));
        verify(razorpay, never()).refund(payment(expired));
    }

    @Test
    void aFailedRefundIsTriedAgain() throws Exception {
        Booking booking = waitingForPayment(EVENT);
        booking.setStatus("CANCELLED");
        bookings.save(booking);
        doThrow(new RefundFailedException()).doNothing().when(razorpay).refund(payment(booking));
        assertEquals(502, webhook(booking));
        assertEquals("PENDING", bookings.findById(booking.getId()).orElseThrow().getPaymentStatus());
        assertEquals(200, webhook(booking));
        assertEquals(200, webhook(booking));
        assertEquals("REFUNDED", bookings.findById(booking.getId()).orElseThrow().getPaymentStatus());
        verify(razorpay, times(2)).refund(payment(booking));
    }

    @Test
    void paymentsThatAreNotForAtmosAreLeftAlone() throws Exception {
        Booking unknown = new Booking();
        unknown.setRazorpayOrderId("order_elsewhere");
        doReturn(false).when(razorpay).isAtmosOrder("order_elsewhere");
        assertEquals(200, webhook(unknown));
        verify(razorpay, never()).refund(anyString());
    }

    @Test
    void askingToPayTwiceKeepsTheSameOrder() throws Exception {
        Booking booking = eventService.bookEvent(BUYER, EVENT, 2);
        Order order = new Order(new JSONObject(Map.of("id", "order_twice", "amount", 100, "currency", "INR")));
        doReturn(order).when(razorpay).createOrder(any(), any(), any());
        doReturn(order).when(razorpay).fetchOrder("order_twice");
        var buyer = authentication(new UsernamePasswordAuthenticationToken(BUYER, null, List.of()));
        Callable<Object> pay = () -> {
            var reply = mvc.perform(post("/api/payments/create-order/" + booking.getId()).with(buyer)).andReturn().getResponse();
            assertEquals("order_twice", json.readTree(reply.getContentAsString()).path("orderId").asText());
            return null;
        };
        assertEquals(4, atTheSameMoment(List.of(pay, pay, pay, pay)));
        verify(razorpay, times(1)).createOrder(any(), any(), any());
    }

    @Test
    void aPaymentIsRefundedWhenItsEventIsDeletedAtTheSameMoment() throws Exception {
        for (int i = 0; i < 10; i++) {
            Event event = events.findById(EVENT).orElseThrow();
            Event copy = Event.builder().title("Short-lived").energyLevel(5).dateTime(LocalDateTime.now().plusDays(9))
                    .totalCapacity(10).availableCapacity(10).venue(event.getVenue()).price(10.0).build();
            long id = events.save(copy).getId();
            Booking booking = waitingForPayment(id);
            atTheSameMoment(List.of(() -> webhook(booking), () -> { eventService.deleteEvent(id); return null; }));
            assertFalse(events.existsById(id));
            verify(razorpay, times(1)).refund(payment(booking));
        }
    }

    Booking waitingForPayment(long eventId) {
        Booking booking = eventService.bookEvent(BUYER, eventId, 2);
        booking.setRazorpayOrderId("order_" + ++next);
        return bookings.save(booking);
    }

    Booking old(Booking booking) {
        booking.setBookingTime(LocalDateTime.now().minusHours(1));
        return bookings.save(booking);
    }

    String payment(Booking booking) {
        return booking.getRazorpayOrderId().replace("order", "pay");
    }

    String status(Booking booking) {
        return bookings.findById(booking.getId()).orElseThrow().getStatus();
    }

    int seatsLeft() {
        return events.findById(EVENT).orElseThrow().getAvailableCapacity();
    }

    int browser(Booking booking) throws Exception {
        return mvc.perform(post("/api/payments/verify-payment").with(user("buyer")).contentType("application/json")
                .content(json.writeValueAsString(Map.of("razorpay_order_id", booking.getRazorpayOrderId(),
                        "razorpay_payment_id", payment(booking), "razorpay_signature", "good"))))
                .andReturn().getResponse().getStatus();
    }

    String captured(Booking booking) throws Exception {
        return json.writeValueAsString(Map.of("event", "payment.captured", "payload", Map.of("payment", Map.of("entity",
                Map.of("id", payment(booking), "order_id", booking.getRazorpayOrderId(), "status", "captured")))));
    }

    int webhook(Booking booking) throws Exception {
        String body = captured(booking);
        return webhook(body, sign(body));
    }

    int webhook(String body, String signature) throws Exception {
        var request = post("/api/payments/webhook").contentType("application/json").content(body);
        if (signature != null) request.header("X-Razorpay-Signature", signature);
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    String sign(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-webhook-secret".getBytes(), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes()));
    }
}
