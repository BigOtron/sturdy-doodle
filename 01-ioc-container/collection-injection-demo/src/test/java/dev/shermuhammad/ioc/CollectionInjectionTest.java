package dev.shermuhammad.ioc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.NoSuchBeanDefinitionException;
import org.springframework.beans.factory.UnsatisfiedDependencyException;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.core.convert.support.DefaultConversionService;
import org.springframework.core.env.MapPropertySource;

class CollectionInjectionTest {

    private static List<String> channels(Iterable<Notifier> notifiers) {
        var out = new ArrayList<String>();
        notifiers.forEach(n -> out.add(n.channel()));
        return out;
    }

    private static AnnotationConfigApplicationContext notifierContext() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.register(EmailNotifier.class, SmsNotifier.class, PushNotifier.class, NotifierConfig.class);
        ctx.registerBean("hub", NotificationHub.class);
        ctx.refresh();
        return ctx;
    }

    @Test
    void literalCollectionsHoldValuesAndBeanReferences() {
        try (var ctx = new AnnotationConfigApplicationContext(LiteralCollectionsConfig.class)) {
            ServerSettings s = ctx.getBean(ServerSettings.class);
            assertEquals("support@example.org", s.getAdminEmails().getProperty("support"));
            assertSame(ctx.getBean("myDataSource"), s.getSomeList().get(1));
            assertSame(ctx.getBean("myDataSource"), s.getSomeMap().get("a ref"));
            assertEquals(List.of("an entry", "a ref"), List.copyOf(s.getSomeMap().keySet()));
        }
    }

    @Test
    void listAndArrayAreSortedByOrder() {
        try (var ctx = notifierContext()) {
            NotificationHub hub = ctx.getBean(NotificationHub.class);
            assertEquals(List.of("slack", "sms", "email", "push"), channels(hub.list));
            assertEquals(List.of("slack", "sms", "email", "push"), channels(Arrays.asList(hub.array)));
        }
    }

    @Test
    void setAndMapKeepRegistrationOrder() {
        try (var ctx = notifierContext()) {
            NotificationHub hub = ctx.getBean(NotificationHub.class);
            assertEquals(List.of("email", "sms", "push", "slack"), channels(hub.set));
            assertEquals(List.of("emailNotifier", "smsNotifier", "pushNotifier", "slackNotifier"),
                    List.copyOf(hub.map.keySet()));
        }
    }

    @Test
    void objectProviderStreamIsUnorderedButOrderedStreamIsSorted() {
        try (var ctx = notifierContext()) {
            NotificationHub hub = ctx.getBean(NotificationHub.class);
            assertEquals(List.of("email", "sms", "push", "slack"), channels(hub.provider.stream().toList()));
            assertEquals(List.of("slack", "sms", "email", "push"), channels(hub.provider.orderedStream().toList()));
        }
    }

    @Test
    void injectedListIsANewCollectionEveryTime() {
        try (var ctx = notifierContext()) {
            ctx.registerBean("hub2", NotificationHub.class);
            NotificationHub a = ctx.getBean("hub", NotificationHub.class);
            NotificationHub b = ctx.getBean("hub2", NotificationHub.class);
            assertTrue(a.list != b.list, "each injection point gets its own list");
            assertSame(a.list.get(0), b.list.get(0), "but the elements are the same singletons");
        }
    }

    @Test
    void constructorGetsEmptyListWhenNoBeansMatch() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("ctorPlugins", CtorPlugins.class);
            ctx.refresh();
            assertEquals(List.of(), ctx.getBean(CtorPlugins.class).plugins);
        }
    }

    @Test
    void optionalInjectionPointsStayNullOrEmpty() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.registerBean("optionalFieldPlugins", OptionalFieldPlugins.class);
            ctx.refresh();
            OptionalFieldPlugins o = ctx.getBean(OptionalFieldPlugins.class);
            assertNull(o.notRequired);
            assertEquals(List.of(), o.provider.stream().toList());
        }
    }

    @Test
    void requiredFieldFailsWhenNoBeansMatch() {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.registerBean("fieldPlugins", FieldPlugins.class);
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        assertInstanceOf(NoSuchBeanDefinitionException.class, NestedExceptionUtils.getMostSpecificCause(e));
    }

    @Test
    void elementBeansWinOverACollectionBean() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(ColorsConfig.class);
            ctx.registerBean("palette", Palette.class);
            ctx.refresh();
            Palette p = ctx.getBean(Palette.class);
            assertEquals(List.of("collection-demo"), p.byType);
            assertEquals(List.of("red", "green", "blue"), p.byQualifier);
        }
    }

    @Test
    void fieldNameMatchingTheCollectionBeanNameWins() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(ColorsConfig.class);
            ctx.registerBean("namedFieldPalette", NamedFieldPalette.class);
            ctx.refresh();
            assertEquals(List.of("red", "green", "blue"), ctx.getBean(NamedFieldPalette.class).colors);
        }
    }

    @Test
    void collectionBeanIsUsedWhenNoElementBeansExist() {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            ctx.register(OnlyColorsConfig.class);   // a List<String> bean, but no String beans
            ctx.registerBean("ctor", ColorsOnly.class);
            ctx.refresh();
            assertEquals(List.of("red", "green", "blue"), ctx.getBean(ColorsOnly.class).colors);
        }
    }

    @Configuration
    static class OnlyColorsConfig {
        @Bean
        List<String> colors() { return List.of("red", "green", "blue"); }
    }

    static class ColorsOnly {
        final List<String> colors;
        ColorsOnly(List<String> colors) { this.colors = colors; }
    }

    private static AnnotationConfigApplicationContext portsContext(boolean withConversionService) {
        var ctx = new AnnotationConfigApplicationContext();
        ctx.getEnvironment().getPropertySources()
                .addFirst(new MapPropertySource("demo", Map.of("server.ports", "8080,8081")));
        if (withConversionService) {
            ctx.getBeanFactory().registerSingleton("conversionService", new DefaultConversionService());
        }
        ctx.registerBean("portsHolder", PortsHolder.class);
        return ctx;
    }

    @Test
    void commaSeparatedStringNeedsAConversionService() {
        var ctx = portsContext(false);
        var e = assertThrowsExactly(UnsatisfiedDependencyException.class, ctx::refresh);
        assertInstanceOf(NumberFormatException.class, NestedExceptionUtils.getMostSpecificCause(e));
    }

    @Test
    void conversionServiceSplitsAndConvertsElements() {
        try (var ctx = portsContext(true)) {
            ctx.refresh();
            assertEquals(List.of(8080, 8081), ctx.getBean(PortsHolder.class).ports);
        }
    }
}
