package br.com.fastshop.gan.catalogo.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Valida a exclusão de linha de preço por limites inválidos (revetb.prg:196-203). */
class ValidacaoLimitesPrecoRevetbServiceTest {

    private final ValidacaoLimitesPrecoRevetbService service = new ValidacaoLimitesPrecoRevetbService();

    @Test
    void ambosOsLimitesPositivosNaoExclui() {
        assertThat(service.deveExcluirLinha(new BigDecimal("10"), new BigDecimal("10"))).isFalse();
    }

    @Test
    void limiteGerenciaZeroOuNegativoExclui() {
        assertThat(service.deveExcluirLinha(BigDecimal.ZERO, new BigDecimal("10"))).isTrue();
        assertThat(service.deveExcluirLinha(new BigDecimal("-1"), new BigDecimal("10"))).isTrue();
    }

    @Test
    void limiteVendaZeroOuNegativoExclui() {
        assertThat(service.deveExcluirLinha(new BigDecimal("10"), BigDecimal.ZERO)).isTrue();
        assertThat(service.deveExcluirLinha(new BigDecimal("10"), new BigDecimal("-1"))).isTrue();
    }

    @Test
    void usuarioDeExclusaoEhOLiteralDoLegado() {
        assertThat(service.usuarioExclusao()).isEqualTo("DEL:revetb");
    }
}
