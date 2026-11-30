package dev.shermuhammad.ioc.beans;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

/** A singleton with two injection points for the same prototype, plus a provider. */
public class Checkout {

    @Autowired
    private Token first;

    @Autowired
    private Token second;

    @Autowired
    private ObjectProvider<Token> tokens;

    public Token first() {
        return first;
    }

    public Token second() {
        return second;
    }

    public Token fresh() {
        return tokens.getObject();
    }
}
