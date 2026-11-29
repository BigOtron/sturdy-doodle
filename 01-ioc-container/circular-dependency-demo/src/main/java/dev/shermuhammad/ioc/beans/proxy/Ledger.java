package dev.shermuhammad.ioc.beans.proxy;

import org.springframework.beans.factory.annotation.Autowired;

public class Ledger {
    private Payment payment;

    @Autowired
    public void setPayment(Payment payment) { this.payment = payment; }

    public Payment getPayment() { return payment; }
}
