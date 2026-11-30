package dev.shermuhammad.ioc.support;

/** Short, printable descriptions of exception chains. */
public final class Failures {

    private Failures() {
    }

    /** "SimpleName: first sentence of the message" (cut after the first ';' or '?'). */
    public static String brief(Throwable ex) {
        String msg = String.valueOf(ex.getMessage());
        int cut = indexOfFirst(msg, ";", "?");
        if (cut > 0) {
            msg = msg.substring(0, msg.charAt(cut) == '?' ? cut + 1 : cut);
        }
        return ex.getClass().getSimpleName() + ": " + msg;
    }

    public static Throwable root(Throwable ex) {
        Throwable t = ex;
        while (t.getCause() != null && t.getCause() != t) {
            t = t.getCause();
        }
        return t;
    }

    /** The first throwable in the cause chain of the given type, or null. */
    public static <T extends Throwable> T find(Throwable ex, Class<T> type) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (type.isInstance(t)) {
                return type.cast(t);
            }
        }
        return null;
    }

    private static int indexOfFirst(String s, String... needles) {
        int best = -1;
        for (String n : needles) {
            int i = s.indexOf(n);
            if (i >= 0 && (best < 0 || i < best)) {
                best = i;
            }
        }
        return best;
    }
}
