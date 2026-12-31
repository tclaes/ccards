package com.ccards.api.mail;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.util.UriComponentsBuilder;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import com.ccards.api.service.VerificationTokenIssued;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;

/**
 * Sends the verification e-mail once the transaction that issued the token has committed, so a token
 * that was rolled back is never mailed. It does so on another thread: asking for a new link must not take
 * longer for an address that has an account. A failed send is logged and not retried: the user can ask for
 * a new link.
 */
@ConditionalOnProperty("spring.datasource.url") // tokens only exist with a database
@Component
public class VerificationMailer {

	static final String SUBJECT = "Verify your e-mail address for ccards";

	private static final Logger log = LoggerFactory.getLogger(VerificationMailer.class);

	private final JavaMailSender mailSender;

	private final ITemplateEngine templates;

	private final String from;

	private final URI webBaseUrl;

	VerificationMailer(JavaMailSender mailSender, ITemplateEngine templates,
			@Value("${ccards.mail.from}") String from, @Value("${ccards.web-base-url}") URI webBaseUrl) {
		this.mailSender = mailSender;
		this.templates = templates;
		this.from = from;
		this.webBaseUrl = webBaseUrl;
	}

	@Async
	@TransactionalEventListener
	public void send(VerificationTokenIssued event) {
		try {
			mailSender.send(message(event));
		}
		catch (MailException | MessagingException e) {
			// Never log the event's token: it would turn the log into a way to verify accounts.
			log.warn("Could not send the verification e-mail", e);
		}
	}

	private MimeMessage message(VerificationTokenIssued event) throws MessagingException {
		Context context = new Context();
		context.setVariable("link", link(event.token()));
		MimeMessage message = mailSender.createMimeMessage();
		MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
		helper.setFrom(from);
		helper.setTo(event.email());
		helper.setSubject(SUBJECT);
		helper.setText(templates.process("mail/verify-email", context), true);
		return message;
	}

	private String link(String token) {
		return UriComponentsBuilder.fromUri(webBaseUrl).path("/verify-email").queryParam("token", token)
			.build().toUriString();
	}

}
