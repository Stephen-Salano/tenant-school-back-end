package io.psyllabus.platform.common.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Description;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.ITemplateResolver;


/**
 * Thymeleaf rendering for email templates under {@code resources/templates/emails/}.
 * Delivery is in {@code SmtpEmailServiceImpl}; routing in {@code MailSenderResolver}.
 */
@Configuration
@Slf4j
public class EmailConfig {

    @Bean
    @Description("Thymeleaf template resolver for email HTML templates")
    public ITemplateResolver emailTemplateResolver() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/emails/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode("HTML");
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        log.info("Email template resolver configured [prefix=templates/emails/, suffix=.html]");
        return resolver;
    }

    @Bean
    @Description("Thymeleaf template engine for email HTML rendering")
    public SpringTemplateEngine emailTemplateEngine() {
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.addTemplateResolver(emailTemplateResolver());
        log.info("Email template engine configured");
        return engine;
    }
}
