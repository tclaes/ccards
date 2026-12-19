package com.ccards.api.mail;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import com.ccards.api.service.PasswordResetTokenIssued;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Sends the password reset e-mail once the transaction that issued the token has committed, on another
 * thread: the request must not take longer for a registered address than for an unknown one. A failed
 * send is logged and not retried: the user can ask for a new link.
 */
@ConditionalOnProperty("spring.datasource.url") // tokens only exist with a database
@Component
public class PasswordResetMailer {

	static final String SUBJECT = "Reset your ccards password";

	private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);

	private final JavaMailSender mailSender;

	private final ITemplateEngine templates;

	private final String from;

	private final URI webBaseUrl;

	PasswordResetMailer(JavaMailSender mailSender, ITemplateEngine templates,
			@Value("${ccards.mail.from}") String from, @Value("${ccards.web-base-url}") URI webBaseUrl) {
		this.mailSender = mailSender;
		this.templates = templates;
		this.from = from;
		this.webBaseUrl = webBaseUrl;
	}

	@Async
	@TransactionalEventListener
	public void send(PasswordResetTokenIssued event) {
		try {
			mailSender.send(message(event));
		}
		catch (MailException | MessagingException e) {
			// Never log the event's token: it would turn the log into a way to reset passwords.
			log.warn("Could not send the password reset e-mail", e);
		}
	}

	private MimeMessage message(PasswordResetTokenIssued event) throws MessagingException {
		Context context = new Context();
		context.setVariable("link", link(event.token()));
		MimeMessage message = mailSender.createMimeMessage();
		MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
		helper.setFrom(from);
		helper.setTo(event.email());
		helper.setSubject(SUBJECT);
		helper.setText(templates.process("mail/reset-password", context), true);
		return message;
	}

	private String link(String token) {
		return UriComponentsBuilder.fromUri(webBaseUrl).path("/reset-password").queryParam("token", token)
			.build().toUriString();
	}

}
