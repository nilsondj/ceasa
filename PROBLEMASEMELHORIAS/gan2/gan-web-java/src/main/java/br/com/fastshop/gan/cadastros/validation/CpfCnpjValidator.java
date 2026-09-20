package br.com.fastshop.gan.cadastros.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CpfCnpjValidator implements ConstraintValidator<CpfCnpj, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // Deixa @NotBlank cuidar de valor ausente; aqui só validamos formato quando presente.
        if (value == null || value.isBlank()) {
            return true;
        }
        return CpfCnpjUtil.isValid(value);
    }
}
