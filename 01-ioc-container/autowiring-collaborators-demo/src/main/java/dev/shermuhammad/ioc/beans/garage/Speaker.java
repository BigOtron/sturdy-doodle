package dev.shermuhammad.ioc.beans.garage;

public class Speaker {
    private final String position;

    public Speaker(String position) { this.position = position; }

    @Override public String toString() { return position; }
}
