package com.ccards.api.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import com.ccards.api.service.PasswordResetTokenIssued;

import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

@ExtendWith(OutputCaptureExtension.class)
class PasswordResetMailerTests {

	private static final String TOKEN = "abc_DEF-123";

	private final JavaMailSender mailSender = mock(JavaMailSender.class);

	private PasswordResetMailer mailer;

	@BeforeEach
	void setUp() {
		when(mailSender.createMimeMessage()).thenAnswer(call -> new MimeMessage((Session) null));
		ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
		resolver.setPrefix("templates/");
		resolver.setSuffix(".html");
		SpringTemplateEngine templates = new SpringTemplateEngine();
		templates.setTemplateResolver(resolver);
		mailer = new PasswordResetMailer(mailSender, templates, "no-reply@ccards.local",
				URI.create("http://localhost:4200"));
	}

	private MimeMessage sent() {
		ArgumentCaptor<MimeMessage> message = ArgumentCaptor.forClass(MimeMessage.class);
		verify(mailSender).send(message.capture());
		return message.getValue();
	}

	@Test
	void sendsAnHtmlMailWithTheResetLink() throws Exception {
		mailer.send(new PasswordResetTokenIssued("tom@example.com", TOKEN));

		MimeMessage message = sent();
		message.saveChanges(); // computes the Content-Type header, as sending does
		assertThat(message.getAllRecipients()).containsExactly(new InternetAddress("tom@example.com"));
		assertThat(message.getFrom()).containsExactly(new InternetAddress("no-reply@ccards.local"));
		assertThat(message.getSubject()).isEqualTo(PasswordResetMailer.SUBJECT);
		assertThat(message.getContentType()).startsWith("text/html");
		assertThat((String) message.getContent())
			.contains("href=\"http://localhost:4200/reset-password?token=" + TOKEN + "\"");
	}

	@Test
	void aFailedSendIsLoggedWithoutTheTokenAndNotThrown(CapturedOutput output) {
		doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(MimeMessage.class));

		assertThatNoException().isThrownBy(() -> mailer.send(new PasswordResetTokenIssued("tom@example.com", TOKEN)));

		assertThat(output).contains("Could not send the password reset e-mail").doesNotContain(TOKEN);
	}

}
