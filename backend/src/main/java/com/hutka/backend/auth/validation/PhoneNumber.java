package com.hutka.backend.auth.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.util.regex.Pattern;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target({FIELD, PARAMETER})
@Retention(RUNTIME)
@Constraint(validatedBy = PhoneNumber.Validator.class)
public @interface PhoneNumber {
    String message() default "Введите корректный номер телефона. Номер с кодом +375 должен содержать 12 цифр";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<PhoneNumber, String> {

        private static final Pattern PHONE = Pattern.compile(" *\\+?[0-9(). -]+");

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            if (value == null) {
                return true;
            }
            if (!PHONE.matcher(value).matches()) {
                return false;
            }
            String digits = value.replaceAll("[^0-9]", "");
            return digits.length() >= 8 && digits.length() <= 15
                    && (!digits.startsWith("375") || digits.length() == 12);
        }
    }
}
