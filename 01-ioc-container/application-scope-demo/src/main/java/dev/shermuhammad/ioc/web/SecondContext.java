package dev.shermuhammad.ioc.web;

import jakarta.servlet.ServletContext;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;

import java.util.Map;

/**
 * Builds what a second DispatcherServlet would build: a child web context on the SAME ServletContext,
 * with its own bean definitions. Its refresh registers its own ServletContextScope.
 */
public final class SecondContext {

    private SecondContext() {
    }

    public static AnnotationConfigWebApplicationContext create(ApplicationContext parent, ServletContext sc,
                                                               Class<?>... componentClasses) {
        AnnotationConfigWebApplicationContext child = new AnnotationConfigWebApplicationContext();
        child.setParent(parent);
        child.setServletContext(sc);
        child.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("child", Map.of("demo.context-name", "child")));
        child.register(componentClasses);
        child.refresh();
        return child;
    }
}
