package dev.shermuhammad.ioc.beans.literal;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

/** The docs' "moreComplexObject": one property of each collection type. */
public class ServerSettings {
    private final Properties adminEmails;
    private final List<Object> someList;
    private final Map<String, Object> someMap;
    private final Set<Object> someSet;

    public ServerSettings(Properties adminEmails, List<Object> someList,
                          Map<String, Object> someMap, Set<Object> someSet) {
        this.adminEmails = adminEmails;
        this.someList = someList;
        this.someMap = someMap;
        this.someSet = someSet;
    }

    public Properties getAdminEmails() { return adminEmails; }
    public List<Object> getSomeList() { return someList; }
    public Map<String, Object> getSomeMap() { return someMap; }
    public Set<Object> getSomeSet() { return someSet; }
}
