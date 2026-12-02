package com.ccards.api.security;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

import org.springframework.core.io.ResourceLoader;
import org.springframework.security.converter.RsaKeyConverters;

/** The key pair that signs (private) and verifies (public) access tokens. */
record RsaKeys(RSAPublicKey publicKey, RSAPrivateKey privateKey) {

	/**
	 * Loads both keys from PEM resources (an X.509 public key and a PKCS#8 private key), or generates a pair
	 * when neither location is set. Setting only one is a mistake worth failing for.
	 */
	static RsaKeys load(String publicKeyLocation, String privateKeyLocation, ResourceLoader resources) {
		boolean hasPublic = !publicKeyLocation.isBlank();
		boolean hasPrivate = !privateKeyLocation.isBlank();
		if (hasPublic != hasPrivate) {
			throw new IllegalStateException(
					"Set both ccards.jwt.public-key and ccards.jwt.private-key, or neither to generate a key pair");
		}
		if (!hasPublic) {
			return generate();
		}
		return new RsaKeys(RsaKeyConverters.x509().convert(open(publicKeyLocation, resources)),
				RsaKeyConverters.pkcs8().convert(open(privateKeyLocation, resources)));
	}

	static RsaKeys generate() {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			KeyPair pair = generator.generateKeyPair();
			return new RsaKeys((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate());
		}
		catch (NoSuchAlgorithmException e) {
			// Every Java platform must support RSA, so this cannot happen.
			throw new IllegalStateException(e);
		}
	}

	private static InputStream open(String location, ResourceLoader resources) {
		try {
			return resources.getResource(location).getInputStream();
		}
		catch (IOException e) {
			throw new UncheckedIOException("Cannot read the JWT key at " + location, e);
		}
	}

	/** A record prints its fields; the private key must never end up in a log line. */
	@Override
	public String toString() {
		return "RsaKeys[publicKey=" + publicKey + ", privateKey=*]";
	}

}
