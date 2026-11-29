package dev.shermuhammad.ioc.beans.empty;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

public class FieldPlugins {
    @Autowired
    public List<Plugin> plugins;
}
