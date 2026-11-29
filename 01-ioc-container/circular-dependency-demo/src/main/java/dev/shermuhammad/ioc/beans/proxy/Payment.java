package dev.shermuhammad.ioc.beans.proxy;

import org.springframework.beans.factory.annotation.Autowired;

/** In a setter cycle with Ledger. A post-processor wraps it in a proxy. */
public class Payment {
    private Ledger ledger;

    @Autowired
    public void setLedger(Ledger ledger) { this.ledger = ledger; }

    public String pay() { return "paid"; }

    public Ledger getLedger() { return ledger; }
}
