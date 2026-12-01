package vn.motoshop.config;

import java.lang.annotation.*;
import org.junit.jupiter.api.extension.ExtendWith;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(CloudDatabaseExtension.class)
public @interface CloudDatabaseTest {}
