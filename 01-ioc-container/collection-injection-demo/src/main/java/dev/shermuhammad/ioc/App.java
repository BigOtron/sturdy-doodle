package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.convert.PortsHolder;
import dev.shermuhammad.ioc.beans.empty.CtorPlugins;
import dev.shermuhammad.ioc.beans.empty.FieldPlugins;
import dev.shermuhammad.ioc.beans.empty.OptionalFieldPlugins;
import dev.shermuhammad.ioc.beans.literal.ServerSettings;
import dev.shermuhammad.ioc.beans.notify.EmailNotifier;
import dev.shermuhammad.ioc.beans.notify.NotificationHub;
import dev.shermuhammad.ioc.beans.notify.Notifier;
import dev.shermuhammad.ioc.beans.notify.PushNotifier;
import dev.shermuhammad.ioc.beans.notify.SmsNotifier;
import dev.shermuhammad.ioc.beans.trap.NamedFieldPalette;
import dev.shermuhammad.ioc.beans.trap.Palette;
import dev.shermuhammad.ioc.config.ColorsConfig;
import dev.shermuhammad.ioc.config.LiteralCollectionsConfig;
import dev.shermuhammad.ioc.config.NotifierConfig;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;

public class App {
    public static void main(String[] args) {
        System.out.println("== 1. Collections you write yourself: plain Java in a @Bean method ==");
        try (var ctx = new AnnotationConfigApplicationContext(LiteralCollectionsConfig.class)) {
            ServerSettings s = ctx.getBean(ServerSettings.class);
            System.out.println("adminEmails.support   = " + s.getAdminEmails().getProperty("support"));
            System.out.println("someList              = " + s.getSomeList());
            System.out.println("someMap               = " + s.getSomeMap());
            System.out.println("someSet               = " + s.getSomeSet());
            System.out.println("list holds the bean?  = " + (s.getSomeList().get(1) == ctx.getBean("myDataSource")));
        }

        System.out.println();
        System.out.println("== 2. Collections Spring fills for you: every bean of the element type ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            // registration order: email(@Order 2), sms(@Order 1), push(no order), slack(@Bean @Order 0)
            ctx.register(EmailNotifier.class, SmsNotifier.class, PushNotifier.class, NotifierConfig.class);
            ctx.registerBean("hub", NotificationHub.class);
            ctx.refresh();
            NotificationHub hub = ctx.getBean(NotificationHub.class);
            System.out.println("registration order    = " + Arrays.toString(ctx.getBeanNamesForType(Notifier.class)));
            System.out.println("List<Notifier>        = " + hub.list + "  " + hub.list.getClass().getSimpleName());
            System.out.println("Notifier[]            = " + Arrays.toString(hub.array));
            System.out.println("Set<Notifier>         = " + hub.set + "  " + hub.set.getClass().getSimpleName());
            System.out.println("Map<String, Notifier> = " + hub.map + "  " + hub.map.getClass().getSimpleName());
            System.out.println("provider.stream()     = " + hub.provider.stream().toList());
            System.out.println("provider.orderedStream= " + hub.provider.orderedStream().toList());
        }

        System.out.println();
        System.out.println("== 3. No beans of the element type ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("ctorPlugins", CtorPlugins.class);
            ctx.registerBean("optionalFieldPlugins", OptionalFieldPlugins.class);
            ctx.refresh();
            System.out.println("constructor List<Plugin>           = " + ctx.getBean(CtorPlugins.class).plugins);
            OptionalFieldPlugins o = ctx.getBean(OptionalFieldPlugins.class);
            System.out.println("@Autowired(required=false) field   = " + o.notRequired);
            System.out.println("ObjectProvider<Plugin>.stream()    = " + o.provider.stream().toList());
        }
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("fieldPlugins", FieldPlugins.class);
            ctx.refresh();
        } catch (RuntimeException e) {
            System.out.println("@Autowired field List<Plugin>      FAILED: " + e.getClass().getSimpleName());
            System.out.println("  root cause: " + rootCause(e));
        }

        System.out.println();
        System.out.println("== 4. Trap: a bean that IS a List<String> ==");
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(ColorsConfig.class);
            ctx.registerBean("palette", Palette.class);
            ctx.registerBean("namedFieldPalette", NamedFieldPalette.class);
            ctx.refresh();
            Palette p = ctx.getBean(Palette.class);
            System.out.println("List<String> by type              = " + p.byType);
            System.out.println("@Qualifier(\"colors\") List<String> = " + p.byQualifier);
            System.out.println("field named 'colors'              = " + ctx.getBean(NamedFieldPalette.class).colors);
        }

        System.out.println();
        System.out.println("== 5. Strongly-typed elements: \"8080,8081\" -> List<Integer> ==");
        System.out.println("-- without a ConversionService:");
        printPorts(false);
        System.out.println("-- with a DefaultConversionService bean named \"conversionService\":");
        printPorts(true);
    }

    private static void printPorts(boolean withConversionService) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.getEnvironment().getPropertySources()
                    .addFirst(new MapPropertySource("demo", Map.of("server.ports", "8080,8081")));
            if (withConversionService) {
                ctx.getBeanFactory().registerSingleton("conversionService", new DefaultConversionService());
            }
            ctx.registerBean("portsHolder", PortsHolder.class);
            ctx.refresh();
            List<Integer> ports = ctx.getBean(PortsHolder.class).ports;
            System.out.println("ports = " + ports + ", ports.get(0) + 1 = " + (ports.get(0) + 1));
        } catch (RuntimeException e) {
            System.out.println("FAILED: " + e.getClass().getSimpleName());
            System.out.println("  root cause: " + rootCause(e));
        }
    }

    static String rootCause(Throwable e) {
        Throwable root = NestedExceptionUtils.getMostSpecificCause(e);
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }
}
