package dev.shermuhammad.ioc.web;

import dev.shermuhammad.ioc.web.beans.AppPreferences;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * A plain servlet that knows nothing about Spring: no injection, no ApplicationContext lookup.
 * It reads the application-scoped target straight out of the ServletContext.
 */
public class LegacyServlet extends HttpServlet {

    static final String ATTRIBUTE = "scopedTarget.appPreferences";

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Object value = getServletContext().getAttribute(ATTRIBUTE);
        String text = value instanceof AppPreferences prefs
                ? "servletContext.getAttribute(\"" + ATTRIBUTE + "\") = " + prefs.describe()
                : "servletContext.getAttribute(\"" + ATTRIBUTE + "\") = " + value;
        resp.setContentType("text/plain");
        resp.getWriter().print(text);
    }
}
