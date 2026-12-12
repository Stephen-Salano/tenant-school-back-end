package io.psyllabus.platform.common.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

@Configuration
@Slf4j
public class SmtpMailConfiguration {

    /** Platform SMTP account, built from the active {@code app.email.provider} only. */
    @Bean
    public JavaMailSender mailSender(EmailProperties props) {
        props.validateActive();
        var smtp = props.getActiveSmtp();
        log.info("Platform JavaMailSender configured [provider={}, host={}, port={}]",
                props.getProvider(), smtp.host(), smtp.port());
        return buildSender(smtp.host(), smtp.port(), smtp.username(), smtp.password());
    }

    /** Builds an SMTP sender with STARTTLS and short timeouts. No connection is opened here. */
    public static JavaMailSender buildSender(String host, int port, String username, String password) {
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(host);
        sender.setPort(port);
        sender.setUsername(username);
        sender.setPassword(password);

        Properties javaProps = new Properties();
        javaProps.put("mail.smtp.auth", "true");
        javaProps.put("mail.smtp.starttls.enable", "true");
        javaProps.put("mail.smtp.starttls.required", "true");
        javaProps.put("mail.smtp.connectiontimeout", "5000");
        javaProps.put("mail.smtp.timeout", "5000");
        javaProps.put("mail.smtp.writetimeout", "5000");
        sender.setJavaMailProperties(javaProps);
        return sender;
    }
}
