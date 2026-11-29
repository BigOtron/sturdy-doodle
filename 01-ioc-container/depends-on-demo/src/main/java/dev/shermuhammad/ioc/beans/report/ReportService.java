package dev.shermuhammad.ioc.beans.report;

import dev.shermuhammad.ioc.Log;
import dev.shermuhammad.ioc.beans.db.Database;
import java.util.List;
import org.springframework.beans.factory.DisposableBean;

/** Reads the database in its constructor. It has no field or parameter for the migrator. */
public class ReportService implements DisposableBean {
    private final List<String> tablesSeen = Database.tables();
    private final int rowsSeen = Database.rows();

    public ReportService() {
        Log.event(getClass().getSimpleName() + "() created, sees tables=" + tablesSeen + ", rows=" + rowsSeen);
    }

    public List<String> tablesSeen() { return tablesSeen; }

    public int rowsSeen() { return rowsSeen; }

    @Override
    public void destroy() {
        Log.event(getClass().getSimpleName() + " destroyed");
    }
}
