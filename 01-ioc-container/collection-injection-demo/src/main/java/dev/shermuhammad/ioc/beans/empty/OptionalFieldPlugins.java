package dev.shermuhammad.ioc.beans.empty;

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;

public class OptionalFieldPlugins {
    @Autowired(required = false)
    public @Nullable List<Plugin> notRequired;

    @Autowired
    public ObjectProvider<Plugin> provider;
}
