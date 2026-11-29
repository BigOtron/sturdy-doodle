package dev.shermuhammad.ioc.beans.trap;

import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;

public class Palette {
    public final List<String> byType;
    public final List<String> byQualifier;

    public Palette(List<String> byType, @Qualifier("colors") List<String> byQualifier) {
        this.byType = byType;
        this.byQualifier = byQualifier;
    }
}
