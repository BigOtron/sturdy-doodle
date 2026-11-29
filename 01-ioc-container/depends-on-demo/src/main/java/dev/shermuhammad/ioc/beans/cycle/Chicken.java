package dev.shermuhammad.ioc.beans.cycle;

import org.springframework.context.annotation.DependsOn;

@DependsOn("egg")
public class Chicken {
}
