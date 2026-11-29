package dev.shermuhammad.ioc.beans.cycle;

import org.springframework.context.annotation.DependsOn;

@DependsOn("chicken")
public class Egg {
}
