package dev.shermuhammad.ioc;

import dev.shermuhammad.ioc.beans.garage.Car;
import dev.shermuhammad.ioc.beans.garage.Engine;
import dev.shermuhammad.ioc.beans.garage.Radio;
import dev.shermuhammad.ioc.beans.garage.Speaker;
import dev.shermuhammad.ioc.beans.garage.Truck;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.beans.factory.support.AbstractBeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionBuilder;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;

/**
 * Bare bean factories for the autowire-mode scenarios. No annotation post-processors are registered,
 * so the only autowiring that can happen is the one the definition's autowire mode asks for.
 */
public final class Garage {
    private Garage() {}

    /** engine (V8), fmRadio, a String bean "model", frontSpeaker, rearSpeaker, and "car" with the given mode. */
    public static DefaultListableBeanFactory withCar(int carAutowireMode) {
        var bf = new DefaultListableBeanFactory();
        bf.registerBeanDefinition("engine", engine("V8"));
        bf.registerBeanDefinition("fmRadio", BeanDefinitionBuilder.genericBeanDefinition(Radio.class).getBeanDefinition());
        bf.registerSingleton("model", "Roadster");
        bf.registerBeanDefinition("frontSpeaker", speaker("front"));
        bf.registerBeanDefinition("rearSpeaker", speaker("rear"));
        bf.registerBeanDefinition("car", BeanDefinitionBuilder.genericBeanDefinition(Car.class)
                .setAutowireMode(carAutowireMode).getBeanDefinition());
        return bf;
    }

    /** Only "truck" (AUTOWIRE_CONSTRUCTOR) plus the given number of engines. */
    public static DefaultListableBeanFactory withTruck(int engines) {
        var bf = new DefaultListableBeanFactory();
        if (engines >= 1) bf.registerBeanDefinition("engine", engine("V8"));
        if (engines >= 2) addTurboEngine(bf);
        bf.registerBeanDefinition("truck", BeanDefinitionBuilder.genericBeanDefinition(Truck.class)
                .setAutowireMode(AutowireCapableBeanFactory.AUTOWIRE_CONSTRUCTOR).getBeanDefinition());
        return bf;
    }

    public static void addTurboEngine(DefaultListableBeanFactory bf) {
        bf.registerBeanDefinition("turboEngine", engine("Turbo"));
    }

    private static AbstractBeanDefinition engine(String name) {
        return BeanDefinitionBuilder.genericBeanDefinition(Engine.class).addConstructorArgValue(name).getBeanDefinition();
    }

    private static AbstractBeanDefinition speaker(String position) {
        return BeanDefinitionBuilder.genericBeanDefinition(Speaker.class).addConstructorArgValue(position).getBeanDefinition();
    }
}
