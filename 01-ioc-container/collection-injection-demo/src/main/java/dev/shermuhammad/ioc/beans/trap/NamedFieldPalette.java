package dev.shermuhammad.ioc.beans.trap;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

/** Same type as Palette.byType, but the field name matches the bean name "colors". */
public class NamedFieldPalette {
    @Autowired
    public List<String> colors;
}
