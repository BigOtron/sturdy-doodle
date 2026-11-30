package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.web.SessionScopeApplication;
import org.apache.catalina.Context;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.tomcat.TomcatWebServer;
import org.springframework.boot.web.server.servlet.Session;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Tomcat counts session timeouts in whole minutes, so Boot rounds server.servlet.session.timeout down (minimum 1). */
@SpringBootTest(classes = SessionScopeApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.servlet.session.timeout=90s")
class SessionTimeoutTest {

    @Autowired
    ServletWebServerApplicationContext ctx;

    @Test
    void theDefaultIsThirtyMinutes() {
        assertEquals(Duration.ofMinutes(30), new Session().getTimeout());
    }

    @Test
    void ninetySecondsBecomesOneMinuteInTomcat() {
        Context context = (Context) ((TomcatWebServer) ctx.getWebServer()).getTomcat().getHost().findChildren()[0];
        assertEquals(1, context.getSessionTimeout());
    }
}
