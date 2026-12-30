package com.example.pageapp.mailing;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.StaticMessageSource;

/** A site that keeps the texts of its mails apart from the others, in a message source of their own. */
@SpringBootApplication
public class MailingApp {

    @Bean
    MessageSource mailMessages() {
        return new StaticMessageSource();
    }
}
