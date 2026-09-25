package br.com.fastshop.gan.fiscalentrada.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Valida a resolução de conta contábil por prefixo (atualizabasectb.prg:118-132). */
class ContaContabilReferenciaServiceTest {

    private final ContaContabilReferenciaService service = new ContaContabilReferenciaService();

    @Test
    void nfSaidaENfEntradaUsamAMesmaConta() {
        assertThat(service.resolverConta("NS", false)).contains("11232002");
        assertThat(service.resolverConta("NE", false)).contains("11232002");
    }

    @Test
    void prefixoDeServicoUsaContaPropria() {
        assertThat(service.resolverConta("XX", true)).contains("32001001");
    }

    @Test
    void prefixoNaoReconhecidoEhSilenciosamenteIgnorado() {
        assertThat(service.resolverConta("ZZ", false)).isEqualTo(Optional.empty());
    }
}
