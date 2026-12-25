package com.itvedant.atmos.Service;

import com.razorpay.Order;
import com.razorpay.Payment;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

@Service
public class RazorpayService {

    private static final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(RazorpayService.class);
    private static final String RECEIPT_PREFIX = "receipt_booking_";

    public record OrderPayment(String id, boolean captured) {}

    @Value("${RAZORPAY_KEY_ID:}")
    private String keyId;

    @Value("${RAZORPAY_KEY_SECRET:}")
    private String keySecret;

    @Value("${RAZORPAY_WEBHOOK_SECRET:}")
    private String webhookSecret;

    private RazorpayClient client;

    @PostConstruct
    public void init() throws RazorpayException {
        this.client = new RazorpayClient(keyId, keySecret);
    }

    public Order createOrder(Double amount, String currency, Long bookingId) throws RazorpayException {
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", (int)(amount * 100));
        orderRequest.put("currency", currency);
        orderRequest.put("receipt", RECEIPT_PREFIX + bookingId);
        
        return client.orders.create(orderRequest);
    }

    public Order fetchOrder(String orderId) throws RazorpayException {
        return client.orders.fetch(orderId);
    }

    // The webhook reports every payment on the Razorpay account, not only those made through Atmos
    public boolean isAtmosOrder(String orderId) {
        try {
            Object receipt = fetchOrder(orderId).get("receipt");
            return String.valueOf(receipt).startsWith(RECEIPT_PREFIX);
        } catch (RazorpayException e) {
            throw new IllegalStateException("Could not look up order " + orderId, e);
        }
    }

    // The captured payment of an order, or one still being processed; null if there is neither
    public OrderPayment findPayment(String orderId) {
        try {
            OrderPayment processing = null;
            for (Payment payment : client.orders.fetchPayments(orderId)) {
                String id = payment.get("id");
                String status = payment.get("status");
                if ("captured".equals(status)) return new OrderPayment(id, true);
                if ("authorized".equals(status)) processing = new OrderPayment(id, false);
            }
            return processing;
        } catch (RazorpayException e) {
            throw new IllegalStateException("Could not look up payments for order " + orderId, e);
        }
    }

    // Sends the full payment back. Safe to call again: a payment that is already refunded counts as done.
    public void refund(String paymentId) {
        try {
            if ("refunded".equals(client.payments.fetch(paymentId).get("status"))) return;
            client.payments.refund(paymentId, new JSONObject());
        } catch (RazorpayException e) {
            logger.error("Refund failed for payment {}: {}", paymentId, e.getMessage());
            throw new RefundFailedException();
        }
    }

    public boolean verifySignature(String orderId, String paymentId, String signature) {
        try {
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", orderId);
            options.put("razorpay_payment_id", paymentId);
            options.put("razorpay_signature", signature);

            return Utils.verifyPaymentSignature(options, keySecret);
        } catch (Exception e) {
            return false;
        }
    }

    // Checks the exact bytes that arrived: parsing and rewriting the JSON could change them
    public boolean verifyWebhook(byte[] body, String signature) {
        if (webhookSecret.isBlank() || signature == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(body));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
