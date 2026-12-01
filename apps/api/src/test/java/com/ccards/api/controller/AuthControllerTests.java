package com.ccards.api.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MockMvcTester.MockMvcRequestBuilder;

import com.ccards.api.error.GlobalExceptionHandler;
import com.ccards.api.repository.User;
import com.ccards.api.repository.UserRole;
import com.ccards.api.repository.UserStatus;
import com.ccards.api.security.SecurityConfig;
import com.ccards.api.service.EmailAlreadyRegisteredException;
import com.ccards.api.service.UserService;

@WebMvcTest(controllers = AuthController.class, properties = "spring.datasource.url=jdbc:unused")
@Import({ GlobalExceptionHandler.class, UserMapperImpl.class, SecurityConfig.class })
class AuthControllerTests {

	private static final UUID ID = UUID.randomUUID();

	@Autowired
	private MockMvcTester mvc;

	@MockitoBean
	private UserService service;

	private MockMvcRequestBuilder register(String body) {
		return mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body);
	}

	@Test
	void registrationReturns201WithOnlyIdAndEmail() {
		User user = new User("tom@example.com", "$2a$secret-hash", UserStatus.PENDING_VERIFICATION,
				Set.of(UserRole.USER));
		ReflectionTestUtils.setField(user, "id", ID);
		given(service.register(any())).willReturn(user);

		var response = assertThat(register("""
				{"email":"tom@example.com","password":"correct horse 42"}"""));

		response.hasStatus(201).bodyJson().convertTo(Map.class)
			.satisfies(body -> assertThat(body).containsOnlyKeys("id", "email")
				.containsEntry("id", ID.toString())
				.containsEntry("email", "tom@example.com"));
	}

	@Test
	void emptyBodyListsBothFields() {
		assertThat(register("{}"))
			.hasStatus(400)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().contains("email", "password");
	}

	@Test
	void tooShortPasswordIsRejected() {
		assertThat(register("""
				{"email":"tom@example.com","password":"short1"}"""))
			.hasStatus(400)
			.bodyJson()
			.extractingPath("$.errors[*].field").asArray().containsExactly("password");
	}

	@Test
	void duplicateEmailIs409Problem() {
		given(service.register(any())).willThrow(new EmailAlreadyRegisteredException());

		assertThat(register("""
				{"email":"tom@example.com","password":"correct horse 42"}"""))
			.hasStatus(409)
			.hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
			.bodyJson()
			.extractingPath("$.status").isEqualTo(409);
	}

}
