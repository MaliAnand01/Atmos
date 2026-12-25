package com.itvedant.atmos.Service;

// The ticket must stay as it is when its money could not be sent back
public class RefundFailedException extends RuntimeException {
    public RefundFailedException() {
        super("We could not send the refund, so nothing was cancelled. Please try again later.");
    }
}
