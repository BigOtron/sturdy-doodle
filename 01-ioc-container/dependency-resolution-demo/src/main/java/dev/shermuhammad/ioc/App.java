package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.Greeter;
import dev.shermuhammad.ioc.beans.OrderRepo;
import dev.shermuhammad.ioc.beans.OrderService;
import dev.shermuhammad.ioc.beans.Report;
import dev.shermuhammad.ioc.beans.Ticket;
import dev.shermuhammad.ioc.bfpp.RecipeEditor;
import dev.shermuhammad.ioc.bpp.LateEditor;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

public class App {
    public static void main(String[] args) {
        try (var ctx = new AnnotationConfigApplicationContext()) {
            // Recipes only. Note the order: orderService is registered BEFORE orderRepo.
            ctx.registerBean("orderService", OrderService.class);
            ctx.registerBean("orderRepo", OrderRepo.class);
            ctx.registerBean("report", Report.class);
            ctx.registerBean("ticket", Ticket.class);
            ctx.registerBeanDefinition("greeter", BeanDefinitionBuilder
                    .genericBeanDefinition(Greeter.class)
                    .addConstructorArgValue("hello")   // a value
                    .addConstructorArgValue("3")       // a String, the constructor wants int
                    .getBeanDefinition());
            ctx.registerBean(RecipeEditor.class);
            ctx.registerBean(LateEditor.class);

            System.out.println("== 1. refresh(): recipes first, then objects ==");
            ctx.refresh();
            System.out.println("refresh() done");

            System.out.println();
            System.out.println("== 2. What each bean received ==");
            var service = ctx.getBean(OrderService.class);
            System.out.println("repo is the orderRepo bean? " + (service.getRepo() == ctx.getBean(OrderRepo.class)));
            System.out.println("max    (from \"${orders.max:100}\") = " + service.getMax());
            System.out.println("audit  (from \"true\")             = " + service.isAudit());
            System.out.println("region (from \"${orders.region}\") = " + service.getRegion());
            var greeter = ctx.getBean(Greeter.class);
            System.out.println("greeter times (from \"3\")         = " + greeter.getTimes());
            System.out.println("greeter.greet()                  = " + greeter.greet());

            System.out.println();
            System.out.println("== 3. @Lazy and prototype: created on getBean ==");
            System.out.println("getBean(Report) ...");
            ctx.getBean(Report.class);
            System.out.println("getBean(Ticket) twice ...");
            int first = ctx.getBean(Ticket.class).getNumber();
            int second = ctx.getBean(Ticket.class).getNumber();
            System.out.println("ticket numbers = " + first + ", " + second);
        }
    }
}
