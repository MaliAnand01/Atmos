package com.itvedant.atmos.Service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;

@Service
public class RazorpayService {

    private static final org.slf4j.Logger logger = org.slf4j.LoggerFactory.getLogger(RazorpayService.class);

    @Value("${RAZORPAY_KEY_ID:}")
    private String keyId;

    @Value("${RAZORPAY_KEY_SECRET:}")
    private String keySecret;

    private RazorpayClient client;

    @PostConstruct
    public void init() throws RazorpayException {
        this.client = new RazorpayClient(keyId, keySecret);
    }

    public Order createOrder(Double amount, String currency, String receipt) throws RazorpayException {
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", (int)(amount * 100));
        orderRequest.put("currency", currency);
        orderRequest.put("receipt", receipt);
        
        return client.orders.create(orderRequest);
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
}
