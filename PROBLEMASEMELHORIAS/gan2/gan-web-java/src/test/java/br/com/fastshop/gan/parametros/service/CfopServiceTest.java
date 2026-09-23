package br.com.fastshop.gan.parametros.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.parametros.domain.ContextoRetornaCfop;
import br.com.fastshop.gan.parametros.domain.ResultadoCfop;
import br.com.fastshop.gan.parametros.domain.SufixoCfop;
import br.com.fastshop.gan.parametros.repository.SufixoCfopRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a determinação de CFOP por tipo de movimento — equivalente a {@code Retorna_CfOP()},
 * incluindo a correção estrutural do bug {@code [C3]} da Fase 2 (R2/devolução de venda ignorando
 * substituição tributária).
 */
class CfopServiceTest {

    private SufixoCfopRepository repository;
    private CfopService service;

    @BeforeEach
    void setUp() {
        repository = mock(SufixoCfopRepository.class);
        service = new CfopService(repository);
    }

    @Test
    void primeiroDigitoSaidaMesmoEstado() {
        when(repository.findByTipoMovimentoAndComSubstituicaoTributaria("VM", false))
                .thenReturn(Optional.of(new SufixoCfop("VM", false, "102")));

        ContextoRetornaCfop ctx = new ContextoRetornaCfop("VM", false, "SP", "SP", false, false, null);

        assertThat(service.determinar(ctx).cfop()).isEqualTo("5102");
    }

    @Test
    void primeiroDigitoSaidaInterestadual() {
        when(repository.findByTipoMovimentoAndComSubstituicaoTributaria("VM", false))
                .thenReturn(Optional.of(new SufixoCfop("VM", false, "102")));

        ContextoRetornaCfop ctx = new ContextoRetornaCfop("VM", false, "SP", "RJ", false, false, null);

        assertThat(service.determinar(ctx).cfop()).isEqualTo("6102");
    }

    @Test
    void primeiroDigitoEntradaMesmoEstado() {
        when(repository.findByTipoMovimentoAndComSubstituicaoTributaria("CM", false))
                .thenReturn(Optional.of(new SufixoCfop("CM", false, "202")));

        ContextoRetornaCfop ctx = new ContextoRetornaCfop("CM", true, "SP", "SP", false, false, null);

        assertThat(service.determinar(ctx).cfop()).isEqualTo("1202");
    }

    @Test
    void movimentoFbaReaproveitaOsTresUltimosDigitosDoCfopDeOrigem() {
        ContextoRetornaCfop ctx = new ContextoRetornaCfop("VM", false, "SP", "SP", false, true, "5405");

        ResultadoCfop resultado = service.determinar(ctx);

        assertThat(resultado.cfop()).isEqualTo("5405");
        assertThat(resultado.regra()).isEqualTo("FBA_REAPROVEITA_ORIGEM");
    }

    @Test
    void movimentoFbaSemCfopOrigemLancaExcecao() {
        ContextoRetornaCfop ctx = new ContextoRetornaCfop("VM", false, "SP", "SP", false, true, null);

        assertThatThrownBy(() -> service.determinar(ctx)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void tipoMovimentoSemSufixoCadastradoLancaExcecao() {
        when(repository.findByTipoMovimentoAndComSubstituicaoTributaria("XX", false)).thenReturn(Optional.empty());

        ContextoRetornaCfop ctx = new ContextoRetornaCfop("XX", false, "SP", "SP", false, false, null);

        assertThatThrownBy(() -> service.determinar(ctx)).isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void r2ComESemSubstituicaoTributariaTemSufixosIndependentesSemConflito() {
        // Correção do bug [C3]: R2 pode ter um sufixo distinto para cada valor de ST, sem que um
        // "esconda" o outro como acontecia no do-case do legado.
        when(repository.findByTipoMovimentoAndComSubstituicaoTributaria("R2", false))
                .thenReturn(Optional.of(new SufixoCfop("R2", false, "202")));
        when(repository.findByTipoMovimentoAndComSubstituicaoTributaria("R2", true))
                .thenReturn(Optional.of(new SufixoCfop("R2", true, "411")));

        ContextoRetornaCfop semSt = new ContextoRetornaCfop("R2", true, "SP", "SP", false, false, null);
        ContextoRetornaCfop comSt = new ContextoRetornaCfop("R2", true, "SP", "SP", true, false, null);

        assertThat(service.determinar(semSt).cfop()).isEqualTo("1202");
        assertThat(service.determinar(comSt).cfop()).isEqualTo("1411");
    }
}
