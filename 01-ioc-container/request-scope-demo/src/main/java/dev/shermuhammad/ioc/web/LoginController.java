package dev.shermuhammad.ioc.web;

import dev.shermuhammad.ioc.support.Failures;
import dev.shermuhammad.ioc.web.beans.GreetingService;
import dev.shermuhammad.ioc.web.beans.LoginAction;
import org.springframework.beans.factory.support.ScopeNotActiveException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.concurrent.CompletableFuture;

@RestController
public class LoginController {

    private final LoginAction loginAction;
    private final GreetingService greetingService;

    public LoginController(LoginAction loginAction, GreetingService greetingService) {
        this.loginAction = loginAction;
        this.greetingService = greetingService;
    }

    public record LoginView(String controllerSees, String serviceSees, String requestAttribute,
                            String injectedClass, String finalMethodViaProxy) {
    }

    @GetMapping("/login")
    LoginView login(@RequestParam("user") String user) {
        loginAction.setUser(user);                         // first call: creates this request's target
        Object stored = RequestContextHolder.currentRequestAttributes()
                .getAttribute("scopedTarget.loginAction", RequestAttributes.SCOPE_REQUEST);
        return new LoginView(
                loginAction.label() + " user=" + loginAction.getUser(),
                greetingService.whoIsLoggedIn(),
                stored == null ? "none" : ((LoginAction) stored).label(),
                loginAction.getClass().getSimpleName(),
                String.valueOf(loginAction.finalGetUser()));
    }

    public record AsyncView(String onRequestThread, String onPoolThread, String rootCause) {
    }

    @GetMapping("/login/async")
    AsyncView async(@RequestParam("user") String user) {
        loginAction.setUser(user);
        return CompletableFuture.supplyAsync(loginAction::getUser)
                .handle((value, ex) -> ex == null
                        ? new AsyncView(user, value, "none")
                        : new AsyncView(user,
                                Failures.brief(Failures.find(ex, ScopeNotActiveException.class)),
                                Failures.brief(Failures.root(ex))))
                .join();
    }
}
