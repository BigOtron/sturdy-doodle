package dev.shermuhammad.ioc.beans.db;

import java.util.ArrayList;
import java.util.List;

/**
 * A stand-in for shared global state (a real database, a JDBC driver registry, a static cache).
 * Nothing here is a Spring bean: beans only meet through this class, never through injection.
 */
public final class Database {
    private static final List<String> TABLES = new ArrayList<>();
    private static int rows;

    private Database() {}

    public static void createTable(String name) { TABLES.add(name); }

    public static void insertRows(int count) {
        if (!TABLES.contains("orders")) {
            throw new IllegalStateException("table 'orders' does not exist");
        }
        rows += count;
    }

    public static List<String> tables() { return List.copyOf(TABLES); }

    public static int rows() { return rows; }

    public static void reset() {
        TABLES.clear();
        rows = 0;
    }
}
