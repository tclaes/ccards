package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willAnswer;

import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.mail.javamail.JavaMailSender;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

/**
 * Collects what a mocked {@link JavaMailSender} sends, per address and kind of link. Mails are sent on another
 * thread, so tests wait for theirs here and are not confused by a late one of another test.
 */
final class MailInbox {

	static final String VERIFY = "verify-email";

	static final String RESET = "reset-password";

	private static final Pattern LINK = Pattern
		.compile("(" + VERIFY + "|" + RESET + ")\\?token=([A-Za-z0-9_-]+)");

	private final Map<String, BlockingQueue<String>> tokens = new ConcurrentHashMap<>();

	MailInbox(JavaMailSender mailSender) {
		given(mailSender.createMimeMessage()).willAnswer(call -> new MimeMessage((Session) null));
		willAnswer(call -> {
			receive(call.getArgument(0));
			return null;
		}).given(mailSender).send(any(MimeMessage.class));
	}

	private void receive(MimeMessage message) throws Exception {
		Matcher link = LINK.matcher((String) message.getContent());
		assertThat(link.find()).isTrue();
		mails(message.getAllRecipients()[0].toString(), link.group(1)).add(link.group(2));
	}

	private BlockingQueue<String> mails(String email, String page) {
		return tokens.computeIfAbsent(email + " " + page, key -> new LinkedBlockingQueue<>());
	}

	/** Takes the token from the oldest unread mail to this address that links to this page. */
	String awaitToken(String email, String page) throws InterruptedException {
		String token = mails(email, page).poll(5, TimeUnit.SECONDS);
		assertThat(token).as("mail with a %s link to %s", page, email).isNotNull();
		return token;
	}

	void assertNoMail(String email, String page) throws InterruptedException {
		assertThat(mails(email, page).poll(500, TimeUnit.MILLISECONDS)).isNull();
	}

}
