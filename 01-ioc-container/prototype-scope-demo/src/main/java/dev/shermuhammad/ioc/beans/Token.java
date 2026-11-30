package dev.shermuhammad.ioc.beans;

/** A quiet prototype (no printing), so it can be created thousands of times. */
public class Token {

    private final int id = Ids.next(Token.class);

    public int id() {
        return id;
    }

    @Override
    public String toString() {
        return "Token#" + id;
    }
}
