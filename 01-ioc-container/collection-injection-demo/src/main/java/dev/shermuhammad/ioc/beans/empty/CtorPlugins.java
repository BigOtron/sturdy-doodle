package dev.shermuhammad.ioc.beans.empty;

import java.util.List;

public class CtorPlugins {
    public final List<Plugin> plugins;

    public CtorPlugins(List<Plugin> plugins) {
        this.plugins = plugins;
    }
}
