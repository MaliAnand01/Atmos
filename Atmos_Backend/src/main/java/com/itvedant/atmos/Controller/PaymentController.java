package com.itvedant.atmos.Controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itvedant.atmos.Repo.BookingRepository;
import com.itvedant.atmos.Service.PaymentService;
import com.itvedant.atmos.Service.RazorpayService;
import com.razorpay.Order;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    @Value("${RAZORPAY_KEY_ID:}")
    private String keyId;

    private final PaymentService paymentService;
    private final RazorpayService razorpayService;
    private final BookingRepository bookingRepository;
    private final ObjectMapper json;

    // Creates a Razorpay order for the given booking and returns payment details to the frontend
    @PostMapping("/create-order/{bookingId}")
    public ResponseEntity<?> createOrder(@PathVariable Long bookingId) {
        try {
            Optional<Order> order = paymentService.start(bookingId);
            if (order.isEmpty()) return ResponseEntity.ok(Map.of("free", true));
            return ResponseEntity.ok(Map.of(
                "orderId", order.get().get("id").toString(),
                "amount", order.get().get("amount").toString(),
                "currency", order.get().get("currency").toString(),
                "keyId", keyId
            ));
        } catch (AccessDeniedException e) {
            throw e;
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of("error", e.getMessage()));
        }
    }

    // The buyer's browser reports a payment
    @PostMapping("/verify-payment")
    public ResponseEntity<?> verifyPayment(@RequestBody Map<String, String> data) {
        String orderId = data.get("razorpay_order_id");
        String paymentId = data.get("razorpay_payment_id");
        if (!razorpayService.verifySignature(orderId, paymentId, data.get("razorpay_signature"))) {
            return ResponseEntity.badRequest().body(Map.of("status", "failed", "message", "Invalid signature."));
        }
        return switch (paymentService.settle(orderId, paymentId)) {
            case CONFIRMED -> ResponseEntity.ok(Map.of("status", "success", "message", "Payment verified."));
            case CANCELLED -> refunded("This booking was cancelled, so your payment is being refunded.");
            case SOLD_OUT -> refunded("The payment came too late and the event is sold out, so your payment is being refunded.");
        };
    }

    // Razorpay reports a payment. Any answer other than 2xx makes it try again later.
    @PostMapping("/webhook")
    public ResponseEntity<?> webhook(@RequestBody byte[] body,
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature) throws IOException {
        if (!razorpayService.verifyWebhook(body, signature)) {
            return ResponseEntity.badRequest().body(Map.of("error", "Invalid signature."));
        }
        JsonNode event = json.readTree(body);
        JsonNode payment = event.path("payload").path("payment").path("entity");
        String orderId = payment.path("order_id").asText("");
        if ("payment.captured".equals(event.path("event").asText()) && !orderId.isEmpty()
                && (bookingRepository.existsByRazorpayOrderId(orderId) || razorpayService.isAtmosOrder(orderId))) {
            paymentService.settle(orderId, payment.path("id").asText());
        }
        return ResponseEntity.ok(Map.of("received", true));
    }

    private ResponseEntity<?> refunded(String message) {
        return ResponseEntity.badRequest().body(Map.of("status", "failed", "error", message));
    }
}
