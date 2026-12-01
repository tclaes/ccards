package com.ccards.api.service;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** The password rules: 12 characters or more, at most 72 bytes, with a letter and a digit. */
@Documented
@Constraint(validatedBy = PasswordValidator.class)
@Target({ ElementType.FIELD, ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidPassword {

	String message() default "must have at least 12 characters (at most 72 bytes), with a letter and a digit";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
