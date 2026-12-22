package com.ccards.api.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.yaml.snakeyaml.Yaml;

/**
 * The API lets requests without a token through for exactly the operations that the contract marks with
 * {@code security: []}. Runs in the default profile, where the auth endpoints have no controller: a public
 * operation then gives some other error, but never the 401 that would come from the security chain.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ContractSecurityTests {

	private static final Set<String> METHODS = Set.of("get", "put", "post", "delete", "patch");

	@Autowired
	private MockMvcTester mvc;

	@SuppressWarnings("unchecked")
	private static Map<String, Object> contract() throws Exception {
		try (Reader reader = Files.newBufferedReader(Path.of(System.getProperty("contract.file")))) {
			return new Yaml().load(reader);
		}
	}

	@Test
	void theContractRequiresATokenByDefault() throws Exception {
		assertThat(contract().get("security")).isEqualTo(List.of(Map.of("bearerAuth", List.of())));
	}

	@TestFactory
	@SuppressWarnings("unchecked")
	List<DynamicTest> everyOperationIsAsOpenAsTheContractSays() throws Exception {
		List<DynamicTest> tests = new ArrayList<>();
		var paths = (Map<String, Map<String, Object>>) contract().get("paths");
		paths.forEach((path, item) -> item.forEach((method, operation) -> {
			if (METHODS.contains(method)) {
				boolean isPublic = List.of().equals(((Map<String, Object>) operation).get("security"));
				tests.add(DynamicTest.dynamicTest(method + " " + path, () -> check(method, path, isPublic)));
			}
		}));
		assertThat(tests).isNotEmpty();
		return tests;
	}

	private void check(String method, String path, boolean isPublic) {
		var result = mvc.method(HttpMethod.valueOf(method.toUpperCase()))
			.uri(path.replace("{id}", UUID.randomUUID().toString()))
			.exchange();

		assertThat(result.getResponse().getStatus() != 401).isEqualTo(isPublic);
	}

}
