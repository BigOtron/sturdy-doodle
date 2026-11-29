package dev.shermuhammad.ioc.beans.convert;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;

public class PortsHolder {
    public final List<Integer> ports;

    public PortsHolder(@Value("${server.ports}") List<Integer> ports) {
        this.ports = ports;
    }
}
