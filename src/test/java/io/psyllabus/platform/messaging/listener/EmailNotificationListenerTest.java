package io.psyllabus.platform.messaging.listener;

import io.psyllabus.platform.auth.enums.UserType;
import io.psyllabus.platform.common.exception.MessagingException;
import io.psyllabus.platform.messaging.dto.EmailMessage;
import io.psyllabus.platform.messaging.entities.ProcessedMessage;
import io.psyllabus.platform.messaging.enums.EmailTemplateType;
import io.psyllabus.platform.messaging.repository.ProcessedMessageRepository;
import io.psyllabus.platform.messaging.service.EmailRenderException;
import io.psyllabus.platform.messaging.service.EmailService;
import io.psyllabus.platform.messaging.service.MailRoute;
import io.psyllabus.platform.messaging.service.MailSenderResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.mail.javamail.JavaMailSender;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailNotificationListenerTest {

    private EmailService emailService;
    private ProcessedMessageRepository processedRepo;
    private MailSenderResolver resolver;
    private EmailNotificationListener listener;

    private final EmailMessage message = new EmailMessage(
            "key-1", UUID.randomUUID(), "a@b.co", "A", UserType.STAFF,
            EmailTemplateType.ACCOUNT_WELCOME, Map.of());
    private final MailRoute route = new MailRoute(mock(JavaMailSender.class), "noreply@x", "X", null, false);

    @BeforeEach
    void setUp() {
        emailService = mock(EmailService.class);
        processedRepo = mock(ProcessedMessageRepository.class);
        resolver = mock(MailSenderResolver.class);
        listener = new EmailNotificationListener(emailService, processedRepo, resolver);
        when(processedRepo.existsById("key-1")).thenReturn(false);
        when(resolver.resolve(message)).thenReturn(Optional.of(route));
    }

    @Test
    void smtpFailure_propagatesForBrokerRetry_andIsNotMarkedProcessed() {
        doThrow(new MessagingException("SMTP timeout")).when(emailService).send(message, route);

        assertThatThrownBy(() -> listener.onEmailNotification(message)).isInstanceOf(MessagingException.class);
        verify(processedRepo, never()).save(any());
    }

    @Test
    void renderFailure_isRejectedWithoutRequeue() {
        doThrow(new EmailRenderException("bad template", new RuntimeException())).when(emailService).send(message, route);

        assertThatThrownBy(() -> listener.onEmailNotification(message))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verify(processedRepo, never()).save(any());
    }

    @Test
    void success_isMarkedProcessedAfterDelivery() {
        listener.onEmailNotification(message);

        var order = inOrder(emailService, processedRepo);
        order.verify(emailService).send(message, route);
        order.verify(processedRepo).save(any(ProcessedMessage.class));
    }

    @Test
    void noRoute_skipsWithoutSendingOrRecording() {
        when(resolver.resolve(message)).thenReturn(Optional.empty());

        listener.onEmailNotification(message);

        verifyNoInteractions(emailService);
        verify(processedRepo, never()).save(any());
    }

    @Test
    void duplicate_isSkipped() {
        when(processedRepo.existsById("key-1")).thenReturn(true);

        listener.onEmailNotification(message);

        verifyNoInteractions(emailService);
    }
}
