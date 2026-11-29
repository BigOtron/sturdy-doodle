package dev.shermuhammad.ioc.beans.report;

import org.springframework.context.annotation.DependsOn;

/** Same class as {@link ReportService}, plus one annotation. */
@DependsOn("schemaMigrator")
public class MigratedReportService extends ReportService {
}
