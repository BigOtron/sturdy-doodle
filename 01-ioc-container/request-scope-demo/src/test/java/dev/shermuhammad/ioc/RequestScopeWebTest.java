package dev.shermuhammad.ioc;

import com.jayway.jsonpath.JsonPath;
import dev.shermuhammad.ioc.support.Events;
import dev.shermuhammad.ioc.web.RequestScopeApplication;
import dev.shermuhammad.ioc.web.beans.GreetingService;
import dev.shermuhammad.ioc.web.beans.LoginAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.scope.ScopedProxyFactoryBean;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Scope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.filter.RequestContextFilter;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = RequestScopeApplication.class)
@AutoConfigureMockMvc
class RequestScopeWebTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ConfigurableApplicationContext ctx;

    @Autowired
    LoginAction loginAction;          // the scoped proxy, like in any singleton

    @Autowired
    GreetingService greetingService;

    @BeforeEach
    void clearEvents() {
        Events.clear();
    }

    private String login(String user) throws Exception {
        return mvc.perform(get("/login").param("user", user))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // ---- one instance per request -----------------------------------------------------------

    @Test
    void controllerAndServiceShareOneInstancePerRequest() throws Exception {
        String first = login("alice");
        String second = login("bob");

        assertEquals(JsonPath.read(first, "$.controllerSees"), (String) JsonPath.read(first, "$.serviceSees"));
        assertTrue(JsonPath.<String>read(first, "$.serviceSees").endsWith("user=alice"),
                "the service sees what the controller set through the proxy");
        assertEquals(JsonPath.read(second, "$.controllerSees"), (String) JsonPath.read(second, "$.serviceSees"));
        assertNotEquals(label(first), label(second), "a new request gets a new LoginAction");
    }

    @Test
    void preDestroyRunsWhenTheRequestCompletes() throws Exception {
        String body = login("alice");
        List<String> events = Events.drain();

        assertEquals(3, events.size(), events.toString());
        assertTrue(events.get(0).startsWith("new " + label(body)));
        assertTrue(events.get(1).startsWith("@PostConstruct " + label(body)));
        assertTrue(events.get(2).startsWith("@PreDestroy " + label(body) + " user=alice"));
    }

    // ---- where the instance lives -------------------------------------------------------------

    @Test
    void theTargetIsStoredAsARequestAttributeUnderTheScopedTargetName() throws Exception {
        MvcResult result = mvc.perform(get("/login").param("user", "alice")).andReturn();
        Object stored = result.getRequest().getAttribute("scopedTarget.loginAction");

        LoginAction target = assertInstanceOf(LoginAction.class, stored);
        assertFalse(AopUtils.isAopProxy(target), "the attribute holds the raw target, not the proxy");
        assertEquals("alice", target.getUser());
        assertEquals(label(result.getResponse().getContentAsString()), target.label());
    }

    @Test
    void requestScopeIsShorthandForScopeRequestWithATargetClassProxy() {
        Scope scope = AnnotatedElementUtils.findMergedAnnotation(LoginAction.class, Scope.class);

        assertNotNull(scope);
        assertEquals("request", scope.scopeName());
        assertEquals(ScopedProxyMode.TARGET_CLASS, scope.proxyMode());
    }

    @Test
    void twoBeanDefinitionsASingletonProxyAndARequestScopedTarget() {
        BeanDefinition proxyDef = ctx.getBeanFactory().getBeanDefinition("loginAction");
        BeanDefinition targetDef = ctx.getBeanFactory().getBeanDefinition("scopedTarget.loginAction");

        assertTrue(proxyDef.isSingleton());
        assertEquals(ScopedProxyFactoryBean.class.getName(), proxyDef.getBeanClassName());
        assertEquals("request", targetDef.getScope());
        assertFalse(targetDef.isAutowireCandidate(), "otherwise injecting LoginAction would be ambiguous");
        assertTrue(AopUtils.isCglibProxy(loginAction));
        assertSame(loginAction, ctx.getBean("loginAction"));
    }

    @Test
    void bootRegistersARequestContextFilter() {
        assertEquals(1, ctx.getBeanNamesForType(RequestContextFilter.class).length);
    }

    // ---- pitfalls --------------------------------------------------------------------------------

    @Test
    void anotherThreadHasNoBoundRequest() throws Exception {
        mvc.perform(get("/login/async").param("user", "carol"))
                .andExpect(jsonPath("$.onRequestThread").value("carol"))
                .andExpect(jsonPath("$.onPoolThread").value(
                        "ScopeNotActiveException: Error creating bean with name 'scopedTarget.loginAction': "
                                + "Scope 'request' is not active for the current thread"))
                .andExpect(jsonPath("$.rootCause").value(org.hamcrest.Matchers.startsWith(
                        "IllegalStateException: No thread-bound request found")));
    }

    @Test
    void aFinalMethodIsNotRoutedThroughTheProxy() throws Exception {
        mvc.perform(get("/login").param("user", "alice"))
                .andExpect(jsonPath("$.injectedClass").value(org.hamcrest.Matchers.startsWith("LoginAction$$SpringCGLIB$$")))
                .andExpect(jsonPath("$.finalMethodViaProxy").value("null"));
    }

    /**
     * Trap: in a MOCK-environment @SpringBootTest, ServletTestExecutionListener binds a
     * MockHttpServletRequest to the test thread, so request-scoped beans "work" outside MockMvc,
     * and that one instance lives for the whole test method.
     */
    @Test
    void theTestThreadItselfHasAMockRequestBound() throws Exception {
        assertInstanceOf(ServletRequestAttributes.class, RequestContextHolder.getRequestAttributes());

        loginAction.setUser("test-thread");
        String outside = loginAction.label();
        assertEquals(outside + " user=test-thread", greetingService.whoIsLoggedIn());

        String inside = label(login("alice"));             // MockMvc binds its own request ...
        assertNotEquals(outside, inside);
        assertEquals(outside, loginAction.label());          // ... and restores the test's afterwards
        assertEquals("test-thread", loginAction.getUser());
    }

    private static String label(String json) {
        String sees = JsonPath.read(json, "$.controllerSees");
        return sees.substring(0, sees.indexOf(' '));
    }
}
