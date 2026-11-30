package dev.shermuhammad.ioc.beans;

/** A prototype whose construction always fails, like a client missing its configuration. */
public class PaymentClient {

    public PaymentClient(String apiKey) {
        Ids.next(PaymentClient.class);
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("payment.api-key is not set");
        }
    }
}
