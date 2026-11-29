package dev.shermuhammad.ioc.beans.db;

import dev.shermuhammad.ioc.Log;
import org.springframework.beans.factory.DisposableBean;

/** Creates the schema as a side effect of being created. Nobody injects it. */
public class SchemaMigrator implements DisposableBean {
    public SchemaMigrator() {
        Database.createTable("orders");
        Log.event("SchemaMigrator() created, table 'orders' created");
    }

    @Override
    public void destroy() {
        Log.event("SchemaMigrator destroyed");
    }
}
