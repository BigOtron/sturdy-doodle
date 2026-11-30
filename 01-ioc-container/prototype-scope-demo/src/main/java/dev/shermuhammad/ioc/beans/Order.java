package dev.shermuhammad.ioc.beans;

/** A prototype that needs another prototype, to show nested prototype creation. */
public class Order {

    private final int id = Ids.next(Order.class);
    private final Cart cart;

    public Order(Cart cart) {
        this.cart = cart;
        System.out.println("  new " + this + " with " + cart);
    }

    public Cart cart() {
        return cart;
    }

    @Override
    public String toString() {
        return "Order#" + id;
    }
}
