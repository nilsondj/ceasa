package br.com.fastshop.gan.cadastros.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CpfCnpjUtilTest {

    @Test
    void cpfComDigitoVerificadorCorretoDeveSerValido() {
        assertThat(CpfCnpjUtil.isValidCpf("11144477735")).isTrue();
    }

    @Test
    void cpfComDigitoVerificadorErradoDeveSerInvalido() {
        assertThat(CpfCnpjUtil.isValidCpf("11144477736")).isFalse();
    }

    @Test
    void cpfComTodosDigitosIguaisDeveSerInvalido() {
        assertThat(CpfCnpjUtil.isValidCpf("11111111111")).isFalse();
    }

    @Test
    void cnpjComDigitoVerificadorCorretoDeveSerValido() {
        assertThat(CpfCnpjUtil.isValidCnpj("11222333000181")).isTrue();
    }

    @Test
    void cnpjComDigitoVerificadorErradoDeveSerInvalido() {
        assertThat(CpfCnpjUtil.isValidCnpj("11222333000182")).isFalse();
    }

    @Test
    void isValidDetectaAutomaticamenteCpfOuCnpjPeloTamanho() {
        assertThat(CpfCnpjUtil.isValid("111.444.777-35")).isTrue();
        assertThat(CpfCnpjUtil.isValid("11.222.333/0001-81")).isTrue();
    }

    @Test
    void tamanhoDiferenteDeCpfOuCnpjDeveSerInvalido() {
        assertThat(CpfCnpjUtil.isValid("123")).isFalse();
    }
}
