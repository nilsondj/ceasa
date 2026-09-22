package br.com.fastshop.gan.trocas.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.fastshop.gan.cadastros.exception.RegraNegocioException;
import br.com.fastshop.gan.trocas.domain.StatusFicha;
import br.com.fastshop.gan.trocas.domain.SubtipoTroca;
import br.com.fastshop.gan.trocas.domain.TipoFicha;
import br.com.fastshop.gan.trocas.domain.Troca;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Valida a alçada de aprovação por papel/grupo — substitui as listas de usuários hardcoded do
 * legado (ver docs-claude/business-rules/04a-nucleo-fluxo-trocas.md, "Regras de aprovação /
 * alçada", e o Javadoc de {@link AprovacaoTrocaService}).
 */
class AprovacaoTrocaServiceTest {

    private final AprovacaoTrocaService service = new AprovacaoTrocaService(30);
    private Troca troca;

    @BeforeEach
    void setUp() {
        troca = new Troca();
        troca.setTipo(TipoFicha.TROCA);
        troca.setSubtipo(SubtipoTroca.TROCA_ENTREGA_NESTA_UNIDADE);
        troca.setStatus(StatusFicha.EM_PROCESSO);
    }

    @Test
    void adminSempreAprova() {
        service.aprovar(troca, "ADMIN", "usuario.master", 999, false);

        assertThat(troca.getAprovadoPor()).isEqualTo("usuario.master");
        assertThat(troca.getStatus()).isEqualTo(StatusFicha.LIBERADA);
    }

    @Test
    void gerenteDentroDaJanelaDeTrintaDiasAprova() {
        service.aprovar(troca, "GERENTE", "gerente.loja", 30, false);

        assertThat(troca.getAprovadoPor()).isEqualTo("gerente.loja");
    }

    @Test
    void gerenteForaDaJanelaNaoAprova() {
        assertThatThrownBy(() -> service.aprovar(troca, "GERENTE", "gerente.loja", 31, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("alçada");
    }

    @Test
    void vendedorNuncaAprova() {
        assertThatThrownBy(() -> service.aprovar(troca, "VENDEDOR", "vendedor.qualquer", 1, false))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    void fichaComAutorizacaoDeFabricanteSoOGrupoSacAprova() {
        troca.setAutorizacaoFabricante(true);

        assertThatThrownBy(() -> service.aprovar(troca, "GERENTE", "gerente.loja", 1, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("SAC");

        service.aprovar(troca, "SAC", "atendente.sac", 1, false);
        assertThat(troca.getAprovadoPor()).isEqualTo("atendente.sac");
    }

    @Test
    void condicaoDePagamentoRestritaSoOGrupoCorporativoAprova() {
        assertThatThrownBy(() -> service.aprovar(troca, "GERENTE", "gerente.loja", 1, true))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("Corporativo");

        service.aprovar(troca, "CORPORATIVO", "diretor.corp", 1, true);
        assertThat(troca.getAprovadoPor()).isEqualTo("diretor.corp");
    }

    @Test
    void fichaJaFinalizadaNaoPodeSerAprovada() {
        troca.setProcessoFinalizado(true);

        assertThatThrownBy(() -> service.aprovar(troca, "ADMIN", "usuario.master", 1, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já está efetivada");
    }

    @Test
    void fichaJaAprovadaNaoPodeSerAprovadaDeNovo() {
        troca.setAprovadoPor("gerente.anterior");

        assertThatThrownBy(() -> service.aprovar(troca, "ADMIN", "usuario.master", 1, false))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já foi aprovada");
    }
}
