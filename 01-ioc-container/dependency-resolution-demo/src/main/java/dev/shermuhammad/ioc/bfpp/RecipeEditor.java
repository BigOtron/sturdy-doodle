package dev.shermuhammad.ioc.bfpp;

import java.util.List;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;

// Runs after every BeanDefinition is loaded and before any of our beans exist.
// It edits the recipe: Greeter's first constructor argument.
public class RecipeEditor implements BeanFactoryPostProcessor {

    private static final List<String> OUR_BEANS = List.of("orderService", "orderRepo", "greeter", "report", "ticket");

    @Override
    public void postProcessBeanFactory(ConfigurableListableBeanFactory bf) {
        System.out.println("  BFPP: definitions loaded    = " + OUR_BEANS.stream().filter(bf::containsBeanDefinition).toList());
        System.out.println("  BFPP: of those, objects     = " + OUR_BEANS.stream().filter(bf::containsSingleton).toList());

        var args = bf.getBeanDefinition("greeter").getConstructorArgumentValues();
        var before = args.getIndexedArgumentValue(0, null).getValue();
        args.addIndexedArgumentValue(0, "hi");
        System.out.println("  BFPP: greeter arg 0         = \"" + before + "\" -> \"hi\"");
    }
}
