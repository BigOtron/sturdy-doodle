package dev.shermuhammad.ioc.beans.db;

import dev.shermuhammad.ioc.Log;
import org.springframework.beans.factory.DisposableBean;

/** Inserts rows, so it only works once the schema exists. */
public class SeedData implements DisposableBean {
    public SeedData() {
        Database.insertRows(3);
        Log.event("SeedData() created, inserted 3 rows");
    }

    @Override
    public void destroy() {
        Log.event("SeedData destroyed");
    }
}
