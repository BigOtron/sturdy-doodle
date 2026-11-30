package dev.shermuhammad.ioc.beans;

/** The GoF singleton: one instance per class per ClassLoader, enforced by the class itself. */
public final class JvmSingleton {

    public static final JvmSingleton INSTANCE = new JvmSingleton();

    private JvmSingleton() {
    }
}
