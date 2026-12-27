package com.example.pageapp.counted;

import javax.sql.DataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/** A site that counts its database connections, to show which requests need one. */
@SpringBootApplication
public class CountedConnectionsApp {

    /**
     * A {@code BeanPostProcessor} may replace each bean just after Spring made it.
     * Here it puts the counter around the {@code DataSource} Boot configured, so everything in the site goes through
     * it. {@code static}, because Spring needs it before any other bean, this class's instance included.
     */
    @Bean
    static BeanPostProcessor countConnections() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) {
                return bean instanceof DataSource database ? new CountedConnections(database) : bean;
            }
        };
    }
}
